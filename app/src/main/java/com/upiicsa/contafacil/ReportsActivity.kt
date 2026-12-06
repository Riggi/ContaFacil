package com.upiicsa.contafacil

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.Snackbar
import com.upiicsa.contafacil.notifications.ReportNotificationHelper
import com.upiicsa.contafacil.ui.dialogs.CloudPdfsDialogFragment
import com.upiicsa.contafacil.ui.dialogs.ConfirmDeleteCloudPdfDialogFragment
import com.upiicsa.contafacil.ui.dialogs.PdfExportDestination
import com.upiicsa.contafacil.ui.dialogs.PdfExportDestinationDialogFragment
import com.upiicsa.contafacil.ui.dialogs.PdfViewerDialogFragment
import com.upiicsa.contafacil.ui.reports.ReportsUiEvent
import com.upiicsa.contafacil.ui.reports.ReportsUiState
import com.upiicsa.contafacil.ui.reports.ReportsViewModel
import com.upiicsa.contafacil.ui.reports.ReportsViewModelFactory
import kotlinx.coroutines.launch

class ReportsActivity : AppCompatActivity() {

    private val viewModel: ReportsViewModel by viewModels {
        ReportsViewModelFactory(
            (application as ContaFacilApplication).container.accountingRepository
        )
    }

    private lateinit var tvEmpresaReporte: TextView
    private lateinit var tvPeriodoReporte: TextView
    private lateinit var tvUbicacionReporte: TextView
    private lateinit var containerResultados: LinearLayout
    private lateinit var containerSituacion: LinearLayout
    private lateinit var tvAvisosResultados: TextView
    private lateinit var tvAvisosSituacion: TextView
    private lateinit var btnExportarPdf: MaterialButton
    private lateinit var btnPdfsNube: MaterialButton

    private var renderedReport: FinancialReport? = null

    private val createPdfLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) {
            viewModel.onPdfExportCancelled()
        } else {
            viewModel.exportPdf {
                contentResolver.openOutputStream(uri, "w")
            }
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onNotificationPermissionResult(isGranted)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_reports)
        configureSystemBars()

        tvEmpresaReporte = findViewById(R.id.tvEmpresaReporte)
        tvPeriodoReporte = findViewById(R.id.tvPeriodoReporte)
        tvUbicacionReporte = findViewById(R.id.tvUbicacionReporte)
        containerResultados = findViewById(R.id.containerResultados)
        containerSituacion = findViewById(R.id.containerSituacion)
        tvAvisosResultados = findViewById(R.id.tvAvisosResultados)
        tvAvisosSituacion = findViewById(R.id.tvAvisosSituacion)
        btnExportarPdf = findViewById(R.id.btnExportarPdf)
        btnPdfsNube = findViewById(R.id.btnPdfsNube)

        viewModel.initialize(
            extraCompany = intent.getStringExtra(EXTRA_COMPANY).orEmpty(),
            extraPeriod = intent.getStringExtra(EXTRA_PERIOD).orEmpty(),
            extraElaboratedBy = intent.getStringExtra(EXTRA_ELABORATED_BY).orEmpty(),
            extraAuthorizedBy = intent.getStringExtra(EXTRA_AUTHORIZED_BY).orEmpty(),
            extraLocation = intent.getStringExtra(EXTRA_LOCATION).orEmpty()
        )

        btnExportarPdf.setOnClickListener {
            viewModel.onExportPdfClicked()
        }

        btnPdfsNube.setOnClickListener {
            viewModel.onViewCloudPdfsClicked()
        }

        supportFragmentManager.setFragmentResultListener(
            PdfExportDestinationDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val destination = PdfExportDestination.fromStored(
                bundle.getString(PdfExportDestinationDialogFragment.RESULT_DESTINATION)
            )
            viewModel.onExportDestinationSelected(destination)
        }

        supportFragmentManager.setFragmentResultListener(
            CloudPdfsDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val action = bundle.getString(CloudPdfsDialogFragment.RESULT_ACTION)
            val pdfId = bundle.getString(CloudPdfsDialogFragment.RESULT_PDF_ID).orEmpty()
            val fileName = bundle.getString(CloudPdfsDialogFragment.RESULT_FILE_NAME).orEmpty()

            when (action) {
                CloudPdfsDialogFragment.ACTION_OPEN -> {
                    if (pdfId.isNotBlank()) viewModel.onCloudPdfSelected(pdfId, cacheDir)
                }

                CloudPdfsDialogFragment.ACTION_DELETE_ONE -> {
                    if (pdfId.isNotBlank()) viewModel.onDeleteCloudPdfRequested(pdfId, fileName)
                }

                CloudPdfsDialogFragment.ACTION_DELETE_ALL -> {
                    viewModel.onDeleteAllCloudPdfsRequested()
                }
            }
        }

        supportFragmentManager.setFragmentResultListener(
            ConfirmDeleteCloudPdfDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val deleteAll = bundle.getBoolean(ConfirmDeleteCloudPdfDialogFragment.RESULT_DELETE_ALL, false)
            val pdfId = bundle.getString(ConfirmDeleteCloudPdfDialogFragment.RESULT_PDF_ID).orEmpty()
            if (deleteAll) {
                viewModel.confirmDeleteAllCloudPdfs()
            } else if (pdfId.isNotBlank()) {
                viewModel.confirmDeleteCloudPdf(pdfId)
            }
        }

        findViewById<MaterialButton>(R.id.btnRegresar).setOnClickListener {
            finish()
        }

        observeViewModel()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        renderUiState(state)
                    }
                }

                launch {
                    viewModel.events.collect { event ->
                        handleUiEvent(event)
                    }
                }
            }
        }
    }

    private fun renderUiState(state: ReportsUiState) {
        if (!state.isLoaded) return

        tvEmpresaReporte.text = state.company
        tvPeriodoReporte.text = "Periodo: ${state.period}"
        if (state.locationLabel.isBlank()) {
            tvUbicacionReporte.visibility = View.GONE
        } else {
            tvUbicacionReporte.visibility = View.VISIBLE
            tvUbicacionReporte.text = "Sede GPS: ${state.locationLabel}"
        }
        btnExportarPdf.isEnabled = !state.isExporting
        btnPdfsNube.isEnabled = !state.isLoadingCloudPdfs
        btnPdfsNube.text = if (state.isLoadingCloudPdfs) {
            "Consultando PDFs en la nube..."
        } else {
            "Ver PDFs en la nube"
        }

        val report = state.report ?: return
        if (renderedReport != report) {
            renderedReport = report
            renderLines(containerResultados, report.income.lines)
            renderLines(containerSituacion, report.position.lines)
            showWarnings(tvAvisosResultados, report.income.warnings)
            showWarnings(tvAvisosSituacion, report.position.warnings)
        }
    }

    private fun handleUiEvent(event: ReportsUiEvent) {
        when (event) {
            ReportsUiEvent.ShowPdfExportDestinationDialog -> {
                if (supportFragmentManager.findFragmentByTag(PdfExportDestinationDialogFragment.TAG) == null) {
                    PdfExportDestinationDialogFragment.newInstance()
                        .show(supportFragmentManager, PdfExportDestinationDialogFragment.TAG)
                }
            }

            is ReportsUiEvent.LaunchCreatePdf -> {
                try {
                    createPdfLauncher.launch(event.suggestedFileName)
                } catch (_: Exception) {
                    viewModel.onPdfPickerUnavailable()
                }
            }

            is ReportsUiEvent.ShowSnackbar -> {
                val duration = if (event.isLong) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT
                Snackbar.make(
                    findViewById(android.R.id.content),
                    event.message,
                    duration
                ).show()
            }

            is ReportsUiEvent.ShowCloudPdfsDialog -> {
                if (supportFragmentManager.findFragmentByTag(CloudPdfsDialogFragment.TAG) == null) {
                    CloudPdfsDialogFragment.newInstance(event.items, event.canDelete)
                        .show(supportFragmentManager, CloudPdfsDialogFragment.TAG)
                }
            }

            is ReportsUiEvent.ShowConfirmDeleteCloudPdfDialog -> {
                if (supportFragmentManager.findFragmentByTag(ConfirmDeleteCloudPdfDialogFragment.TAG) == null) {
                    ConfirmDeleteCloudPdfDialogFragment.newInstance(event.pdfId, event.fileName)
                        .show(supportFragmentManager, ConfirmDeleteCloudPdfDialogFragment.TAG)
                }
            }

            is ReportsUiEvent.OpenCloudPdfViewer -> {
                if (supportFragmentManager.findFragmentByTag(PdfViewerDialogFragment.TAG) == null) {
                    PdfViewerDialogFragment.newInstance(event.filePath, event.fileName)
                        .show(supportFragmentManager, PdfViewerDialogFragment.TAG)
                }
            }

            is ReportsUiEvent.RequestPdfSavedNotification -> {
                showSavedNotification(
                    company = event.company,
                    period = event.period,
                    elaboratedBy = event.elaboratedBy,
                    authorizedBy = event.authorizedBy,
                    locationLabel = event.locationLabel
                )
            }
        }
    }

    // Solicitar permiso de notificaciones con ActivityResultContracts cuando sea necesario.
    private fun showSavedNotification(
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String,
        locationLabel: String
    ) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.markNotificationPending()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }

        ReportNotificationHelper.postSavedNotification(
            context = this,
            company = company,
            period = period,
            elaboratedBy = elaboratedBy,
            authorizedBy = authorizedBy,
            locationLabel = locationLabel
        )
    }

    // Dibujar las líneas del estado financiero en pantalla.
    private fun renderLines(
        container: LinearLayout,
        lines: List<StatementLine>
    ) {
        container.removeAllViews()

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        lines.forEach { line ->
            val isSection = line.style == LineStyle.SECTION
            val isTotal = line.style == LineStyle.TOTAL
            val isWarning = line.style == LineStyle.WARNING

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    dp(if (isSection) 8 else 5),
                    dp(if (isSection) 7 else 6),
                    dp(5),
                    dp(if (isSection) 7 else 6)
                )

                when {
                    isSection -> setBackgroundColor(Color.parseColor("#EAF1F7"))
                    isTotal -> setBackgroundColor(Color.parseColor("#F5F8FB"))
                    isWarning -> setBackgroundColor(Color.parseColor("#FDECEC"))
                }
            }

            val label = TextView(this).apply {
                text = line.label
                textSize = if (isSection) 11f else 12f
                setTextColor(
                    when {
                        isWarning -> Color.parseColor("#B42318")
                        isSection || isTotal -> Color.parseColor("#17324D")
                        else -> Color.parseColor("#41566B")
                    }
                )
                if (isSection || isTotal) {
                    setTypeface(typeface, Typeface.BOLD)
                }
                if (isSection) {
                    isAllCaps = true
                }
            }

            row.addView(
                label,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            if (line.amountCents != null) {
                val amount = TextView(this).apply {
                    text = Money.format(line.amountCents)
                    textSize = if (isTotal) 12f else 11.5f
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    setTextColor(
                        when {
                            isWarning -> Color.parseColor("#B42318")
                            isTotal -> Color.parseColor("#17324D")
                            else -> Color.parseColor("#41566B")
                        }
                    )
                    if (isTotal) {
                        setTypeface(typeface, Typeface.BOLD)
                    }
                }

                row.addView(
                    amount,
                    LinearLayout.LayoutParams(
                        dp(112),
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
            }

            container.addView(row)
        }
    }

    // Mostrar las advertencias del estado.
    private fun showWarnings(
        view: TextView,
        warnings: List<String>
    ) {
        if (warnings.isEmpty()) {
            view.visibility = View.GONE
        } else {
            view.visibility = View.VISIBLE
            view.text = warnings.joinToString(separator = "\n\n") { "• $it" }
        }
    }

    // Configurar las barras del sistema.
    @Suppress("DEPRECATION")
    private fun configureSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val content = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        WindowInsetsControllerCompat(window, content).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }

    companion object {
        const val EXTRA_COMPANY = "extra_company"
        const val EXTRA_PERIOD = "extra_period"
        const val EXTRA_ELABORATED_BY = "extra_elaborated_by"
        const val EXTRA_AUTHORIZED_BY = "extra_authorized_by"
        const val EXTRA_LOCATION = "extra_location"
    }
}
