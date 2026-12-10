package com.upiicsa.contafacil.data.cloud

import com.upiicsa.contafacil.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Cliente HTTP/REST para sincronización en la nube.
 *
 * Compatible con:
 * - Firebase Realtime Database REST API (URL terminada en .firebaseio.com o .firebasedatabase.app)
 * - Cualquier backend REST JSON con rutas GET/PUT en {baseUrl}/sessions/{workspaceId}
 *
 * Cuando no se configura CLOUD_SYNC_BASE_URL, responde [CloudFetchResult.NotConfigured] /
 * [CloudPushResult.NotConfigured] para operar sin errores en modo local offline-first.
 */
class HttpCloudSyncDataSource(
    private val config: CloudSyncConfig
) : CloudSyncDataSource {

    override fun isConfigured(): Boolean = config.isConfigured

    override fun configuredWorkspaceId(): String = config.workspaceId

    override suspend fun fetchSession(workspaceId: String): CloudFetchResult {
        if (!config.isConfigured) return CloudFetchResult.NotConfigured

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val endpoint = buildEndpointUrl(workspaceId)
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MILLIS
                    readTimeout = TIMEOUT_MILLIS
                    setRequestProperty("Accept", "application/json")
                    applyAuthHeader(this)
                }

                val code = connection.responseCode
                AppLog.i("CLOUD", "GET ${sanitizeEndpoint(endpoint)} -> HTTP $code (sesión)")
                when {
                    code == HttpURLConnection.HTTP_NOT_FOUND -> CloudFetchResult.NotFound
                    code in 200..299 -> {
                        val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val payload = CloudSessionPayload.fromJson(body)
                        if (payload == null) {
                            CloudFetchResult.NotFound
                        } else {
                            CloudFetchResult.Found(payload)
                        }
                    }

                    else -> {
                        val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        CloudFetchResult.HttpError(code, errorBody ?: "HTTP $code")
                    }
                }
            } catch (ex: IOException) {
                CloudFetchResult.NetworkError(ex.localizedMessage ?: "Error de red")
            } finally {
                connection?.disconnect()
            }
        }
    }

    override suspend fun pushSession(payload: CloudSessionPayload): CloudPushResult {
        if (!config.isConfigured) return CloudPushResult.NotConfigured

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val endpoint = buildEndpointUrl(payload.workspaceId)
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    doOutput = true
                    connectTimeout = TIMEOUT_MILLIS
                    readTimeout = TIMEOUT_MILLIS
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    applyAuthHeader(this)
                }

                connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(payload.toJson())
                }

                val code = connection.responseCode
                AppLog.i("CLOUD", "PUT ${sanitizeEndpoint(endpoint)} -> HTTP $code (${payload.entries.size} cuentas)")
                if (code in 200..299) {
                    CloudPushResult.Success
                } else {
                    val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    CloudPushResult.HttpError(code, errorBody ?: "HTTP $code")
                }
            } catch (ex: IOException) {
                CloudPushResult.NetworkError(ex.localizedMessage ?: "Error de red")
            } finally {
                connection?.disconnect()
            }
        }
    }

    override suspend fun uploadPdfMedia(payload: CloudPdfMediaPayload): CloudPushResult {
        if (!config.isConfigured) return CloudPushResult.NotConfigured

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val endpoint = buildMediaItemEndpointUrl(payload.workspaceId, payload.id)
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    doOutput = true
                    connectTimeout = TIMEOUT_MILLIS
                    readTimeout = MEDIA_TIMEOUT_MILLIS
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    applyAuthHeader(this)
                }

                connection.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
                    writer.write(payload.toJson())
                }

                val code = connection.responseCode
                AppLog.i("CLOUD", "PUT ${sanitizeEndpoint(endpoint)} -> HTTP $code (PDF '${payload.fileName}', ${payload.sizeBytes} bytes)")
                if (code in 200..299) {
                    CloudPushResult.Success
                } else {
                    val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    CloudPushResult.HttpError(code, errorBody ?: "HTTP $code")
                }
            } catch (ex: IOException) {
                CloudPushResult.NetworkError(ex.localizedMessage ?: "Error de red")
            } finally {
                connection?.disconnect()
            }
        }
    }

    override suspend fun fetchPdfMediaList(workspaceId: String): CloudMediaListResult {
        if (!config.isConfigured) return CloudMediaListResult.NotConfigured

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val endpoint = buildMediaListEndpointUrl(workspaceId)
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MILLIS
                    readTimeout = MEDIA_TIMEOUT_MILLIS
                    setRequestProperty("Accept", "application/json")
                    applyAuthHeader(this)
                }

                val code = connection.responseCode
                AppLog.i("CLOUD", "GET ${sanitizeEndpoint(endpoint)} -> HTTP $code (lista PDFs)")
                when {
                    code == HttpURLConnection.HTTP_NOT_FOUND ->
                        CloudMediaListResult.Success(emptyList())

                    code in 200..299 -> {
                        val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        CloudMediaListResult.Success(CloudPdfMediaPayload.parseListJson(body))
                    }

                    else -> {
                        val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        CloudMediaListResult.HttpError(code, errorBody ?: "HTTP $code")
                    }
                }
            } catch (ex: IOException) {
                CloudMediaListResult.NetworkError(ex.localizedMessage ?: "Error de red")
            } finally {
                connection?.disconnect()
            }
        }
    }

    override suspend fun deletePdfMedia(workspaceId: String, mediaId: String): CloudPushResult {
        return executeDelete(buildMediaItemEndpointUrl(workspaceId, mediaId))
    }

    override suspend fun deleteAllPdfMedia(workspaceId: String): CloudPushResult {
        return executeDelete(buildMediaListEndpointUrl(workspaceId))
    }

    private suspend fun executeDelete(endpoint: String): CloudPushResult {
        if (!config.isConfigured) return CloudPushResult.NotConfigured

        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "DELETE"
                    connectTimeout = TIMEOUT_MILLIS
                    readTimeout = TIMEOUT_MILLIS
                    setRequestProperty("Accept", "application/json")
                    applyAuthHeader(this)
                }

                val code = connection.responseCode
                AppLog.i("CLOUD", "DELETE ${sanitizeEndpoint(endpoint)} -> HTTP $code")
                if (code in 200..299 || code == HttpURLConnection.HTTP_NOT_FOUND) {
                    CloudPushResult.Success
                } else {
                    val errorBody = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    CloudPushResult.HttpError(code, errorBody ?: "HTTP $code")
                }
            } catch (ex: IOException) {
                CloudPushResult.NetworkError(ex.localizedMessage ?: "Error de red")
            } finally {
                connection?.disconnect()
            }
        }
    }

    internal fun buildEndpointUrl(workspaceId: String): String {
        val base = config.baseUrl.trimEnd('/')
        val safeWorkspace = URLEncoder.encode(workspaceId.ifBlank { "default" }, "UTF-8")
        return if (isFirebaseRealtimeUrl(base)) {
            val path = "$base/esrsf_sessions/$safeWorkspace.json"
            if (config.apiKey.isNotBlank()) {
                val encodedAuth = URLEncoder.encode(config.apiKey, "UTF-8")
                "$path?auth=$encodedAuth"
            } else {
                path
            }
        } else {
            "$base/sessions/$safeWorkspace"
        }
    }

    internal fun buildMediaListEndpointUrl(workspaceId: String): String {
        val base = config.baseUrl.trimEnd('/')
        val safeWorkspace = URLEncoder.encode(workspaceId.ifBlank { "default" }, "UTF-8")
        return if (isFirebaseRealtimeUrl(base)) {
            val path = "$base/esrsf_media/$safeWorkspace/pdfs.json"
            if (config.apiKey.isNotBlank()) {
                val encodedAuth = URLEncoder.encode(config.apiKey, "UTF-8")
                "$path?auth=$encodedAuth"
            } else {
                path
            }
        } else {
            "$base/sessions/$safeWorkspace/media/pdfs"
        }
    }

    internal fun buildMediaItemEndpointUrl(workspaceId: String, mediaId: String): String {
        val base = config.baseUrl.trimEnd('/')
        val safeWorkspace = URLEncoder.encode(workspaceId.ifBlank { "default" }, "UTF-8")
        val safeId = URLEncoder.encode(mediaId.ifBlank { "latest_pdf" }, "UTF-8")
        return if (isFirebaseRealtimeUrl(base)) {
            val path = "$base/esrsf_media/$safeWorkspace/pdfs/$safeId.json"
            if (config.apiKey.isNotBlank()) {
                val encodedAuth = URLEncoder.encode(config.apiKey, "UTF-8")
                "$path?auth=$encodedAuth"
            } else {
                path
            }
        } else {
            "$base/sessions/$safeWorkspace/media/pdfs/$safeId"
        }
    }

    private fun applyAuthHeader(connection: HttpURLConnection) {
        if (config.apiKey.isNotBlank() && !isFirebaseRealtimeUrl(config.baseUrl)) {
            connection.setRequestProperty("Authorization", "Bearer ${config.apiKey}")
        }
    }

    private fun sanitizeEndpoint(endpoint: String): String =
        endpoint.substringBefore('?')

    private fun isFirebaseRealtimeUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains(".firebaseio.com") || lower.contains(".firebasedatabase.app")
    }

    companion object {
        private const val TIMEOUT_MILLIS = 10_000
        private const val MEDIA_TIMEOUT_MILLIS = 20_000
    }
}
