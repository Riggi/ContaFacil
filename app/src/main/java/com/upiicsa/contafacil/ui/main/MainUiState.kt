package com.upiicsa.contafacil.ui.main

import com.upiicsa.contafacil.AccountCatalog
import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.AccountTemplate
import com.upiicsa.contafacil.Money
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import com.upiicsa.contafacil.data.repository.SyncState
import com.upiicsa.contafacil.domain.UserRole

data class FinancialSummaryUi(
    val totalAssetsFormatted: String = Money.format(0L),
    val totalLiabilitiesFormatted: String = Money.format(0L),
    val netIncomeFormatted: String = Money.format(0L),
    val isNetIncomePositive: Boolean = true,
    val balanceNotice: String = "Agrega cuentas para ver el resumen."
)

data class MainUiState(
    val isLoaded: Boolean = false,
    val company: String = "",
    val period: String = "",
    val elaboratedBy: String = "",
    val authorizedBy: String = "",
    val locationLabel: String = "",
    val userRole: UserRole = UserRole.CONTADOR,
    val isCapturingLocation: Boolean = false,
    val isLoadingCloudPdfs: Boolean = false,
    val entries: List<AccountEntry> = emptyList(),
    val searchQuery: String = "",
    val filteredTemplates: List<AccountTemplate> = AccountCatalog.templates,
    val summary: FinancialSummaryUi = FinancialSummaryUi(),
    val syncState: SyncState = SyncState.IDLE
) {
    val canEdit: Boolean
        get() = userRole.canEdit
}

enum class FormField {
    COMPANY,
    PERIOD,
    ELABORATED_BY,
    AUTHORIZED_BY,
    AMOUNT
}

sealed interface MainUiEvent {
    data class ShowSnackbar(
        val message: String,
        val isLong: Boolean = false
    ) : MainUiEvent

    data class ShowFieldError(
        val field: FormField,
        val message: String
    ) : MainUiEvent

    data object ClearAmountInput : MainUiEvent

    data object ClearAllInputs : MainUiEvent

    data object ShowCustomAccountDialog : MainUiEvent

    data class ShowRemoveAccountDialog(
        val entry: AccountEntry
    ) : MainUiEvent

    data object ShowClearConfirmDialog : MainUiEvent

    data object RequestLocationPermission : MainUiEvent

    data object ShowLocationPermissionDeniedDialog : MainUiEvent

    data object OpenAppSettings : MainUiEvent

    data class ShowUserRoleDialog(
        val currentRole: UserRole
    ) : MainUiEvent

    data class ShowCloudPdfsDialog(
        val items: List<CloudPdfMediaPayload>,
        val canDelete: Boolean
    ) : MainUiEvent

    data class ShowConfirmDeleteCloudPdfDialog(
        val pdfId: String?,
        val fileName: String?
    ) : MainUiEvent

    data class OpenCloudPdfViewer(
        val filePath: String,
        val fileName: String
    ) : MainUiEvent

    data class NavigateToReports(
        val company: String,
        val period: String,
        val elaboratedBy: String,
        val authorizedBy: String,
        val locationLabel: String
    ) : MainUiEvent
}
