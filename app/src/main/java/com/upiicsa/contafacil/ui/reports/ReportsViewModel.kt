package com.upiicsa.contafacil.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.upiicsa.contafacil.AccountingCalculator
import com.upiicsa.contafacil.FinancialReport
import com.upiicsa.contafacil.PdfReportGenerator
import com.upiicsa.contafacil.data.cloud.CloudMediaListResult
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.cloud.CloudPushResult
import com.upiicsa.contafacil.data.cloud.CloudSyncResult
import com.upiicsa.contafacil.data.repository.AccountingRepository
import com.upiicsa.contafacil.ui.dialogs.PdfExportDestination
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream

fun interface PdfReportWriter {
    fun write(
        output: OutputStream,
        company: String,
        period: String,
        report: FinancialReport,
        elaboratedBy: String,
        authorizedBy: String,
        locationLabel: String
    )
}

class ReportsViewModel(
    private val repository: AccountingRepository,
    private val pdfReportWriter: PdfReportWriter = PdfReportWriter { output, company, period, report, elaboratedBy, authorizedBy, locationLabel ->
        PdfReportGenerator.write(
            output = output,
            company = company,
            period = period,
            report = report,
            elaboratedBy = elaboratedBy,
            authorizedBy = authorizedBy,
            locationLabel = locationLabel
        )
    },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ReportsUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ReportsUiEvent> = _events.asSharedFlow()

    private var initialized = false
    private var pendingNotification = false
    private var pendingExportDestination = PdfExportDestination.LOCAL_AND_CLOUD
    private var cachedCloudPdfs: List<CloudPdfMediaPayload> = emptyList()

    fun initialize(
        extraCompany: String,
        extraPeriod: String,
        extraElaboratedBy: String,
        extraAuthorizedBy: String,
        extraLocation: String = ""
    ) {
        if (initialized) return
        initialized = true

        viewModelScope.launch {
            val session = repository.getSessionSnapshot()
            val company = extraCompany.ifBlank { session.company }
            val period = extraPeriod.ifBlank { session.period }
            val elaboratedBy = extraElaboratedBy.ifBlank { session.elaboratedBy }
            val authorizedBy = extraAuthorizedBy.ifBlank { session.authorizedBy }
            val locationLabel = extraLocation.ifBlank { session.locationLabel }
            val report = AccountingCalculator.calculate(session.entries)

            _uiState.value = ReportsUiState(
                isLoaded = true,
                company = company,
                period = period,
                elaboratedBy = elaboratedBy,
                authorizedBy = authorizedBy,
                locationLabel = locationLabel,
                canEdit = session.userRole.canEdit,
                report = report,
                isExporting = false
            )
        }
    }

    fun onExportPdfClicked() {
        val state = _uiState.value
        if (!state.isLoaded || state.report == null || state.isExporting) return

        _events.tryEmit(ReportsUiEvent.ShowPdfExportDestinationDialog)
    }

    fun onExportDestinationSelected(destination: PdfExportDestination) {
        val state = _uiState.value
        if (!state.isLoaded || state.report == null || state.isExporting) return

        pendingExportDestination = destination
        when (destination) {
            PdfExportDestination.LOCAL_ONLY,
            PdfExportDestination.LOCAL_AND_CLOUD -> {
                val suggestedFileName = buildSuggestedPdfFileName(state.company)
                _events.tryEmit(ReportsUiEvent.LaunchCreatePdf(suggestedFileName))
            }

            PdfExportDestination.CLOUD_ONLY -> {
                exportPdfToCloudOnly()
            }
        }
    }

    fun onPdfPickerUnavailable() {
        _events.tryEmit(
            ReportsUiEvent.ShowSnackbar(
                message = "No fue posible abrir el selector de archivos en este dispositivo.",
                isLong = true
            )
        )
    }

    fun onPdfExportCancelled() {
        _events.tryEmit(
            ReportsUiEvent.ShowSnackbar(
                message = "Exportación cancelada. No se guardó ningún archivo."
            )
        )
    }

    fun exportPdf(openOutputStream: () -> OutputStream?) {
        val state = _uiState.value
        val report = state.report ?: return
        val fileName = buildSuggestedPdfFileName(state.company)
        val shouldUploadToCloud = pendingExportDestination == PdfExportDestination.LOCAL_AND_CLOUD

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }

            val result = withContext(ioDispatcher) {
                runCatching {
                    val pdfBytes = generatePdfBytes(state, report)

                    val outputStream = openOutputStream()
                        ?: throw IllegalStateException("No se pudo abrir el archivo de destino.")

                    outputStream.use { output ->
                        output.write(pdfBytes)
                    }

                    pdfBytes
                }
            }

            _uiState.update { it.copy(isExporting = false) }

            result.fold(
                onSuccess = { pdfBytes ->
                    if (shouldUploadToCloud) {
                        repository.stagePdfForCloudSync(
                            fileName = fileName,
                            pdfBytes = pdfBytes,
                            company = state.company,
                            period = state.period
                        )
                        val syncResult = repository.syncWithCloud()
                        val msg = when (syncResult) {
                            is CloudSyncResult.NetworkError ->
                                "PDF guardado localmente. Sin red: se subirá a la nube al reconectar."

                            CloudSyncResult.NotConfigured ->
                                "PDF guardado localmente."

                            is CloudSyncResult.HttpError ->
                                "PDF guardado localmente (nube pendiente HTTP ${syncResult.code})."

                            else ->
                                "PDF guardado localmente y en la nube."
                        }
                        _events.emit(ReportsUiEvent.ShowSnackbar(msg, isLong = true))
                    } else {
                        _events.emit(
                            ReportsUiEvent.ShowSnackbar(
                                message = "PDF guardado localmente.",
                                isLong = true
                            )
                        )
                    }

                    _events.emit(
                        ReportsUiEvent.RequestPdfSavedNotification(
                            company = state.company,
                            period = state.period,
                            elaboratedBy = state.elaboratedBy,
                            authorizedBy = state.authorizedBy,
                            locationLabel = state.locationLabel
                        )
                    )
                },
                onFailure = { ex ->
                    _events.emit(
                        ReportsUiEvent.ShowSnackbar(
                            message = "No se pudo guardar el PDF: " +
                                (ex.localizedMessage ?: "error de escritura"),
                            isLong = true
                        )
                    )
                }
            )
        }
    }

    private fun exportPdfToCloudOnly() {
        val state = _uiState.value
        val report = state.report ?: return
        val fileName = buildSuggestedPdfFileName(state.company)

        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }

            val bytesResult = withContext(ioDispatcher) {
                runCatching { generatePdfBytes(state, report) }
            }

            bytesResult.fold(
                onSuccess = { pdfBytes ->
                    repository.stagePdfForCloudSync(
                        fileName = fileName,
                        pdfBytes = pdfBytes,
                        company = state.company,
                        period = state.period
                    )
                    val syncResult = repository.syncWithCloud()
                    _uiState.update { it.copy(isExporting = false) }

                    when (syncResult) {
                        CloudSyncResult.NotConfigured -> {
                            _events.emit(
                                ReportsUiEvent.ShowSnackbar(
                                    message = "La sincronización en la nube no está configurada.",
                                    isLong = true
                                )
                            )
                        }

                        is CloudSyncResult.NetworkError -> {
                            _events.emit(
                                ReportsUiEvent.ShowSnackbar(
                                    message = "Sin conexión: el PDF quedó en cola y se subirá a la nube al reconectar.",
                                    isLong = true
                                )
                            )
                        }

                        is CloudSyncResult.HttpError -> {
                            _events.emit(
                                ReportsUiEvent.ShowSnackbar(
                                    message = "Error al subir a la nube (HTTP ${syncResult.code}). Quedó en cola para reintento.",
                                    isLong = true
                                )
                            )
                        }

                        else -> {
                            _events.emit(
                                ReportsUiEvent.ShowSnackbar(
                                    message = "PDF guardado en la nube correctamente.",
                                    isLong = true
                                )
                            )
                            _events.emit(
                                ReportsUiEvent.RequestPdfSavedNotification(
                                    company = state.company,
                                    period = state.period,
                                    elaboratedBy = state.elaboratedBy,
                                    authorizedBy = state.authorizedBy,
                                    locationLabel = state.locationLabel
                                )
                            )
                        }
                    }
                },
                onFailure = { ex ->
                    _uiState.update { it.copy(isExporting = false) }
                    _events.emit(
                        ReportsUiEvent.ShowSnackbar(
                            message = "No se pudo generar el PDF: " +
                                (ex.localizedMessage ?: "error interno"),
                            isLong = true
                        )
                    )
                }
            )
        }
    }

    private fun generatePdfBytes(
        state: ReportsUiState,
        report: FinancialReport
    ): ByteArray {
        val buffer = ByteArrayOutputStream()
        pdfReportWriter.write(
            output = buffer,
            company = state.company,
            period = state.period,
            report = report,
            elaboratedBy = state.elaboratedBy,
            authorizedBy = state.authorizedBy,
            locationLabel = state.locationLabel
        )
        return buffer.toByteArray()
    }

    fun markNotificationPending() {
        pendingNotification = true
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        if (!pendingNotification) return
        pendingNotification = false

        if (granted) {
            val state = _uiState.value
            _events.tryEmit(
                ReportsUiEvent.RequestPdfSavedNotification(
                    company = state.company,
                    period = state.period,
                    elaboratedBy = state.elaboratedBy,
                    authorizedBy = state.authorizedBy,
                    locationLabel = state.locationLabel
                )
            )
        }
    }

    fun onViewCloudPdfsClicked() {
        if (_uiState.value.isLoadingCloudPdfs) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCloudPdfs = true) }
            val result = repository.fetchCloudPdfs()
            _uiState.update { it.copy(isLoadingCloudPdfs = false) }

            when (result) {
                CloudMediaListResult.NotConfigured -> {
                    _events.emit(
                        ReportsUiEvent.ShowSnackbar(
                            message = "La sincronización en la nube no está configurada.",
                            isLong = true
                        )
                    )
                }

                is CloudMediaListResult.NetworkError -> {
                    _events.emit(
                        ReportsUiEvent.ShowSnackbar(
                            message = "Sin conexión a internet para consultar los PDFs en la nube.",
                            isLong = true
                        )
                    )
                }

                is CloudMediaListResult.HttpError -> {
                    _events.emit(
                        ReportsUiEvent.ShowSnackbar(
                            message = "No se pudieron consultar los PDFs en la nube (HTTP ${result.code}).",
                            isLong = true
                        )
                    )
                }

                is CloudMediaListResult.Success -> {
                    cachedCloudPdfs = result.items
                    _events.emit(
                        ReportsUiEvent.ShowCloudPdfsDialog(
                            items = result.items,
                            canDelete = _uiState.value.canEdit
                        )
                    )
                }
            }
        }
    }

    fun onDeleteCloudPdfRequested(pdfId: String, fileName: String) {
        if (!ensureCanDeleteCloudPdf()) return
        _events.tryEmit(ReportsUiEvent.ShowConfirmDeleteCloudPdfDialog(pdfId, fileName))
    }

    fun onDeleteAllCloudPdfsRequested() {
        if (!ensureCanDeleteCloudPdf()) return
        _events.tryEmit(ReportsUiEvent.ShowConfirmDeleteCloudPdfDialog(null, null))
    }

    fun confirmDeleteCloudPdf(pdfId: String) {
        if (!ensureCanDeleteCloudPdf()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCloudPdfs = true) }
            val result = repository.deleteCloudPdf(pdfId)
            _uiState.update { it.copy(isLoadingCloudPdfs = false) }
            handleCloudDeleteResult(
                result = result,
                successMessage = "PDF eliminado de la nube.",
                onSuccess = {
                    cachedCloudPdfs = cachedCloudPdfs.filterNot { it.id == pdfId }
                }
            )
        }
    }

    fun confirmDeleteAllCloudPdfs() {
        if (!ensureCanDeleteCloudPdf()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCloudPdfs = true) }
            val result = repository.deleteAllCloudPdfs()
            _uiState.update { it.copy(isLoadingCloudPdfs = false) }
            handleCloudDeleteResult(
                result = result,
                successMessage = "Todos los PDFs de la nube fueron eliminados.",
                onSuccess = {
                    cachedCloudPdfs = emptyList()
                }
            )
        }
    }

    private fun ensureCanDeleteCloudPdf(): Boolean {
        if (_uiState.value.canEdit) return true
        _events.tryEmit(
            ReportsUiEvent.ShowSnackbar(
                message = "Modo Revisor: solo lectura. Cambia al rol Contador para eliminar PDFs.",
                isLong = true
            )
        )
        return false
    }

    private suspend fun handleCloudDeleteResult(
        result: CloudPushResult,
        successMessage: String,
        onSuccess: () -> Unit
    ) {
        when (result) {
            CloudPushResult.Success -> {
                onSuccess()
                _events.emit(ReportsUiEvent.ShowSnackbar(successMessage))
            }

            CloudPushResult.NotConfigured -> {
                _events.emit(
                    ReportsUiEvent.ShowSnackbar(
                        "La sincronización en la nube no está configurada.",
                        isLong = true
                    )
                )
            }

            is CloudPushResult.NetworkError -> {
                _events.emit(
                    ReportsUiEvent.ShowSnackbar(
                        "Sin conexión a internet para borrar PDFs de la nube.",
                        isLong = true
                    )
                )
            }

            is CloudPushResult.HttpError -> {
                _events.emit(
                    ReportsUiEvent.ShowSnackbar(
                        "No se pudo eliminar de la nube (HTTP ${result.code}).",
                        isLong = true
                    )
                )
            }
        }
    }

    fun onCloudPdfSelected(pdfId: String, cacheDir: File) {
        val selected = cachedCloudPdfs.firstOrNull { it.id == pdfId } ?: return
        viewModelScope.launch {
            val savedFile = withContext(ioDispatcher) {
                runCatching {
                    val bytes = selected.decodeBytes() ?: return@runCatching null
                    val dir = File(cacheDir, "cloud_pdfs").apply { if (!exists()) mkdirs() }
                    val safeName = selected.fileName
                        .replace(Regex("[^A-Za-z0-9._-]"), "_")
                        .ifBlank { "${selected.id}.pdf" }
                    val target = File(dir, safeName)
                    target.writeBytes(bytes)
                    target
                }.getOrNull()
            }

            if (savedFile != null) {
                _events.emit(
                    ReportsUiEvent.OpenCloudPdfViewer(
                        filePath = savedFile.absolutePath,
                        fileName = selected.fileName
                    )
                )
            } else {
                _events.emit(
                    ReportsUiEvent.ShowSnackbar(
                        message = "No se pudo abrir el archivo PDF descargado.",
                        isLong = true
                    )
                )
            }
        }
    }

    internal fun buildSuggestedPdfFileName(company: String): String =
        "Estados_Financieros_${safeFileName(company)}.pdf"

    internal fun safeFileName(value: String): String =
        value
            .replace(Regex("[^A-Za-z0-9áéíóúÁÉÍÓÚñÑ_-]"), "_")
            .trim('_')
            .take(40)
            .ifBlank { "Reporte" }
}

class ReportsViewModelFactory(
    private val repository: AccountingRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReportsViewModel::class.java)) {
            return ReportsViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
