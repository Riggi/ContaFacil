package com.upiicsa.contafacil.data.local

import android.content.Context
import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.AccountRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.UUID

interface LegacySessionMigrator {
    suspend fun migrateIfNeeded()
}

/**
 * Migra por única ocasión las cuentas previamente almacenadas en formato JSON
 * dentro de SharedPreferences hacia la base de datos Room.
 */
class LegacySharedPreferencesMigrator(
    private val context: Context,
    private val accountEntryDao: AccountEntryDao,
    private val preferencesStore: SessionPreferencesStore
) : LegacySessionMigrator {

    private val mutex = Mutex()

    override suspend fun migrateIfNeeded() {
        mutex.withLock {
            if (preferencesStore.isLegacyEntriesMigrated()) return

            withContext(Dispatchers.IO) {
                val legacyPrefs = context.applicationContext.getSharedPreferences(
                    SessionPreferencesDataStore.LEGACY_PREFS_NAME,
                    Context.MODE_PRIVATE
                )

                val legacyJson = legacyPrefs.getString(LEGACY_KEY_ENTRIES, null)
                if (!legacyJson.isNullOrBlank() && accountEntryDao.count() == 0) {
                    val migratedEntries = parseLegacyEntries(legacyJson)
                    if (migratedEntries.isNotEmpty()) {
                        val now = System.currentTimeMillis()
                        val entities = migratedEntries.mapIndexed { index, entry ->
                            entry.toEntity(sortOrder = index, updatedAtMillis = now)
                        }
                        accountEntryDao.insertAll(entities)
                        preferencesStore.touchUpdatedAt(now)
                    }
                }

                if (legacyPrefs.contains(LEGACY_KEY_ENTRIES)) {
                    legacyPrefs.edit().remove(LEGACY_KEY_ENTRIES).apply()
                }
            }

            preferencesStore.markLegacyEntriesMigrated()
        }
    }

    private fun parseLegacyEntries(json: String): List<AccountEntry> {
        val result = mutableListOf<AccountEntry>()
        return runCatching {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val role = runCatching {
                    AccountRole.valueOf(item.getString("role"))
                }.getOrNull() ?: continue

                val amount = item.optLong("amountCents", 0L)
                if (amount <= 0L) continue

                result.add(
                    AccountEntry(
                        id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                        accountName = item.optString("accountName"),
                        role = role,
                        amountCents = amount
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val LEGACY_KEY_ENTRIES = "entries"
    }
}
