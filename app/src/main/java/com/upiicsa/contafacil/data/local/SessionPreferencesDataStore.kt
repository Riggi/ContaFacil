package com.upiicsa.contafacil.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.upiicsa.contafacil.domain.SessionMetadata
import com.upiicsa.contafacil.domain.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.UUID

interface SessionPreferencesStore {
    val metadataFlow: Flow<SessionMetadata>
    suspend fun getMetadata(): SessionMetadata
    suspend fun updateMetadata(
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String,
        updatedAtMillis: Long
    )

    suspend fun updateLocation(
        locationLabel: String,
        updatedAtMillis: Long
    )

    suspend fun updateUserRole(role: UserRole)

    suspend fun touchUpdatedAt(updatedAtMillis: Long)
    suspend fun markSynced(syncedAtMillis: Long)
    suspend fun ensureWorkspaceId(configuredWorkspaceId: String): String
    suspend fun applyRemoteMetadata(
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String,
        locationLabel: String,
        updatedAtMillis: Long,
        syncedAtMillis: Long
    )

    suspend fun clearSession(updatedAtMillis: Long)
    suspend fun isLegacyEntriesMigrated(): Boolean
    suspend fun markLegacyEntriesMigrated()
}

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = SessionPreferencesDataStore.DATASTORE_NAME,
    produceMigrations = { context ->
        listOf(
            SharedPreferencesMigration(
                context = context,
                sharedPreferencesName = SessionPreferencesDataStore.LEGACY_PREFS_NAME,
                keysToMigrate = setOf(
                    "company",
                    "period",
                    "elaborated_by",
                    "authorized_by"
                )
            )
        )
    }
)

class SessionPreferencesDataStore(
    private val context: Context
) : SessionPreferencesStore {

    private val dataStore: DataStore<Preferences>
        get() = context.applicationContext.sessionDataStore

    override val metadataFlow: Flow<SessionMetadata> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toSessionMetadata() }

    override suspend fun getMetadata(): SessionMetadata = metadataFlow.first()

    override suspend fun updateMetadata(
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String,
        updatedAtMillis: Long
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_COMPANY] = company
            prefs[KEY_PERIOD] = period
            prefs[KEY_ELABORATED_BY] = elaboratedBy
            prefs[KEY_AUTHORIZED_BY] = authorizedBy
            prefs[KEY_UPDATED_AT] = updatedAtMillis
        }
    }

    override suspend fun updateLocation(
        locationLabel: String,
        updatedAtMillis: Long
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_LOCATION_LABEL] = locationLabel
            prefs[KEY_UPDATED_AT] = updatedAtMillis
        }
    }

    override suspend fun updateUserRole(role: UserRole) {
        dataStore.edit { prefs ->
            prefs[KEY_USER_ROLE] = role.name
        }
    }

    override suspend fun touchUpdatedAt(updatedAtMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_UPDATED_AT] = updatedAtMillis
        }
    }

    override suspend fun markSynced(syncedAtMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SYNCED_AT] = syncedAtMillis
        }
    }

    override suspend fun ensureWorkspaceId(configuredWorkspaceId: String): String {
        val trimmedConfig = configuredWorkspaceId.trim()
        if (trimmedConfig.isNotEmpty()) {
            dataStore.edit { prefs ->
                if (prefs[KEY_WORKSPACE_ID] != trimmedConfig) {
                    prefs[KEY_WORKSPACE_ID] = trimmedConfig
                }
            }
            return trimmedConfig
        }

        val current = getMetadata().workspaceId
        if (current.isNotBlank()) return current

        val generated = UUID.randomUUID().toString()
        dataStore.edit { prefs ->
            val existing = prefs[KEY_WORKSPACE_ID]
            if (existing.isNullOrBlank()) {
                prefs[KEY_WORKSPACE_ID] = generated
            }
        }
        return getMetadata().workspaceId.ifBlank { generated }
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
        dataStore.edit { prefs ->
            prefs[KEY_COMPANY] = company
            prefs[KEY_PERIOD] = period
            prefs[KEY_ELABORATED_BY] = elaboratedBy
            prefs[KEY_AUTHORIZED_BY] = authorizedBy
            prefs[KEY_LOCATION_LABEL] = locationLabel
            prefs[KEY_UPDATED_AT] = updatedAtMillis
            prefs[KEY_LAST_SYNCED_AT] = syncedAtMillis
            prefs[KEY_LAST_REMOTE_PULL_AT] = syncedAtMillis
        }
    }

    override suspend fun clearSession(updatedAtMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_COMPANY] = ""
            prefs[KEY_PERIOD] = ""
            prefs[KEY_ELABORATED_BY] = ""
            prefs[KEY_AUTHORIZED_BY] = ""
            prefs[KEY_LOCATION_LABEL] = ""
            prefs[KEY_UPDATED_AT] = updatedAtMillis
        }
    }

    override suspend fun isLegacyEntriesMigrated(): Boolean {
        return dataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .map { prefs -> prefs[KEY_LEGACY_ENTRIES_MIGRATED] ?: false }
            .first()
    }

    override suspend fun markLegacyEntriesMigrated() {
        dataStore.edit { prefs ->
            prefs[KEY_LEGACY_ENTRIES_MIGRATED] = true
        }
    }

    private fun Preferences.toSessionMetadata(): SessionMetadata = SessionMetadata(
        company = this[KEY_COMPANY].orEmpty(),
        period = this[KEY_PERIOD].orEmpty(),
        elaboratedBy = this[KEY_ELABORATED_BY].orEmpty(),
        authorizedBy = this[KEY_AUTHORIZED_BY].orEmpty(),
        locationLabel = this[KEY_LOCATION_LABEL].orEmpty(),
        userRole = UserRole.fromStored(this[KEY_USER_ROLE]),
        updatedAtMillis = this[KEY_UPDATED_AT] ?: 0L,
        lastSyncedAtMillis = this[KEY_LAST_SYNCED_AT] ?: 0L,
        lastRemotePullAtMillis = this[KEY_LAST_REMOTE_PULL_AT] ?: 0L,
        workspaceId = this[KEY_WORKSPACE_ID].orEmpty()
    )

    companion object {
        const val DATASTORE_NAME = "conta_facil_preferences"
        const val LEGACY_PREFS_NAME = "conta_facil_session"

        private val KEY_COMPANY = stringPreferencesKey("company")
        private val KEY_PERIOD = stringPreferencesKey("period")
        private val KEY_ELABORATED_BY = stringPreferencesKey("elaborated_by")
        private val KEY_AUTHORIZED_BY = stringPreferencesKey("authorized_by")
        private val KEY_LOCATION_LABEL = stringPreferencesKey("location_label")
        private val KEY_USER_ROLE = stringPreferencesKey("user_role")
        private val KEY_UPDATED_AT = longPreferencesKey("updated_at_millis")
        private val KEY_LAST_SYNCED_AT = longPreferencesKey("last_synced_at_millis")
        private val KEY_LAST_REMOTE_PULL_AT = longPreferencesKey("last_remote_pull_at_millis")
        private val KEY_WORKSPACE_ID = stringPreferencesKey("workspace_id")
        private val KEY_LEGACY_ENTRIES_MIGRATED = booleanPreferencesKey("legacy_entries_migrated")
    }
}
