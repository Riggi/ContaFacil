package com.upiicsa.contafacil.ui.reports

import com.upiicsa.contafacil.FinancialReport
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload

data class ReportsUiState(
    val isLoaded: Boolean = false,
    val company: String = "",
    val period: String = "",
    val elaboratedBy: String = "",
    val authorizedBy: String = "",
    val locationLabel: String = "",
    val canEdit: Boolean = true,
    val report: FinancialReport? = null,
    val isExporting: Boolean = false,
    val isLoadingCloudPdfs: Boolean = false
)

sealed interface ReportsUiEvent {
    data object ShowPdfExportDestinationDialog : ReportsUiEvent

    data class LaunchCreatePdf(
        val suggestedFileName: String
    ) : ReportsUiEvent

    data class ShowSnackbar(
        val message: String,
        val isLong: Boolean = false
    ) : ReportsUiEvent

    data class ShowCloudPdfsDialog(
        val items: List<CloudPdfMediaPayload>,
        val canDelete: Boolean
    ) : ReportsUiEvent

    data class ShowConfirmDeleteCloudPdfDialog(
        val pdfId: String?,
        val fileName: String?
    ) : ReportsUiEvent

    data class OpenCloudPdfViewer(
        val filePath: String,
        val fileName: String
    ) : ReportsUiEvent

    data class RequestPdfSavedNotification(
        val company: String,
        val period: String,
        val elaboratedBy: String,
        val authorizedBy: String,
        val locationLabel: String
    ) : ReportsUiEvent
}
