package com.upiicsa.contafacil

import com.upiicsa.contafacil.data.cloud.CloudMediaListResult
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.cloud.CloudSyncResult
import com.upiicsa.contafacil.data.repository.AccountingRepository
import com.upiicsa.contafacil.data.repository.SyncState
import com.upiicsa.contafacil.domain.SessionData
import com.upiicsa.contafacil.domain.UserRole
import com.upiicsa.contafacil.hardware.LocationCaptureResult
import com.upiicsa.contafacil.hardware.LocationProvider
import com.upiicsa.contafacil.ui.main.FormField
import com.upiicsa.contafacil.ui.main.MainUiEvent
import com.upiicsa.contafacil.ui.main.MainViewModel
import com.upiicsa.contafacil.ui.reports.ReportsUiEvent
import com.upiicsa.contafacil.ui.reports.ReportsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun mainViewModelAddsAccountUpdatesSummaryAndNavigatesWhenValid() = runTest {
        val repo = InMemoryAccountingRepository()
        val viewModel = MainViewModel(repo)
        val events = mutableListOf<MainUiEvent>()

        val collectJob = launch {
            viewModel.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        viewModel.onCompanyChanged("UPIICSA Demo")
        viewModel.onPeriodChanged("Enero - Junio 2026")
        viewModel.onElaboratedByChanged("Ana López")
        viewModel.onAuthorizedByChanged("Carlos Ruiz")

        // Buscar por alias "EFECTIVO" debe encontrar "Caja"
        viewModel.onSearchQueryChanged("efectivo")
        assertEquals("Caja", viewModel.uiState.value.filteredTemplates.first().name)

        // Agregar cuenta del catálogo
        viewModel.addCatalogAccount(selectedPosition = 0, rawAmount = "10000")
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.entries.size)
        assertEquals(Money.format(1_000_000L), viewModel.uiState.value.summary.totalAssetsFormatted)
        assertTrue(events.any { it is MainUiEvent.ClearAmountInput })
        assertTrue(events.any { it is MainUiEvent.ShowSnackbar && it.message.contains("Caja") })

        // Generar reportes emite evento de navegación
        viewModel.onGenerateReportsClicked()
        advanceUntilIdle()

        val navEvent = events.filterIsInstance<MainUiEvent.NavigateToReports>().single()
        assertEquals("UPIICSA Demo", navEvent.company)
        assertEquals("Enero - Junio 2026", navEvent.period)
        assertEquals("Ana López", navEvent.elaboratedBy)
        assertEquals("Carlos Ruiz", navEvent.authorizedBy)

        collectJob.cancel()
    }

    @Test
    fun mainViewModelValidatesMandatoryFieldsAndResolvesCustomRole() = runTest {
        val repo = InMemoryAccountingRepository()
        val viewModel = MainViewModel(repo)
        val events = mutableListOf<MainUiEvent>()

        val collectJob = launch {
            viewModel.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        // Intentar generar sin empresa marca el campo COMPANY
        viewModel.onGenerateReportsClicked()
        advanceUntilIdle()

        val error = events.filterIsInstance<MainUiEvent.ShowFieldError>().last()
        assertEquals(FormField.COMPANY, error.field)

        // Agregar cuenta personalizada en "Costos y Gastos" con nombre "ISR del ejercicio"
        viewModel.addCustomAccount(
            name = "ISR del ejercicio",
            amountCents = 150_00L,
            classification = AccountRole.GASTOS_GENERALES
        )
        advanceUntilIdle()

        val added = viewModel.uiState.value.entries.single()
        assertEquals(AccountRole.IMPUESTOS_UTILIDAD, added.role)

        // Confirmar limpieza borra todo
        viewModel.confirmClearAll()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.entries.isEmpty())
        assertTrue(events.any { it is MainUiEvent.ClearAllInputs })

        collectJob.cancel()
    }

    @Test
    fun mainViewModelCapturesGpsLocationAndHandlesPermissionDeniedSafely() = runTest {
        val repo = InMemoryAccountingRepository()
        var providerResult: LocationCaptureResult = LocationCaptureResult.Success(
            latitude = 19.3958,
            longitude = -99.0916,
            displayLabel = "Ciudad de México (19.3958, -99.0916)"
        )
        val fakeLocationProvider = object : LocationProvider {
            override suspend fun captureCurrentLocation(): LocationCaptureResult = providerResult
        }

        val viewModel = MainViewModel(repo, fakeLocationProvider)
        val events = mutableListOf<MainUiEvent>()
        val collectJob = launch {
            viewModel.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        // Solicitar ubicación dispara petición de permiso
        viewModel.onCaptureLocationClicked()
        advanceUntilIdle()
        assertTrue(events.any { it is MainUiEvent.RequestLocationPermission })

        // Permiso denegado abre diálogo amigable sin colapsar
        viewModel.onLocationPermissionDenied()
        advanceUntilIdle()
        assertTrue(events.any { it is MainUiEvent.ShowLocationPermissionDeniedDialog })

        // Confirmar ir a Ajustes emite OpenAppSettings
        viewModel.onOpenLocationSettingsConfirmed()
        advanceUntilIdle()
        assertTrue(events.any { it is MainUiEvent.OpenAppSettings })

        // Permiso concedido guarda la ubicación GPS en estado y repositorio
        viewModel.onLocationPermissionGranted()
        advanceUntilIdle()
        assertEquals("Ciudad de México (19.3958, -99.0916)", viewModel.uiState.value.locationLabel)
        assertTrue(events.any { it is MainUiEvent.ShowSnackbar && it.message.contains("Ubicación GPS") })

        // GPS desactivado avisa sin colapsar
        providerResult = LocationCaptureResult.ProviderDisabled
        viewModel.onLocationPermissionGranted()
        advanceUntilIdle()
        assertTrue(events.any { it is MainUiEvent.ShowSnackbar && it.message.contains("Activa la ubicación") })

        collectJob.cancel()
    }

    @Test
    fun mainViewModelEnforcesRevisorReadOnlyRoleWhileAllowingReportConsultation() = runTest {
        val repo = InMemoryAccountingRepository(
            initial = SessionData(
                company = "ContaFacil Demo",
                period = "2026",
                elaboratedBy = "Ana",
                authorizedBy = "Luis",
                entries = listOf(
                    AccountEntry("1", "Caja", AccountRole.ACTIVO_CIRCULANTE, 100_000L)
                )
            )
        )
        val viewModel = MainViewModel(repo)
        val events = mutableListOf<MainUiEvent>()
        val collectJob = launch {
            viewModel.events.collect { events.add(it) }
        }
        advanceUntilIdle()

        // Cambiar al rol Revisor (solo lectura)
        viewModel.onUserRoleSelected(UserRole.REVISOR)
        advanceUntilIdle()
        assertEquals(UserRole.REVISOR, viewModel.uiState.value.userRole)
        assertFalse(viewModel.uiState.value.canEdit)

        // Intentar agregar, borrar, limpiar o capturar GPS queda bloqueado
        viewModel.addCatalogAccount(0, "500")
        viewModel.confirmRemoveAccount("1")
        viewModel.onClearAllClicked()
        viewModel.onCaptureLocationClicked()
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.entries.size)
        assertTrue(events.any { it is MainUiEvent.ShowSnackbar && it.message.contains("solo lectura") })

        // Consultar estados financieros sí está permitido para Revisor
        viewModel.onGenerateReportsClicked()
        advanceUntilIdle()
        assertTrue(events.any { it is MainUiEvent.NavigateToReports })

        // Volver a Contador rehabilita edición
        viewModel.onUserRoleSelected(UserRole.CONTADOR)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canEdit)

        collectJob.cancel()
    }

    @Test
    fun reportsViewModelCalculatesReportExportsPdfAndStagesCloudMultimedia() = runTest {
        val repo = InMemoryAccountingRepository(
            initial = SessionData(
                company = "Comercial Norte",
                period = "2026",
                elaboratedBy = "Laura",
                authorizedBy = "Pedro",
                locationLabel = "CDMX (19.3958, -99.0916)",
                entries = listOf(
                    AccountEntry("1", "Caja", AccountRole.ACTIVO_CIRCULANTE, 500_000L),
                    AccountEntry("2", "Capital social", AccountRole.CAPITAL, 500_000L)
                )
            )
        )

        var capturedLocation = ""
        val viewModel = ReportsViewModel(
            repository = repo,
            pdfReportWriter = { output, company, _, _, _, _, location ->
                capturedLocation = location
                output.write("PDF-$company-$location".toByteArray())
            },
            ioDispatcher = testDispatcher
        )

        val events = mutableListOf<ReportsUiEvent>()
        val collectJob = launch {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.initialize("", "", "", "")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isLoaded)
        assertEquals("Comercial Norte", viewModel.uiState.value.company)
        assertEquals("CDMX (19.3958, -99.0916)", viewModel.uiState.value.locationLabel)
        assertEquals(0L, viewModel.uiState.value.report?.position?.differenceCents)

        viewModel.onExportPdfClicked()
        advanceUntilIdle()

        val launchEvent = events.filterIsInstance<ReportsUiEvent.LaunchCreatePdf>().single()
        assertEquals("Estados_Financieros_Comercial_Norte.pdf", launchEvent.suggestedFileName)

        val buffer = ByteArrayOutputStream()
        viewModel.exportPdf { buffer }
        advanceUntilIdle()

        assertEquals("CDMX (19.3958, -99.0916)", capturedLocation)
        assertTrue(buffer.toString().contains("Comercial Norte"))
        assertEquals("Estados_Financieros_Comercial_Norte.pdf", repo.lastStagedPdfName)
        assertTrue((repo.lastStagedPdfBytes?.size ?: 0) > 0)
        assertTrue(events.any { it is ReportsUiEvent.ShowSnackbar && it.message.contains("PDF guardado") })
        assertTrue(events.any { it is ReportsUiEvent.RequestPdfSavedNotification })

        // Consultar PDFs en la nube abre el listado con el PDF respaldado
        viewModel.onViewCloudPdfsClicked()
        advanceUntilIdle()
        val cloudDialog = events.filterIsInstance<ReportsUiEvent.ShowCloudPdfsDialog>().single()
        assertEquals(1, cloudDialog.items.size)
        assertEquals("Estados_Financieros_Comercial_Norte.pdf", cloudDialog.items.first().fileName)

        collectJob.cancel()
    }

    private class InMemoryAccountingRepository(
        initial: SessionData = SessionData()
    ) : AccountingRepository {

        private val session = MutableStateFlow(initial)
        override val sessionFlow: Flow<SessionData> = session
        override val syncState: StateFlow<SyncState> = MutableStateFlow(SyncState.LOCAL_ONLY)

        var lastStagedPdfName: String? = null
        var lastStagedPdfBytes: ByteArray? = null

        override suspend fun ensureMigrated() = Unit
        override suspend fun getSessionSnapshot(): SessionData = session.value

        override suspend fun updateMetadata(
            company: String,
            period: String,
            elaboratedBy: String,
            authorizedBy: String
        ) {
            session.value = session.value.copy(
                company = company,
                period = period,
                elaboratedBy = elaboratedBy,
                authorizedBy = authorizedBy
            )
        }

        override suspend fun updateLocation(locationLabel: String) {
            session.value = session.value.copy(locationLabel = locationLabel)
        }

        override suspend fun updateUserRole(role: UserRole) {
            session.value = session.value.copy(userRole = role)
        }

        override suspend fun addAccount(entry: AccountEntry) {
            session.value = session.value.copy(entries = session.value.entries + entry)
        }

        override suspend fun removeAccount(entryId: String) {
            session.value = session.value.copy(
                entries = session.value.entries.filterNot { it.id == entryId }
            )
        }

        override suspend fun clearAll() {
            session.value = SessionData()
        }

        override suspend fun stagePdfForCloudSync(
            fileName: String,
            pdfBytes: ByteArray,
            company: String,
            period: String
        ) {
            lastStagedPdfName = fileName
            lastStagedPdfBytes = pdfBytes
        }

        override suspend fun fetchCloudPdfs(): CloudMediaListResult {
            val bytes = lastStagedPdfBytes ?: return CloudMediaListResult.Success(emptyList())
            val item = CloudPdfMediaPayload.fromBytes(
                workspaceId = "equipo_esrsf",
                fileName = lastStagedPdfName ?: "Estados_Financieros.pdf",
                pdfBytes = bytes,
                updatedAtMillis = 1_000L
            )
            return CloudMediaListResult.Success(listOf(item))
        }

        override suspend fun syncWithCloud(): CloudSyncResult = CloudSyncResult.NotConfigured
    }
}
