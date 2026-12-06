package com.upiicsa.contafacil.data.cloud

import org.json.JSONObject
import java.util.Base64

sealed interface CloudFetchResult {
    data object NotConfigured : CloudFetchResult
    data object NotFound : CloudFetchResult
    data class Found(val payload: CloudSessionPayload) : CloudFetchResult
    data class NetworkError(val message: String) : CloudFetchResult
    data class HttpError(val code: Int, val message: String) : CloudFetchResult
}

sealed interface CloudPushResult {
    data object NotConfigured : CloudPushResult
    data object Success : CloudPushResult
    data class NetworkError(val message: String) : CloudPushResult
    data class HttpError(val code: Int, val message: String) : CloudPushResult
}

sealed interface CloudSyncResult {
    data object NotConfigured : CloudSyncResult
    data class PushedLocal(val syncedAtMillis: Long) : CloudSyncResult
    data class PulledRemote(val syncedAtMillis: Long) : CloudSyncResult
    data class UpToDate(val syncedAtMillis: Long) : CloudSyncResult
    data class NetworkError(val message: String) : CloudSyncResult
    data class HttpError(val code: Int, val message: String) : CloudSyncResult
}

sealed interface CloudMediaListResult {
    data object NotConfigured : CloudMediaListResult
    data class Success(val items: List<CloudPdfMediaPayload>) : CloudMediaListResult
    data class NetworkError(val message: String) : CloudMediaListResult
    data class HttpError(val code: Int, val message: String) : CloudMediaListResult
}

data class CloudPdfMediaPayload(
    val id: String,
    val workspaceId: String,
    val fileName: String,
    val company: String = "",
    val period: String = "",
    val mimeType: String = "application/pdf",
    val sizeBytes: Int,
    val updatedAtMillis: Long,
    val base64Data: String
) {
    fun toJson(): String = JSONObject().apply {
        put("id", id)
        put("workspaceId", workspaceId)
        put("fileName", fileName)
        put("company", company)
        put("period", period)
        put("mimeType", mimeType)
        put("sizeBytes", sizeBytes)
        put("updatedAtMillis", updatedAtMillis)
        put("base64Data", base64Data)
    }.toString()

    fun decodeBytes(): ByteArray? = runCatching {
        Base64.getDecoder().decode(base64Data)
    }.getOrNull()

    companion object {
        fun fromBytes(
            workspaceId: String,
            fileName: String,
            pdfBytes: ByteArray,
            updatedAtMillis: Long,
            company: String = "",
            period: String = "",
            id: String = "pdf_$updatedAtMillis"
        ): CloudPdfMediaPayload = CloudPdfMediaPayload(
            id = id,
            workspaceId = workspaceId,
            fileName = fileName,
            company = company,
            period = period,
            sizeBytes = pdfBytes.size,
            updatedAtMillis = updatedAtMillis,
            base64Data = Base64.getEncoder().encodeToString(pdfBytes)
        )

        fun fromJsonObject(fallbackId: String, obj: JSONObject): CloudPdfMediaPayload? {
            val base64 = obj.optString("base64Data").trim()
            if (base64.isEmpty()) return null
            val fileName = obj.optString("fileName").trim().ifBlank { "Estados_Financieros.pdf" }
            val updatedAt = obj.optLong("updatedAtMillis", 0L)
            return CloudPdfMediaPayload(
                id = obj.optString("id").ifBlank { fallbackId },
                workspaceId = obj.optString("workspaceId"),
                fileName = fileName,
                company = obj.optString("company"),
                period = obj.optString("period"),
                mimeType = obj.optString("mimeType").ifBlank { "application/pdf" },
                sizeBytes = obj.optInt("sizeBytes", base64.length * 3 / 4),
                updatedAtMillis = updatedAt,
                base64Data = base64
            )
        }

        fun parseListJson(raw: String): List<CloudPdfMediaPayload> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed == "null") return emptyList()

            return runCatching {
                val results = mutableListOf<CloudPdfMediaPayload>()
                if (trimmed.startsWith("[")) {
                    val array = org.json.JSONArray(trimmed)
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        fromJsonObject("pdf_$i", obj)?.let { results.add(it) }
                    }
                } else {
                    val root = JSONObject(trimmed)
                    // Soporta tanto mapa { id -> payload } como un único objeto payload
                    if (root.has("base64Data")) {
                        fromJsonObject("latest_pdf", root)?.let { results.add(it) }
                    } else {
                        val keys = root.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val obj = root.optJSONObject(key) ?: continue
                            fromJsonObject(key, obj)?.let { results.add(it) }
                        }
                    }
                }
                results.sortedByDescending { it.updatedAtMillis }
            }.getOrDefault(emptyList())
        }
    }
}

interface CloudSyncDataSource {
    fun isConfigured(): Boolean
    fun configuredWorkspaceId(): String
    suspend fun fetchSession(workspaceId: String): CloudFetchResult
    suspend fun pushSession(payload: CloudSessionPayload): CloudPushResult
    suspend fun uploadPdfMedia(payload: CloudPdfMediaPayload): CloudPushResult
    suspend fun fetchPdfMediaList(workspaceId: String): CloudMediaListResult
    suspend fun deletePdfMedia(workspaceId: String, mediaId: String): CloudPushResult
    suspend fun deleteAllPdfMedia(workspaceId: String): CloudPushResult
}
