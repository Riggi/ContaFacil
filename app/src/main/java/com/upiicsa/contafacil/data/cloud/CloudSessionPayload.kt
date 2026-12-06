package com.upiicsa.contafacil.data.cloud

import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.AccountRole
import com.upiicsa.contafacil.domain.SessionData
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class CloudSessionPayload(
    val workspaceId: String,
    val company: String,
    val period: String,
    val elaboratedBy: String,
    val authorizedBy: String,
    val locationLabel: String = "",
    val updatedAtMillis: Long,
    val entries: List<AccountEntry>
) {

    fun toJson(): String {
        val entriesArray = JSONArray()
        entries.forEachIndexed { index, entry ->
            entriesArray.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("accountName", entry.accountName)
                    put("role", entry.role.name)
                    put("amountCents", entry.amountCents)
                    put("sortOrder", index)
                }
            )
        }

        return JSONObject().apply {
            put("workspaceId", workspaceId)
            put("company", company)
            put("period", period)
            put("elaboratedBy", elaboratedBy)
            put("authorizedBy", authorizedBy)
            put("locationLabel", locationLabel)
            put("updatedAtMillis", updatedAtMillis)
            put("entries", entriesArray)
        }.toString()
    }

    companion object {
        fun fromSessionData(session: SessionData): CloudSessionPayload = CloudSessionPayload(
            workspaceId = session.workspaceId,
            company = session.company,
            period = session.period,
            elaboratedBy = session.elaboratedBy,
            authorizedBy = session.authorizedBy,
            locationLabel = session.locationLabel,
            updatedAtMillis = session.updatedAtMillis,
            entries = session.entries
        )

        fun fromJson(raw: String): CloudSessionPayload? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed == "null") return null

            return runCatching {
                val root = JSONObject(trimmed)
                val rawItems = mutableListOf<JSONObject>()
                val entriesArray = root.optJSONArray("entries")
                if (entriesArray != null) {
                    for (i in 0 until entriesArray.length()) {
                        entriesArray.optJSONObject(i)?.let { rawItems.add(it) }
                    }
                } else {
                    val entriesObject = root.optJSONObject("entries")
                    if (entriesObject != null) {
                        val keys = entriesObject.keys()
                        while (keys.hasNext()) {
                            entriesObject.optJSONObject(keys.next())?.let { rawItems.add(it) }
                        }
                        rawItems.sortBy { it.optInt("sortOrder", Int.MAX_VALUE) }
                    }
                }

                val parsedEntries = mutableListOf<AccountEntry>()

                for (item in rawItems) {
                    val role = runCatching {
                        AccountRole.valueOf(item.optString("role"))
                    }.getOrNull() ?: continue

                    val amountCents = item.optLong("amountCents", 0L)
                    if (amountCents <= 0L) continue

                    val accountName = item.optString("accountName").trim()
                    if (accountName.isEmpty()) continue

                    parsedEntries.add(
                        AccountEntry(
                            id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                            accountName = accountName,
                            role = role,
                            amountCents = amountCents
                        )
                    )
                }

                CloudSessionPayload(
                    workspaceId = root.optString("workspaceId"),
                    company = root.optString("company"),
                    period = root.optString("period"),
                    elaboratedBy = root.optString("elaboratedBy"),
                    authorizedBy = root.optString("authorizedBy"),
                    locationLabel = root.optString("locationLabel"),
                    updatedAtMillis = root.optLong("updatedAtMillis", 0L),
                    entries = parsedEntries
                )
            }.getOrNull()
        }
    }
}
