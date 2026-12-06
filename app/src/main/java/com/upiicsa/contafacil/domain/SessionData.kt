package com.upiicsa.contafacil.domain

import com.upiicsa.contafacil.AccountEntry

enum class UserRole(
    val displayName: String,
    val badgeText: String,
    val canEdit: Boolean
) {
    CONTADOR(
        displayName = "Contador (Edición completa)",
        badgeText = "CONTADOR ▾",
        canEdit = true
    ),
    REVISOR(
        displayName = "Revisor (Solo lectura)",
        badgeText = "REVISOR ▾",
        canEdit = false
    );

    companion object {
        fun fromStored(value: String?): UserRole =
            entries.firstOrNull { it.name == value } ?: CONTADOR
    }
}

data class SessionMetadata(
    val company: String = "",
    val period: String = "",
    val elaboratedBy: String = "",
    val authorizedBy: String = "",
    val locationLabel: String = "",
    val userRole: UserRole = UserRole.CONTADOR,
    val updatedAtMillis: Long = 0L,
    val lastSyncedAtMillis: Long = 0L,
    val lastRemotePullAtMillis: Long = 0L,
    val workspaceId: String = ""
)

data class SessionData(
    val company: String = "",
    val period: String = "",
    val elaboratedBy: String = "",
    val authorizedBy: String = "",
    val locationLabel: String = "",
    val userRole: UserRole = UserRole.CONTADOR,
    val entries: List<AccountEntry> = emptyList(),
    val updatedAtMillis: Long = 0L,
    val lastSyncedAtMillis: Long = 0L,
    val lastRemotePullAtMillis: Long = 0L,
    val workspaceId: String = ""
) {
    val isBlank: Boolean
        get() = entries.isEmpty() &&
            company.isBlank() &&
            period.isBlank() &&
            elaboratedBy.isBlank() &&
            authorizedBy.isBlank() &&
            locationLabel.isBlank()
}
