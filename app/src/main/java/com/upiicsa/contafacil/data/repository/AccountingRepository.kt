package com.upiicsa.contafacil.data.repository

import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.data.cloud.CloudFetchResult
import com.upiicsa.contafacil.data.cloud.CloudMediaListResult
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.cloud.CloudPushResult
import com.upiicsa.contafacil.data.cloud.CloudSessionPayload
import com.upiicsa.contafacil.data.cloud.CloudSyncDataSource
import com.upiicsa.contafacil.data.cloud.CloudSyncResult
import com.upiicsa.contafacil.data.cloud.CloudSyncScheduler
import com.upiicsa.contafacil.data.local.AccountEntryDao
import com.upiicsa.contafacil.data.local.LegacySessionMigrator
import com.upiicsa.contafacil.data.local.LocalPdfMediaStore
import com.upiicsa.contafacil.data.local.SessionPreferencesStore
import com.upiicsa.contafacil.data.local.toDomain
import com.upiicsa.contafacil.data.local.toEntity
import com.upiicsa.contafacil.domain.SessionData
import com.upiicsa.contafacil.domain.UserRole
import com.upiicsa.contafacil.util.AppLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SyncState {
    IDLE,
    PENDING_SYNC,
    SYNCING,
    SYNCED,
    LOCAL_ONLY,
    ERROR
}

interface AccountingRepository {
    val sessionFlow: Flow<SessionData>
    val syncState: StateFlow<SyncState>

    suspend fun ensureMigrated()
    suspend fun getSessionSnapshot(): SessionData
    suspend fun updateMetadata(
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String
    )

    suspend fun updateLocation(locationLabel: String)
    suspend fun updateUserRole(role: UserRole)
    suspend fun addAccount(entry: AccountEntry)
    suspend fun removeAccount(entryId: String)
    suspend fun clearAll()
    suspend fun stagePdfForCloudSync(
        fileName: String,
        pdfBytes: ByteArray,
        company: String = "",
        period: String = ""
    )

    suspend fun fetchCloudPdfs(): CloudMediaListResult
    suspend fun deleteCloudPdf(pdfId: String): CloudPushResult
    suspend fun deleteAllCloudPdfs(): CloudPushResult
    suspend fun syncWithCloud(): CloudSyncResult
}

/**
 * Única fuente de verdad (Single Source of Truth) con enfoque offline-first:
 * - Room almacena las cuentas contables.
 * - Preferences DataStore almacena empresa, periodo, responsables, ubicación GPS y estado de sync.
 * - LocalPdfMediaStore encola el último PDF exportado para respaldo multimedia offline-first.
 * - CloudSyncDataSource + WorkManager sincronizan datos y PDF entre dispositivos.
 */
class DefaultAccountingRepository(
    private val accountEntryDao: AccountEntryDao,
    private val preferencesStore: SessionPreferencesStore,
    private val legacyMigrator: LegacySessionMigrator,
    private val cloudSyncDataSource: CloudSyncDataSource,
    private val cloudSyncScheduler: CloudSyncScheduler,
    private val localPdfMediaStore: LocalPdfMediaStore? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : AccountingRepository {

    private val syncMutex = Mutex()
    private val _syncState = MutableStateFlow(
        if (cloudSyncDataSource.isConfigured()) SyncState.IDLE else SyncState.LOCAL_ONLY
    )

    override val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    override val sessionFlow: Flow<SessionData> = combine(
        accountEntryDao.observeAll(),
        preferencesStore.metadataFlow
    ) { entities, metadata ->
        SessionData(
            company = metadata.company,
            period = metadata.period,
            elaboratedBy = metadata.elaboratedBy,
            authorizedBy = metadata.authorizedBy,
            locationLabel = metadata.locationLabel,
            userRole = metadata.userRole,
            entries = entities.map { it.toDomain() },
            updatedAtMillis = metadata.updatedAtMillis,
            lastSyncedAtMillis = metadata.lastSyncedAtMillis,
            lastRemotePullAtMillis = metadata.lastRemotePullAtMillis,
            workspaceId = metadata.workspaceId
        )
    }

    override suspend fun ensureMigrated() {
        legacyMigrator.migrateIfNeeded()
        preferencesStore.ensureWorkspaceId(cloudSyncDataSource.configuredWorkspaceId())
    }

    override suspend fun getSessionSnapshot(): SessionData {
        ensureMigrated()
        val metadata = preferencesStore.getMetadata()
        val entries = accountEntryDao.getAll().map { it.toDomain() }
        return SessionData(
            company = metadata.company,
            period = metadata.period,
            elaboratedBy = metadata.elaboratedBy,
            authorizedBy = metadata.authorizedBy,
            locationLabel = metadata.locationLabel,
            userRole = metadata.userRole,
            entries = entries,
            updatedAtMillis = metadata.updatedAtMillis,
            lastSyncedAtMillis = metadata.lastSyncedAtMillis,
            lastRemotePullAtMillis = metadata.lastRemotePullAtMillis,
            workspaceId = metadata.workspaceId
        )
    }

    override suspend fun updateMetadata(
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String
    ) {
        ensureMigrated()
        val current = preferencesStore.getMetadata()
        if (
            current.company == company &&
            current.period == period &&
            current.elaboratedBy == elaboratedBy &&
            current.authorizedBy == authorizedBy
        ) {
            return
        }

        preferencesStore.updateMetadata(
            company = company,
            period = period,
            elaboratedBy = elaboratedBy,
            authorizedBy = authorizedBy,
            updatedAtMillis = clock()
        )
        AppLog.i("DB", "DataStore metadatos actualizados (empresa='$company', periodo='$period')")
        markPendingAndScheduleSync()
    }

    override suspend fun updateLocation(locationLabel: String) {
        ensureMigrated()
        val trimmed = locationLabel.trim()
        val current = preferencesStore.getMetadata()
        if (current.locationLabel == trimmed) return

        preferencesStore.updateLocation(
            locationLabel = trimmed,
            updatedAtMillis = clock()
        )
        AppLog.i("GPS", "DataStore sede GPS guardada: '$trimmed'")
        markPendingAndScheduleSync()
    }

    override suspend fun updateUserRole(role: UserRole) {
        ensureMigrated()
        preferencesStore.updateUserRole(role)
        AppLog.i("ROLE", "DataStore rol activo guardado: ${role.name}")
    }

    override suspend fun addAccount(entry: AccountEntry) {
        ensureMigrated()
        val now = clock()
        val nextOrder = (accountEntryDao.getMaxSortOrder() ?: -1) + 1
        accountEntryDao.insert(
            entry.toEntity(
                sortOrder = nextOrder,
                updatedAtMillis = now
            )
        )
        preferencesStore.touchUpdatedAt(now)
        AppLog.i("DB", "Room INSERT cuenta='${entry.accountName}' rol=${entry.role.name} centavos=${entry.amountCents}")
        markPendingAndScheduleSync()
    }

    override suspend fun removeAccount(entryId: String) {
        ensureMigrated()
        val now = clock()
        accountEntryDao.deleteById(entryId)
        preferencesStore.touchUpdatedAt(now)
        AppLog.i("DB", "Room DELETE cuenta id=$entryId")
        markPendingAndScheduleSync()
    }

    override suspend fun clearAll() {
        ensureMigrated()
        val now = clock()
        accountEntryDao.deleteAll()
        preferencesStore.clearSession(now)
        localPdfMediaStore?.clearAllPendingPdfs()
        AppLog.i("DB", "Room + DataStore + cola PDF limpiados")
        markPendingAndScheduleSync()
    }

    override suspend fun stagePdfForCloudSync(
        fileName: String,
        pdfBytes: ByteArray,
        company: String,
        period: String
    ) {
        if (pdfBytes.isEmpty()) return
        ensureMigrated()
        localPdfMediaStore?.savePendingPdf(
            fileName = fileName,
            pdfBytes = pdfBytes,
            updatedAtMillis = clock(),
            company = company,
            period = period
        )
        AppLog.i("OFFLINE", "PDF encolado para nube: '$fileName' (${pdfBytes.size} bytes)")
        markPendingAndScheduleSync()
    }

    override suspend fun fetchCloudPdfs(): CloudMediaListResult {
        if (!cloudSyncDataSource.isConfigured()) {
            return CloudMediaListResult.NotConfigured
        }
        ensureMigrated()
        val workspaceId = preferencesStore.ensureWorkspaceId(
            cloudSyncDataSource.configuredWorkspaceId()
        )
        return cloudSyncDataSource.fetchPdfMediaList(workspaceId)
    }

    override suspend fun deleteCloudPdf(pdfId: String): CloudPushResult {
        if (!cloudSyncDataSource.isConfigured()) {
            return CloudPushResult.NotConfigured
        }
        ensureMigrated()
        val workspaceId = preferencesStore.ensureWorkspaceId(
            cloudSyncDataSource.configuredWorkspaceId()
        )
        localPdfMediaStore?.removePendingPdf(pdfId)
        return cloudSyncDataSource.deletePdfMedia(workspaceId, pdfId)
    }

    override suspend fun deleteAllCloudPdfs(): CloudPushResult {
        if (!cloudSyncDataSource.isConfigured()) {
            return CloudPushResult.NotConfigured
        }
        ensureMigrated()
        val workspaceId = preferencesStore.ensureWorkspaceId(
            cloudSyncDataSource.configuredWorkspaceId()
        )
        localPdfMediaStore?.clearAllPendingPdfs()
        return cloudSyncDataSource.deleteAllPdfMedia(workspaceId)
    }

    override suspend fun syncWithCloud(): CloudSyncResult = syncMutex.withLock {
        if (!cloudSyncDataSource.isConfigured()) {
            _syncState.value = SyncState.LOCAL_ONLY
            return@withLock CloudSyncResult.NotConfigured
        }

        _syncState.value = SyncState.SYNCING
        ensureMigrated()

        val workspaceId = preferencesStore.ensureWorkspaceId(
            cloudSyncDataSource.configuredWorkspaceId()
        )
        val local = getSessionSnapshot().copy(workspaceId = workspaceId)

        val sessionResult = when (val remoteResult = cloudSyncDataSource.fetchSession(workspaceId)) {
            CloudFetchResult.NotConfigured -> {
                _syncState.value = SyncState.LOCAL_ONLY
                return@withLock CloudSyncResult.NotConfigured
            }

            is CloudFetchResult.NetworkError -> {
                _syncState.value = SyncState.PENDING_SYNC
                AppLog.w("SYNC", "Sin red durante GET sesión -> estado PENDING_SYNC (${remoteResult.message})")
                return@withLock CloudSyncResult.NetworkError(remoteResult.message)
            }

            is CloudFetchResult.HttpError -> {
                _syncState.value = SyncState.ERROR
                AppLog.w("SYNC", "Error HTTP ${remoteResult.code} durante GET sesión")
                return@withLock CloudSyncResult.HttpError(remoteResult.code, remoteResult.message)
            }

            CloudFetchResult.NotFound -> {
                if (local.isBlank && local.updatedAtMillis == 0L) {
                    val syncedAt = clock()
                    preferencesStore.markSynced(syncedAt)
                    CloudSyncResult.UpToDate(syncedAt)
                } else {
                    pushLocalSnapshot(local)
                }
            }

            is CloudFetchResult.Found -> {
                val remote = remoteResult.payload
                when {
                    remote.updatedAtMillis > local.updatedAtMillis -> {
                        val syncedAt = clock()
                        val entities = remote.entries.mapIndexed { index, entry ->
                            entry.toEntity(
                                sortOrder = index,
                                updatedAtMillis = remote.updatedAtMillis
                            )
                        }
                        accountEntryDao.replaceAll(entities)
                        preferencesStore.applyRemoteMetadata(
                            company = remote.company,
                            period = remote.period,
                            elaboratedBy = remote.elaboratedBy,
                            authorizedBy = remote.authorizedBy,
                            locationLabel = remote.locationLabel,
                            updatedAtMillis = remote.updatedAtMillis,
                            syncedAtMillis = syncedAt
                        )
                        CloudSyncResult.PulledRemote(syncedAt)
                    }

                    local.updatedAtMillis > remote.updatedAtMillis -> {
                        pushLocalSnapshot(local)
                    }

                    else -> {
                        val syncedAt = clock()
                        preferencesStore.markSynced(syncedAt)
                        CloudSyncResult.UpToDate(syncedAt)
                    }
                }
            }
        }

        if (sessionResult is CloudSyncResult.NetworkError) {
            _syncState.value = SyncState.PENDING_SYNC
            return@withLock sessionResult
        }
        if (sessionResult is CloudSyncResult.HttpError) {
            _syncState.value = SyncState.ERROR
            return@withLock sessionResult
        }

        // Subir respaldo multimedia del PDF encolado offline (si existe).
        val mediaSyncFailure = syncPendingPdfMedia(workspaceId)
        if (mediaSyncFailure != null) {
            _syncState.value = if (mediaSyncFailure is CloudSyncResult.NetworkError) {
                SyncState.PENDING_SYNC
            } else {
                SyncState.ERROR
            }
            return@withLock mediaSyncFailure
        }

        _syncState.value = SyncState.SYNCED
        AppLog.i("SYNC", "Sincronización completada -> estado SYNCED (resultado=${sessionResult::class.simpleName}, workspace=$workspaceId)")
        sessionResult
    }

    private suspend fun syncPendingPdfMedia(workspaceId: String): CloudSyncResult? {
        val pendingPdfs = localPdfMediaStore?.loadPendingPdfs().orEmpty()
        for (pendingPdf in pendingPdfs) {
            val payload = CloudPdfMediaPayload.fromBytes(
                workspaceId = workspaceId,
                fileName = pendingPdf.fileName,
                pdfBytes = pendingPdf.pdfBytes,
                updatedAtMillis = pendingPdf.updatedAtMillis,
                company = pendingPdf.company,
                period = pendingPdf.period,
                id = pendingPdf.id
            )
            when (val uploadResult = cloudSyncDataSource.uploadPdfMedia(payload)) {
                CloudPushResult.NotConfigured -> return null
                CloudPushResult.Success -> {
                    localPdfMediaStore?.removePendingPdf(pendingPdf.id)
                    AppLog.i("SYNC", "PDF encolado subido y retirado de cola local: '${pendingPdf.fileName}'")
                }

                is CloudPushResult.NetworkError -> {
                    return CloudSyncResult.NetworkError(uploadResult.message)
                }

                is CloudPushResult.HttpError -> {
                    return CloudSyncResult.HttpError(
                        uploadResult.code,
                        uploadResult.message
                    )
                }
            }
        }
        return null
    }

    private suspend fun pushLocalSnapshot(local: SessionData): CloudSyncResult {
        val payload = CloudSessionPayload.fromSessionData(local)
        return when (val pushResult = cloudSyncDataSource.pushSession(payload)) {
            CloudPushResult.NotConfigured -> CloudSyncResult.NotConfigured
            CloudPushResult.Success -> {
                val syncedAt = clock()
                preferencesStore.markSynced(syncedAt)
                CloudSyncResult.PushedLocal(syncedAt)
            }

            is CloudPushResult.NetworkError -> CloudSyncResult.NetworkError(pushResult.message)
            is CloudPushResult.HttpError -> CloudSyncResult.HttpError(
                pushResult.code,
                pushResult.message
            )
        }
    }

    private fun markPendingAndScheduleSync() {
        if (cloudSyncDataSource.isConfigured()) {
            _syncState.value = SyncState.PENDING_SYNC
            AppLog.i("SYNC", "Cambio local guardado -> estado PENDING_SYNC (WorkManager encolado)")
            cloudSyncScheduler.enqueueImmediateSync()
        } else {
            _syncState.value = SyncState.LOCAL_ONLY
        }
    }
}
