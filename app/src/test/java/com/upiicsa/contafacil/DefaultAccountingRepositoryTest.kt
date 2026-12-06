package com.upiicsa.contafacil

import com.upiicsa.contafacil.data.cloud.CloudFetchResult
import com.upiicsa.contafacil.data.cloud.CloudMediaListResult
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.cloud.CloudPushResult
import com.upiicsa.contafacil.data.cloud.CloudSessionPayload
import com.upiicsa.contafacil.data.cloud.CloudSyncDataSource
import com.upiicsa.contafacil.data.cloud.CloudSyncResult
import com.upiicsa.contafacil.data.cloud.CloudSyncScheduler
import com.upiicsa.contafacil.data.local.AccountEntryDao
import com.upiicsa.contafacil.data.local.AccountEntryEntity
import com.upiicsa.contafacil.data.local.LegacySessionMigrator
import com.upiicsa.contafacil.data.local.LocalPdfMediaStore
import com.upiicsa.contafacil.data.local.SessionPreferencesStore
import com.upiicsa.contafacil.data.local.StagedPdfDocument
import com.upiicsa.contafacil.data.repository.DefaultAccountingRepository
import com.upiicsa.contafacil.data.repository.SyncState
import com.upiicsa.contafacil.domain.SessionMetadata
import com.upiicsa.contafacil.domain.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultAccountingRepositoryTest {

    @Test
    fun offlineWritesPersistToRoomAndDataStoreAndStayLocalOnlyWhenUnconfigured() = runTest {
        var now = 1_000L
        val dao = FakeAccountEntryDao()
        val prefs = FakeSessionPreferencesStore()
        val cloud = FakeCloudSyncDataSource(configured = false)
        val scheduler = FakeCloudSyncScheduler()

        val repo = DefaultAccountingRepository(
            accountEntryDao = dao,
            preferencesStore = prefs,
            legacyMigrator = NoOpMigrator,
            cloudSyncDataSource = cloud,
            cloudSyncScheduler = scheduler,
            clock = { now }
        )

        repo.updateMetadata("Acme SA", "Ene - Jun 2026", "Ana", "Luis")
        repo.updateLocation("Ciudad de México (19.3958, -99.0916)")
        now = 2_000L
        repo.addAccount(AccountEntry("e1", "Caja", AccountRole.ACTIVO_CIRCULANTE, 500_00L))

        val session = repo.sessionFlow.first()
        assertEquals("Acme SA", session.company)
        assertEquals("Ene - Jun 2026", session.period)
        assertEquals("Ciudad de México (19.3958, -99.0916)", session.locationLabel)
        assertEquals(1, session.entries.size)
        assertEquals("Caja", session.entries.first().accountName)
        assertEquals(0, scheduler.immediateSyncCount)
        assertEquals(SyncState.LOCAL_ONLY, repo.syncState.value)
        assertEquals(CloudSyncResult.NotConfigured, repo.syncWithCloud())
    }

    @Test
    fun syncPushesLocalChangesWhenLocalIsNewerThanCloud() = runTest {
        var now = 5_000L
        val dao = FakeAccountEntryDao()
        val prefs = FakeSessionPreferencesStore()
        val cloud = FakeCloudSyncDataSource(configured = true, workspaceId = "team-1")
        val scheduler = FakeCloudSyncScheduler()

        val repo = DefaultAccountingRepository(
            accountEntryDao = dao,
            preferencesStore = prefs,
            legacyMigrator = NoOpMigrator,
            cloudSyncDataSource = cloud,
            cloudSyncScheduler = scheduler,
            clock = { now }
        )

        repo.updateMetadata("Empresa Local", "2026", "Juan", "María")
        repo.updateLocation("19.3958, -99.0916")
        repo.addAccount(AccountEntry("a1", "Bancos", AccountRole.ACTIVO_CIRCULANTE, 100_000L))

        assertTrue(scheduler.immediateSyncCount >= 3)
        assertEquals(SyncState.PENDING_SYNC, repo.syncState.value)

        now = 6_000L
        val result = repo.syncWithCloud()
        assertTrue(result is CloudSyncResult.PushedLocal)
        assertEquals(SyncState.SYNCED, repo.syncState.value)
        assertEquals("Empresa Local", cloud.storedPayload?.company)
        assertEquals("19.3958, -99.0916", cloud.storedPayload?.locationLabel)
        assertEquals(1, cloud.storedPayload?.entries?.size)
    }

    @Test
    fun syncPullsRemoteSnapshotWhenCloudIsNewer() = runTest {
        val now = 10_000L
        val dao = FakeAccountEntryDao()
        val prefs = FakeSessionPreferencesStore()
        val remotePayload = CloudSessionPayload(
            workspaceId = "team-1",
            company = "Empresa Nube",
            period = "Jul - Dic 2026",
            elaboratedBy = "Sofía",
            authorizedBy = "Carlos",
            locationLabel = "UPIICSA (19.3958, -99.0916)",
            updatedAtMillis = 9_000L,
            entries = listOf(
                AccountEntry("r1", "Ventas", AccountRole.VENTAS, 250_000L),
                AccountEntry("r2", "Caja", AccountRole.ACTIVO_CIRCULANTE, 250_000L)
            )
        )
        val cloud = FakeCloudSyncDataSource(
            configured = true,
            workspaceId = "team-1",
            initialRemote = remotePayload
        )
        val scheduler = FakeCloudSyncScheduler()

        val repo = DefaultAccountingRepository(
            accountEntryDao = dao,
            preferencesStore = prefs,
            legacyMigrator = NoOpMigrator,
            cloudSyncDataSource = cloud,
            cloudSyncScheduler = scheduler,
            clock = { now }
        )

        val result = repo.syncWithCloud()
        assertTrue(result is CloudSyncResult.PulledRemote)
        assertEquals(SyncState.SYNCED, repo.syncState.value)

        val snapshot = repo.getSessionSnapshot()
        assertEquals("Empresa Nube", snapshot.company)
        assertEquals("Jul - Dic 2026", snapshot.period)
        assertEquals("UPIICSA (19.3958, -99.0916)", snapshot.locationLabel)
        assertEquals(2, snapshot.entries.size)
        assertEquals(10_000L, snapshot.lastRemotePullAtMillis)
    }

    @Test
    fun offlineStressTestQueuesFiftyEntriesAndPdfMediaThenSyncsOnReconnect() = runTest {
        var now = 1_000L
        val dao = FakeAccountEntryDao()
        val prefs = FakeSessionPreferencesStore()
        val mediaStore = FakeLocalPdfMediaStore()
        val cloud = FakeCloudSyncDataSource(
            configured = true,
            workspaceId = "equipo_esrsf",
            simulateOffline = true
        )
        val scheduler = FakeCloudSyncScheduler()

        val repo = DefaultAccountingRepository(
            accountEntryDao = dao,
            preferencesStore = prefs,
            legacyMigrator = NoOpMigrator,
            cloudSyncDataSource = cloud,
            cloudSyncScheduler = scheduler,
            localPdfMediaStore = mediaStore,
            clock = {
                now += 10L
                now
            }
        )

        // Simular modo avión: múltiples operaciones rápidas en cola local
        repo.updateMetadata("Cooperativa Social MX", "Ene - Dic 2026", "Equipo 5", "Dirección")
        repo.updateLocation("Iztacalco, CDMX (19.3958, -99.0916)")

        for (i in 1..25) {
            repo.addAccount(
                AccountEntry(
                    id = "asset-$i",
                    accountName = "Caja #$i",
                    role = AccountRole.ACTIVO_CIRCULANTE,
                    amountCents = 10_000L
                )
            )
            repo.addAccount(
                AccountEntry(
                    id = "capital-$i",
                    accountName = "Capital #$i",
                    role = AccountRole.CAPITAL,
                    amountCents = 10_000L
                )
            )
        }

        // Encolar múltiples PDFs multimedia estando offline
        repo.stagePdfForCloudSync(
            fileName = "Estados_Financieros_Cooperativa_Social_MX_1.pdf",
            pdfBytes = "%PDF-1.4-STRESS-1".toByteArray(),
            company = "Cooperativa Social MX",
            period = "Ene - Jun 2026"
        )
        repo.stagePdfForCloudSync(
            fileName = "Estados_Financieros_Cooperativa_Social_MX_2.pdf",
            pdfBytes = "%PDF-1.4-STRESS-2".toByteArray(),
            company = "Cooperativa Social MX",
            period = "Jul - Dic 2026"
        )

        // Intento de sincronización aún en modo avión debe fallar sin colapsar ni perder datos
        val offlineResult = repo.syncWithCloud()
        assertTrue(offlineResult is CloudSyncResult.NetworkError)
        assertEquals(SyncState.PENDING_SYNC, repo.syncState.value)
        assertEquals(50, dao.count())
        assertEquals(2, mediaStore.loadPendingPdfs().size)

        // Reconexión a internet -> sincroniza los 50 registros, GPS y los 2 PDFs multimedia en cola
        cloud.simulateOffline = false
        val reconnectResult = repo.syncWithCloud()
        assertTrue(reconnectResult is CloudSyncResult.PushedLocal)
        assertEquals(SyncState.SYNCED, repo.syncState.value)
        assertEquals(50, cloud.storedPayload?.entries?.size)
        assertEquals("Iztacalco, CDMX (19.3958, -99.0916)", cloud.storedPayload?.locationLabel)
        assertEquals(2, cloud.uploadedMediaList.size)
        assertTrue(mediaStore.loadPendingPdfs().isEmpty())

        // Consultar PDFs en la nube devuelve ambos archivos respaldados
        val mediaList = repo.fetchCloudPdfs()
        assertTrue(mediaList is CloudMediaListResult.Success)
        assertEquals(2, (mediaList as CloudMediaListResult.Success).items.size)

        // Borrar un PDF individual y luego borrar todos
        val firstId = mediaList.items.first().id
        assertEquals(CloudPushResult.Success, repo.deleteCloudPdf(firstId))
        assertEquals(1, (repo.fetchCloudPdfs() as CloudMediaListResult.Success).items.size)

        assertEquals(CloudPushResult.Success, repo.deleteAllCloudPdfs())
        assertTrue((repo.fetchCloudPdfs() as CloudMediaListResult.Success).items.isEmpty())

        // Validar cuadre contable de los 50 registros sincronizados
        val report = AccountingCalculator.calculate(cloud.storedPayload!!.entries)
        assertEquals(250_000L, report.position.totalAssetsCents)
        assertEquals(0L, report.position.differenceCents)
    }

    @Test
    fun mediaUploadFailureKeepsPendingPdfUntilRetrySucceeds() = runTest {
        var now = 2_000L
        val dao = FakeAccountEntryDao()
        val prefs = FakeSessionPreferencesStore()
        val mediaStore = FakeLocalPdfMediaStore()
        val cloud = FakeCloudSyncDataSource(
            configured = true,
            workspaceId = "equipo_esrsf",
            failMediaUploadOnce = true
        )
        val scheduler = FakeCloudSyncScheduler()

        val repo = DefaultAccountingRepository(
            accountEntryDao = dao,
            preferencesStore = prefs,
            legacyMigrator = NoOpMigrator,
            cloudSyncDataSource = cloud,
            cloudSyncScheduler = scheduler,
            localPdfMediaStore = mediaStore,
            clock = {
                now += 5L
                now
            }
        )

        repo.addAccount(AccountEntry("a1", "Caja", AccountRole.ACTIVO_CIRCULANTE, 50_000L))
        repo.stagePdfForCloudSync("reporte.pdf", "%PDF-1.4".toByteArray())

        val firstAttempt = repo.syncWithCloud()
        assertTrue(firstAttempt is CloudSyncResult.NetworkError)
        assertEquals(SyncState.PENDING_SYNC, repo.syncState.value)
        assertEquals(1, mediaStore.loadPendingPdfs().size)

        val secondAttempt = repo.syncWithCloud()
        assertTrue(secondAttempt is CloudSyncResult.UpToDate)
        assertEquals(SyncState.SYNCED, repo.syncState.value)
        assertTrue(mediaStore.loadPendingPdfs().isEmpty())
        assertEquals("reporte.pdf", cloud.uploadedMediaList.single().fileName)
    }

    private object NoOpMigrator : LegacySessionMigrator {
        override suspend fun migrateIfNeeded() = Unit
    }

    private class FakeAccountEntryDao : AccountEntryDao {
        private val items = MutableStateFlow<List<AccountEntryEntity>>(emptyList())

        override fun observeAll(): Flow<List<AccountEntryEntity>> = items.map { list ->
            list.sortedBy { it.sortOrder }
        }

        override suspend fun getAll(): List<AccountEntryEntity> =
            items.value.sortedBy { it.sortOrder }

        override suspend fun getMaxSortOrder(): Int? =
            items.value.maxOfOrNull { it.sortOrder }

        override suspend fun count(): Int = items.value.size

        override suspend fun insert(entry: AccountEntryEntity) {
            items.value = items.value.filterNot { it.id == entry.id } + entry
        }

        override suspend fun insertAll(entries: List<AccountEntryEntity>) {
            val map = items.value.associateBy { it.id }.toMutableMap()
            entries.forEach { map[it.id] = it }
            items.value = map.values.sortedBy { it.sortOrder }
        }

        override suspend fun deleteById(entryId: String) {
            items.value = items.value.filterNot { it.id == entryId }
        }

        override suspend fun deleteAll() {
            items.value = emptyList()
        }
    }

    private class FakeSessionPreferencesStore : SessionPreferencesStore {
        private val state = MutableStateFlow(SessionMetadata())
        private var migrated = false

        override val metadataFlow: Flow<SessionMetadata> = state

        override suspend fun getMetadata(): SessionMetadata = state.value

        override suspend fun updateMetadata(
            company: String,
            period: String,
            elaboratedBy: String,
            authorizedBy: String,
            updatedAtMillis: Long
        ) {
            state.value = state.value.copy(
                company = company,
                period = period,
                elaboratedBy = elaboratedBy,
                authorizedBy = authorizedBy,
                updatedAtMillis = updatedAtMillis
            )
        }

        override suspend fun updateLocation(
            locationLabel: String,
            updatedAtMillis: Long
        ) {
            state.value = state.value.copy(
                locationLabel = locationLabel,
                updatedAtMillis = updatedAtMillis
            )
        }

        override suspend fun updateUserRole(role: UserRole) {
            state.value = state.value.copy(userRole = role)
        }

        override suspend fun touchUpdatedAt(updatedAtMillis: Long) {
            state.value = state.value.copy(updatedAtMillis = updatedAtMillis)
        }

        override suspend fun markSynced(syncedAtMillis: Long) {
            state.value = state.value.copy(lastSyncedAtMillis = syncedAtMillis)
        }

        override suspend fun ensureWorkspaceId(configuredWorkspaceId: String): String {
            val resolved = configuredWorkspaceId.ifBlank {
                state.value.workspaceId.ifBlank { "local-device" }
            }
            state.value = state.value.copy(workspaceId = resolved)
            return resolved
        }

        override suspend fun applyRemoteMetadata(
            company: String,
            period: String,
            elaboratedBy: String,
            authorizedBy: String,
            locationLabel: String,
            updatedAtMillis: Long,
            syncedAtMillis: Long
        ) {
            state.value = state.value.copy(
                company = company,
                period = period,
                elaboratedBy = elaboratedBy,
                authorizedBy = authorizedBy,
                locationLabel = locationLabel,
                updatedAtMillis = updatedAtMillis,
                lastSyncedAtMillis = syncedAtMillis,
                lastRemotePullAtMillis = syncedAtMillis
            )
        }

        override suspend fun clearSession(updatedAtMillis: Long) {
            state.value = state.value.copy(
                company = "",
                period = "",
                elaboratedBy = "",
                authorizedBy = "",
                locationLabel = "",
                updatedAtMillis = updatedAtMillis
            )
        }

        override suspend fun isLegacyEntriesMigrated(): Boolean = migrated
        override suspend fun markLegacyEntriesMigrated() {
            migrated = true
        }
    }

    private class FakeLocalPdfMediaStore : LocalPdfMediaStore {
        private val queue = mutableListOf<StagedPdfDocument>()
        private var seq = 0

        override suspend fun savePendingPdf(
            fileName: String,
            pdfBytes: ByteArray,
            updatedAtMillis: Long,
            company: String,
            period: String
        ): String {
            seq++
            val id = "pdf_${updatedAtMillis}_$seq"
            queue.add(
                StagedPdfDocument(
                    id = id,
                    fileName = fileName,
                    company = company,
                    period = period,
                    pdfBytes = pdfBytes,
                    updatedAtMillis = updatedAtMillis
                )
            )
            return id
        }

        override suspend fun loadPendingPdfs(): List<StagedPdfDocument> =
            queue.sortedBy { it.updatedAtMillis }

        override suspend fun removePendingPdf(id: String) {
            queue.removeAll { it.id == id }
        }

        override suspend fun clearAllPendingPdfs() {
            queue.clear()
        }
    }

    private class FakeCloudSyncDataSource(
        private val configured: Boolean,
        private val workspaceId: String = "",
        initialRemote: CloudSessionPayload? = null,
        var simulateOffline: Boolean = false,
        private var failMediaUploadOnce: Boolean = false
    ) : CloudSyncDataSource {
        var storedPayload: CloudSessionPayload? = initialRemote
        val uploadedMediaList = mutableListOf<CloudPdfMediaPayload>()

        override fun isConfigured(): Boolean = configured
        override fun configuredWorkspaceId(): String = workspaceId

        override suspend fun fetchSession(workspaceId: String): CloudFetchResult {
            if (!configured) return CloudFetchResult.NotConfigured
            if (simulateOffline) return CloudFetchResult.NetworkError("Modo avión")
            val payload = storedPayload ?: return CloudFetchResult.NotFound
            return CloudFetchResult.Found(payload)
        }

        override suspend fun pushSession(payload: CloudSessionPayload): CloudPushResult {
            if (!configured) return CloudPushResult.NotConfigured
            if (simulateOffline) return CloudPushResult.NetworkError("Modo avión")
            storedPayload = payload
            return CloudPushResult.Success
        }

        override suspend fun uploadPdfMedia(payload: CloudPdfMediaPayload): CloudPushResult {
            if (!configured) return CloudPushResult.NotConfigured
            if (simulateOffline) return CloudPushResult.NetworkError("Modo avión")
            if (failMediaUploadOnce) {
                failMediaUploadOnce = false
                return CloudPushResult.NetworkError("Timeout temporal de subida multimedia")
            }
            uploadedMediaList.add(payload)
            return CloudPushResult.Success
        }

        override suspend fun fetchPdfMediaList(workspaceId: String): CloudMediaListResult {
            if (!configured) return CloudMediaListResult.NotConfigured
            if (simulateOffline) return CloudMediaListResult.NetworkError("Modo avión")
            return CloudMediaListResult.Success(uploadedMediaList.toList())
        }

        override suspend fun deletePdfMedia(workspaceId: String, mediaId: String): CloudPushResult {
            if (!configured) return CloudPushResult.NotConfigured
            if (simulateOffline) return CloudPushResult.NetworkError("Modo avión")
            uploadedMediaList.removeAll { it.id == mediaId }
            return CloudPushResult.Success
        }

        override suspend fun deleteAllPdfMedia(workspaceId: String): CloudPushResult {
            if (!configured) return CloudPushResult.NotConfigured
            if (simulateOffline) return CloudPushResult.NetworkError("Modo avión")
            uploadedMediaList.clear()
            return CloudPushResult.Success
        }
    }

    private class FakeCloudSyncScheduler : CloudSyncScheduler {
        var immediateSyncCount = 0
        var periodicSyncCount = 0

        override fun enqueueImmediateSync() {
            immediateSyncCount++
        }

        override fun schedulePeriodicSync() {
            periodicSyncCount++
        }
    }
}
