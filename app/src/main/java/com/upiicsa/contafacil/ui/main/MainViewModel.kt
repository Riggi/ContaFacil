package com.upiicsa.contafacil.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.AccountRole
import com.upiicsa.contafacil.AccountingCalculator
import com.upiicsa.contafacil.Money
import com.upiicsa.contafacil.data.cloud.CloudMediaListResult
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.cloud.CloudPushResult
import com.upiicsa.contafacil.data.cloud.CloudSyncResult
import com.upiicsa.contafacil.data.repository.AccountingRepository
import com.upiicsa.contafacil.domain.AccountCatalogSearch
import com.upiicsa.contafacil.domain.SessionData
import com.upiicsa.contafacil.domain.UserRole
import com.upiicsa.contafacil.hardware.LocationCaptureResult
import com.upiicsa.contafacil.hardware.LocationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(
    private val repository: AccountingRepository,
    private val locationProvider: LocationProvider? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MainUiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<MainUiEvent> = _events.asSharedFlow()

    private var hasHydratedFromStorage = false
    private var lastAppliedRemotePullMillis = 0L
    private var lastForegroundSyncRequestMillis = 0L
    private var metadataPersistJob: Job? = null
    private var cachedCloudPdfs: List<CloudPdfMediaPayload> = emptyList()

    init {
        observeRepository()
        initializeSession()
    }

    private fun observeRepository() {
        viewModelScope.launch {
            repository.sessionFlow.collect { session ->
                applySessionFromStorage(session)
            }
        }

        viewModelScope.launch {
            repository.syncState.collect { syncState ->
                _uiState.update { it.copy(syncState = syncState) }
            }
        }
    }

    private fun initializeSession() {
        lastForegroundSyncRequestMillis = System.currentTimeMillis()
        viewModelScope.launch {
            repository.ensureMigrated()
            repository.syncWithCloud()
        }
    }

    fun syncOnForeground() {
        val now = System.currentTimeMillis()
        if (now - lastForegroundSyncRequestMillis < FOREGROUND_SYNC_MIN_INTERVAL_MILLIS) return
        lastForegroundSyncRequestMillis = now
        viewModelScope.launch {
            repository.syncWithCloud()
        }
    }

    fun syncNow() {
        lastForegroundSyncRequestMillis = System.currentTimeMillis()
        viewModelScope.launch {
            when (val result = repository.syncWithCloud()) {
                is CloudSyncResult.PushedLocal ->
                    _events.emit(MainUiEvent.ShowSnackbar("Cambios locales sincronizados con la nube."))

                is CloudSyncResult.PulledRemote ->
                    _events.emit(MainUiEvent.ShowSnackbar("Datos actualizados desde la nube."))

                is CloudSyncResult.UpToDate ->
                    _events.emit(MainUiEvent.ShowSnackbar("Respaldo en la nube al día."))

                is CloudSyncResult.NetworkError ->
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            "Sin conexión: los datos permanecen guardados localmente.",
                            isLong = true
                        )
                    )

                is CloudSyncResult.HttpError ->
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            "No se pudo sincronizar (HTTP ${result.code}).",
                            isLong = true
                        )
                    )

                CloudSyncResult.NotConfigured -> Unit
            }
        }
    }

    private fun applySessionFromStorage(session: SessionData) {
        val isNewRemotePull = session.lastRemotePullAtMillis > lastAppliedRemotePullMillis
        val shouldHydrateMetadata = !hasHydratedFromStorage || isNewRemotePull

        if (!hasHydratedFromStorage) {
            hasHydratedFromStorage = true
            lastAppliedRemotePullMillis = session.lastRemotePullAtMillis
        } else if (isNewRemotePull) {
            lastAppliedRemotePullMillis = session.lastRemotePullAtMillis
        }

        val summary = computeSummary(session.entries)

        _uiState.update { current ->
            current.copy(
                isLoaded = true,
                company = if (shouldHydrateMetadata) session.company else current.company,
                period = if (shouldHydrateMetadata) session.period else current.period,
                elaboratedBy = if (shouldHydrateMetadata) session.elaboratedBy else current.elaboratedBy,
                authorizedBy = if (shouldHydrateMetadata) session.authorizedBy else current.authorizedBy,
                locationLabel = session.locationLabel,
                userRole = session.userRole,
                entries = session.entries,
                summary = summary
            )
        }
    }

    fun onCompanyChanged(value: String) {
        if (!_uiState.value.canEdit || _uiState.value.company == value) return
        _uiState.update { it.copy(company = value) }
        scheduleMetadataPersist()
    }

    fun onPeriodChanged(value: String) {
        if (!_uiState.value.canEdit || _uiState.value.period == value) return
        _uiState.update { it.copy(period = value) }
        scheduleMetadataPersist()
    }

    fun onElaboratedByChanged(value: String) {
        if (!_uiState.value.canEdit || _uiState.value.elaboratedBy == value) return
        _uiState.update { it.copy(elaboratedBy = value) }
        scheduleMetadataPersist()
    }

    fun onAuthorizedByChanged(value: String) {
        if (!_uiState.value.canEdit || _uiState.value.authorizedBy == value) return
        _uiState.update { it.copy(authorizedBy = value) }
        scheduleMetadataPersist()
    }

    fun onUserRoleClicked() {
        _events.tryEmit(MainUiEvent.ShowUserRoleDialog(_uiState.value.userRole))
    }

    fun onUserRoleSelected(role: UserRole) {
        if (_uiState.value.userRole == role) return
        _uiState.update { it.copy(userRole = role) }
        viewModelScope.launch {
            repository.updateUserRole(role)
            val message = if (role.canEdit) {
                "Rol activo: Contador (edición habilitada)."
            } else {
                "Rol activo: Revisor (modo solo lectura)."
            }
            _events.emit(MainUiEvent.ShowSnackbar(message))
        }
    }

    fun onSearchQueryChanged(query: String) {
        val templates = AccountCatalogSearch.filterTemplates(query)
        _uiState.update { current ->
            current.copy(
                searchQuery = query,
                filteredTemplates = templates
            )
        }
    }

    fun onCaptureLocationClicked() {
        if (!ensureCanEdit()) return
        if (_uiState.value.isCapturingLocation) return
        _events.tryEmit(MainUiEvent.RequestLocationPermission)
    }

    fun onLocationPermissionGranted() {
        val provider = locationProvider
        if (provider == null) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "El servicio de ubicación GPS no está disponible.",
                    isLong = true
                )
            )
            return
        }

        if (_uiState.value.isCapturingLocation) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCapturingLocation = true) }
            val result = provider.captureCurrentLocation()
            _uiState.update { it.copy(isCapturingLocation = false) }

            when (result) {
                is LocationCaptureResult.Success -> {
                    repository.updateLocation(result.displayLabel)
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            message = "Ubicación GPS registrada: ${result.displayLabel}"
                        )
                    )
                }

                LocationCaptureResult.PermissionMissing -> {
                    _events.emit(MainUiEvent.ShowLocationPermissionDeniedDialog)
                }

                LocationCaptureResult.ProviderDisabled -> {
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            message = "Activa la ubicación (GPS) en tu dispositivo para registrarla.",
                            isLong = true
                        )
                    )
                }

                is LocationCaptureResult.Error -> {
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            message = result.message,
                            isLong = true
                        )
                    )
                }
            }
        }
    }

    fun onLocationPermissionDenied() {
        _events.tryEmit(MainUiEvent.ShowLocationPermissionDeniedDialog)
    }

    fun onOpenLocationSettingsConfirmed() {
        _events.tryEmit(MainUiEvent.OpenAppSettings)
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
                        MainUiEvent.ShowSnackbar(
                            message = "La sincronización en la nube no está configurada.",
                            isLong = true
                        )
                    )
                }

                is CloudMediaListResult.NetworkError -> {
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            message = "Sin conexión a internet para consultar los PDFs en la nube.",
                            isLong = true
                        )
                    )
                }

                is CloudMediaListResult.HttpError -> {
                    _events.emit(
                        MainUiEvent.ShowSnackbar(
                            message = "No se pudieron consultar los PDFs en la nube (HTTP ${result.code}).",
                            isLong = true
                        )
                    )
                }

                is CloudMediaListResult.Success -> {
                    cachedCloudPdfs = result.items
                    _events.emit(
                        MainUiEvent.ShowCloudPdfsDialog(
                            items = result.items,
                            canDelete = _uiState.value.canEdit
                        )
                    )
                }
            }
        }
    }

    fun onDeleteCloudPdfRequested(pdfId: String, fileName: String) {
        if (!ensureCanEdit()) return
        _events.tryEmit(MainUiEvent.ShowConfirmDeleteCloudPdfDialog(pdfId, fileName))
    }

    fun onDeleteAllCloudPdfsRequested() {
        if (!ensureCanEdit()) return
        _events.tryEmit(MainUiEvent.ShowConfirmDeleteCloudPdfDialog(null, null))
    }

    fun confirmDeleteCloudPdf(pdfId: String) {
        if (!ensureCanEdit()) return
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
        if (!ensureCanEdit()) return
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

    private suspend fun handleCloudDeleteResult(
        result: CloudPushResult,
        successMessage: String,
        onSuccess: () -> Unit
    ) {
        when (result) {
            CloudPushResult.Success -> {
                onSuccess()
                _events.emit(MainUiEvent.ShowSnackbar(successMessage))
            }

            CloudPushResult.NotConfigured -> {
                _events.emit(
                    MainUiEvent.ShowSnackbar(
                        "La sincronización en la nube no está configurada.",
                        isLong = true
                    )
                )
            }

            is CloudPushResult.NetworkError -> {
                _events.emit(
                    MainUiEvent.ShowSnackbar(
                        "Sin conexión a internet para borrar PDFs de la nube.",
                        isLong = true
                    )
                )
            }

            is CloudPushResult.HttpError -> {
                _events.emit(
                    MainUiEvent.ShowSnackbar(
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
            val savedFile = withContext(Dispatchers.IO) {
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
                    MainUiEvent.OpenCloudPdfViewer(
                        filePath = savedFile.absolutePath,
                        fileName = selected.fileName
                    )
                )
            } else {
                _events.emit(
                    MainUiEvent.ShowSnackbar(
                        message = "No se pudo abrir el archivo PDF descargado.",
                        isLong = true
                    )
                )
            }
        }
    }

    fun persistCurrentMetadata() {
        if (!hasHydratedFromStorage) return
        metadataPersistJob?.cancel()
        val snapshot = _uiState.value
        viewModelScope.launch {
            repository.updateMetadata(
                company = snapshot.company,
                period = snapshot.period,
                elaboratedBy = snapshot.elaboratedBy,
                authorizedBy = snapshot.authorizedBy
            )
        }
    }

    fun addCatalogAccount(
        selectedPosition: Int,
        rawAmount: String
    ) {
        if (!ensureCanEdit()) return
        val amount = Money.parseToCents(rawAmount)
        if (amount == null) {
            _events.tryEmit(
                MainUiEvent.ShowFieldError(
                    field = FormField.AMOUNT,
                    message = "Ingresa un importe mayor que cero, con máximo dos decimales."
                )
            )
            return
        }

        val currentState = _uiState.value
        if (currentState.entries.size >= AccountCatalogSearch.MAX_ENTRIES) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "Por seguridad, el reporte admite hasta 100 registros.",
                    isLong = true
                )
            )
            return
        }

        val template = currentState.filteredTemplates.getOrNull(selectedPosition)
        if (template == null) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "Selecciona una cuenta válida."
                )
            )
            return
        }

        if (!template.selectable) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "El resultado del ejercicio se calcula automáticamente al generar los estados.",
                    isLong = true
                )
            )
            return
        }

        val newEntry = AccountEntry(
            accountName = template.name,
            role = template.role,
            amountCents = amount
        )

        viewModelScope.launch {
            persistMetadataImmediately()
            repository.addAccount(newEntry)
            _events.emit(MainUiEvent.ClearAmountInput)
            _events.emit(
                MainUiEvent.ShowSnackbar(
                    message = "Cuenta agregada: ${template.name}"
                )
            )
        }
    }

    fun onCustomAccountClicked() {
        if (!ensureCanEdit()) return
        if (_uiState.value.entries.size >= AccountCatalogSearch.MAX_ENTRIES) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "Por seguridad, el reporte admite hasta 100 registros.",
                    isLong = true
                )
            )
            return
        }

        _events.tryEmit(MainUiEvent.ShowCustomAccountDialog)
    }

    fun addCustomAccount(
        name: String,
        amountCents: Long,
        classification: AccountRole
    ) {
        if (!ensureCanEdit()) return
        val trimmedName = name.trim()
        if (trimmedName.isBlank() || amountCents <= 0L) return

        if (_uiState.value.entries.size >= AccountCatalogSearch.MAX_ENTRIES) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "Por seguridad, el reporte admite hasta 100 registros.",
                    isLong = true
                )
            )
            return
        }

        val resolvedRole = AccountCatalogSearch.resolveCustomRole(
            name = trimmedName,
            classification = classification
        )

        val newEntry = AccountEntry(
            accountName = trimmedName,
            role = resolvedRole,
            amountCents = amountCents
        )

        viewModelScope.launch {
            persistMetadataImmediately()
            repository.addAccount(newEntry)
            _events.emit(
                MainUiEvent.ShowSnackbar(
                    message = "Cuenta personalizada agregada."
                )
            )
        }
    }

    fun onRemoveAccountClicked(entry: AccountEntry) {
        if (!ensureCanEdit()) return
        _events.tryEmit(MainUiEvent.ShowRemoveAccountDialog(entry))
    }

    fun confirmRemoveAccount(entryId: String) {
        if (!ensureCanEdit()) return
        viewModelScope.launch {
            repository.removeAccount(entryId)
        }
    }

    fun onClearAllClicked() {
        if (!ensureCanEdit()) return
        val state = _uiState.value
        val isEmpty = state.entries.isEmpty() &&
            state.company.isBlank() &&
            state.period.isBlank() &&
            state.elaboratedBy.isBlank() &&
            state.authorizedBy.isBlank() &&
            state.locationLabel.isBlank()

        if (isEmpty) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "No hay información para limpiar."
                )
            )
            return
        }

        _events.tryEmit(MainUiEvent.ShowClearConfirmDialog)
    }

    fun confirmClearAll() {
        if (!ensureCanEdit()) return
        metadataPersistJob?.cancel()
        _uiState.update { current ->
            current.copy(
                company = "",
                period = "",
                elaboratedBy = "",
                authorizedBy = "",
                locationLabel = ""
            )
        }

        viewModelScope.launch {
            repository.clearAll()
            _events.emit(MainUiEvent.ClearAllInputs)
            _events.emit(
                MainUiEvent.ShowSnackbar(
                    message = "Reporte limpiado."
                )
            )
        }
    }

    fun onGenerateReportsClicked() {
        val state = _uiState.value
        val company = state.company.trim()
        val period = state.period.trim()
        val elaboratedBy = state.elaboratedBy.trim()
        val authorizedBy = state.authorizedBy.trim()
        val locationLabel = state.locationLabel.trim()

        if (company.isBlank()) {
            _events.tryEmit(
                MainUiEvent.ShowFieldError(
                    field = FormField.COMPANY,
                    message = "Escribe el nombre de la empresa o proyecto."
                )
            )
            return
        }

        if (period.isBlank()) {
            _events.tryEmit(
                MainUiEvent.ShowFieldError(
                    field = FormField.PERIOD,
                    message = "Escribe el periodo contable."
                )
            )
            return
        }

        if (elaboratedBy.isBlank()) {
            _events.tryEmit(
                MainUiEvent.ShowFieldError(
                    field = FormField.ELABORATED_BY,
                    message = "Escribe el nombre de quien elaboró los estados financieros."
                )
            )
            return
        }

        if (authorizedBy.isBlank()) {
            _events.tryEmit(
                MainUiEvent.ShowFieldError(
                    field = FormField.AUTHORIZED_BY,
                    message = "Escribe el nombre de quien autorizó los estados financieros."
                )
            )
            return
        }

        if (state.entries.isEmpty()) {
            _events.tryEmit(
                MainUiEvent.ShowSnackbar(
                    message = "Agrega al menos una cuenta antes de calcular.",
                    isLong = true
                )
            )
            return
        }

        viewModelScope.launch {
            persistMetadataImmediately()
            _events.emit(
                MainUiEvent.NavigateToReports(
                    company = company,
                    period = period,
                    elaboratedBy = elaboratedBy,
                    authorizedBy = authorizedBy,
                    locationLabel = locationLabel
                )
            )
        }
    }

    private fun ensureCanEdit(): Boolean {
        if (_uiState.value.canEdit) return true
        _events.tryEmit(
            MainUiEvent.ShowSnackbar(
                message = "Modo Revisor: solo lectura. Cambia al rol Contador para editar.",
                isLong = true
            )
        )
        return false
    }

    private fun scheduleMetadataPersist() {
        metadataPersistJob?.cancel()
        metadataPersistJob = viewModelScope.launch {
            delay(METADATA_DEBOUNCE_MILLIS)
            persistMetadataImmediately()
        }
    }

    private suspend fun persistMetadataImmediately() {
        metadataPersistJob?.cancel()
        val state = _uiState.value
        repository.updateMetadata(
            company = state.company,
            period = state.period,
            elaboratedBy = state.elaboratedBy,
            authorizedBy = state.authorizedBy
        )
    }

    private fun computeSummary(entries: List<AccountEntry>): FinancialSummaryUi {
        if (entries.isEmpty()) {
            return FinancialSummaryUi()
        }

        val report = AccountingCalculator.calculate(entries)
        val balanceNotice = if (report.position.differenceCents == 0L) {
            "Ecuación contable cuadrada: Activo = Pasivo + Capital."
        } else {
            "Pendiente de cuadrar: diferencia " +
                "${Money.format(report.position.differenceCents)}. " +
                "Podrás revisar el detalle en el reporte."
        }

        return FinancialSummaryUi(
            totalAssetsFormatted = Money.format(report.position.totalAssetsCents),
            totalLiabilitiesFormatted = Money.format(report.position.totalLiabilitiesCents),
            netIncomeFormatted = Money.format(report.income.netIncomeCents),
            isNetIncomePositive = report.income.netIncomeCents >= 0L,
            balanceNotice = balanceNotice
        )
    }

    companion object {
        private const val METADATA_DEBOUNCE_MILLIS = 250L
        private const val FOREGROUND_SYNC_MIN_INTERVAL_MILLIS = 2_000L
    }
}

class MainViewModelFactory(
    private val repository: AccountingRepository,
    private val locationProvider: LocationProvider
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(repository, locationProvider) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
