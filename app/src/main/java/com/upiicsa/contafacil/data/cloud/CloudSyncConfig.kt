package com.upiicsa.contafacil.data.cloud

import com.upiicsa.contafacil.BuildConfig

data class CloudSyncConfig(
    val baseUrl: String,
    val apiKey: String = "",
    val workspaceId: String = ""
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank()

    companion object {
        fun fromBuildConfig(): CloudSyncConfig = CloudSyncConfig(
            baseUrl = BuildConfig.CLOUD_SYNC_BASE_URL.trim(),
            apiKey = BuildConfig.CLOUD_SYNC_API_KEY.trim(),
            workspaceId = BuildConfig.CLOUD_SYNC_WORKSPACE_ID.trim()
        )
    }
}
