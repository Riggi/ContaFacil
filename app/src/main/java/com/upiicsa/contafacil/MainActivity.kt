package com.upiicsa.contafacil

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.Spinner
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
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.upiicsa.contafacil.data.repository.SyncState
import com.upiicsa.contafacil.domain.UserRole
import com.upiicsa.contafacil.ui.dialogs.CloudPdfsDialogFragment
import com.upiicsa.contafacil.ui.dialogs.ConfirmClearReportDialogFragment
import com.upiicsa.contafacil.ui.dialogs.ConfirmDeleteCloudPdfDialogFragment
import com.upiicsa.contafacil.ui.dialogs.ConfirmRemoveAccountDialogFragment
import com.upiicsa.contafacil.ui.dialogs.CustomAccountDialogFragment
import com.upiicsa.contafacil.ui.dialogs.LocationPermissionDeniedDialogFragment
import com.upiicsa.contafacil.ui.dialogs.PdfViewerDialogFragment
import com.upiicsa.contafacil.ui.dialogs.UserRoleDialogFragment
import com.upiicsa.contafacil.ui.main.FormField
import com.upiicsa.contafacil.ui.main.MainUiEvent
import com.upiicsa.contafacil.ui.main.MainUiState
import com.upiicsa.contafacil.ui.main.MainViewModel
import com.upiicsa.contafacil.ui.main.MainViewModelFactory
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels {
        val container = (application as ContaFacilApplication).container
        MainViewModelFactory(
            repository = container.accountingRepository,
            locationProvider = container.locationProvider
        )
    }

    private lateinit var etEmpresa: TextInputEditText
    private lateinit var etPeriodo: TextInputEditText
    private lateinit var etImporte: TextInputEditText
    private lateinit var etBuscarCuenta: TextInputEditText
    private lateinit var etElaboro: TextInputEditText
    private lateinit var etAutorizo: TextInputEditText

    private lateinit var btnRolUsuario: TextView
    private lateinit var btnUbicacionGps: MaterialButton
    private lateinit var btnAgregar: MaterialButton
    private lateinit var btnCuentaPersonalizada: MaterialButton
    private lateinit var btnLimpiar: TextView
    private lateinit var btnPdfsNube: MaterialButton
    private lateinit var tvUbicacionGps: TextView
    private lateinit var tvEstadoSincronizacion: TextView

    private lateinit var mainScrollView: ScrollView

    private lateinit var spCuenta: Spinner
    private lateinit var cuentaAdapter: ArrayAdapter<String>

    private lateinit var containerCuentas: LinearLayout
    private lateinit var tvListaVacia: TextView
    private lateinit var tvContador: TextView
    private lateinit var tvResumenActivos: TextView
    private lateinit var tvResumenPasivos: TextView
    private lateinit var tvResumenResultado: TextView
    private lateinit var tvAvisoBalance: TextView

    private var isApplyingUiState = false
    private var renderedTemplates: List<AccountTemplate>? = null
    private var renderedEntries: List<AccountEntry>? = null
    private var renderedCanEdit: Boolean? = null
    private var pendingRestoredSpinnerPosition: Int? = null
    private var currentBottomInset = 0

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.onLocationPermissionGranted()
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        pendingRestoredSpinnerPosition = savedInstanceState
            ?.getInt(STATE_SPINNER_POSITION, -1)
            ?.takeIf { it >= 0 }

        setContentView(R.layout.activity_main)

        mainScrollView = findViewById(R.id.mainScrollView)
        configureSystemBars()

        // Vincular los campos de texto.
        etEmpresa = findViewById(R.id.etEmpresa)
        etPeriodo = findViewById(R.id.etPeriodo)
        etImporte = findViewById(R.id.etImporte)
        etBuscarCuenta = findViewById(R.id.etBuscarCuenta)
        etElaboro = findViewById(R.id.etElaboro)
        etAutorizo = findViewById(R.id.etAutorizo)

        btnRolUsuario = findViewById(R.id.btnRolUsuario)
        btnUbicacionGps = findViewById(R.id.btnUbicacionGps)
        btnAgregar = findViewById(R.id.btnAgregar)
        btnCuentaPersonalizada = findViewById(R.id.btnCuentaPersonalizada)
        btnLimpiar = findViewById(R.id.btnLimpiar)
        btnPdfsNube = findViewById(R.id.btnPdfsNube)
        tvUbicacionGps = findViewById(R.id.tvUbicacionGps)
        tvEstadoSincronizacion = findViewById(R.id.tvEstadoSincronizacion)

        // Aplicar colores legibles a todos los campos.
        applyInputColors(
            etEmpresa,
            etPeriodo,
            etImporte,
            etBuscarCuenta,
            etElaboro,
            etAutorizo
        )

        // Vincular el selector de cuentas.
        spCuenta = findViewById(R.id.spCuenta)

        // Vincular la lista y los componentes del resumen.
        containerCuentas = findViewById(R.id.containerCuentas)
        tvListaVacia = findViewById(R.id.tvListaVacia)
        tvContador = findViewById(R.id.tvContadorCuentas)
        tvResumenActivos = findViewById(R.id.tvResumenActivos)
        tvResumenPasivos = findViewById(R.id.tvResumenPasivos)
        tvResumenResultado = findViewById(R.id.tvResumenResultado)
        tvAvisoBalance = findViewById(R.id.tvAvisoBalance)

        // Mantener visible el campo activo cuando aparece el teclado.
        listOf(
            etEmpresa,
            etPeriodo,
            etImporte,
            etBuscarCuenta,
            etElaboro,
            etAutorizo
        ).forEach { field ->
            keepFieldVisibleWhenFocused(field)
        }

        setupAccountSpinner()
        setupInputListeners()
        setupButtonListeners()
        setupDialogResultListeners()
        observeViewModel()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::spCuenta.isInitialized) {
            outState.putInt(STATE_SPINNER_POSITION, spCuenta.selectedItemPosition)
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.syncOnForeground()
    }

    override fun onPause() {
        viewModel.persistCurrentMetadata()
        super.onPause()
    }

    private fun setupAccountSpinner() {
        cuentaAdapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            mutableListOf()
        ) {
            override fun getView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View {
                return super.getView(position, convertView, parent).apply {
                    (this as? TextView)?.apply {
                        setTextColor(
                            ContextCompat.getColor(
                                this@MainActivity,
                                R.color.input_text
                            )
                        )
                        textSize = 14f
                    }
                }
            }

            override fun getDropDownView(
                position: Int,
                convertView: View?,
                parent: ViewGroup
            ): View {
                return super.getDropDownView(position, convertView, parent).apply {
                    (this as? TextView)?.apply {
                        setTextColor(
                            ContextCompat.getColor(
                                this@MainActivity,
                                R.color.input_text
                            )
                        )
                        setBackgroundColor(
                            ContextCompat.getColor(
                                this@MainActivity,
                                R.color.surface
                            )
                        )
                        setPadding(dp(14), dp(12), dp(14), dp(12))
                        textSize = 14f
                    }
                }
            }
        }

        cuentaAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spCuenta.adapter = cuentaAdapter
    }

    private fun setupInputListeners() {
        etBuscarCuenta.addTextChangedListener(
            simpleTextWatcher { query ->
                if (!isApplyingUiState) {
                    viewModel.onSearchQueryChanged(query)
                }
            }
        )

        etEmpresa.addTextChangedListener(
            simpleTextWatcher { value ->
                if (!isApplyingUiState) {
                    viewModel.onCompanyChanged(value)
                }
            }
        )

        etPeriodo.addTextChangedListener(
            simpleTextWatcher { value ->
                if (!isApplyingUiState) {
                    viewModel.onPeriodChanged(value)
                }
            }
        )

        etElaboro.addTextChangedListener(
            simpleTextWatcher { value ->
                if (!isApplyingUiState) {
                    viewModel.onElaboratedByChanged(value)
                }
            }
        )

        etAutorizo.addTextChangedListener(
            simpleTextWatcher { value ->
                if (!isApplyingUiState) {
                    viewModel.onAuthorizedByChanged(value)
                }
            }
        )
    }

    private fun setupButtonListeners() {
        btnRolUsuario.setOnClickListener {
            viewModel.onUserRoleClicked()
        }

        btnUbicacionGps.setOnClickListener {
            viewModel.onCaptureLocationClicked()
        }

        btnAgregar.setOnClickListener {
            viewModel.addCatalogAccount(
                selectedPosition = spCuenta.selectedItemPosition,
                rawAmount = etImporte.text?.toString().orEmpty()
            )
        }

        btnCuentaPersonalizada.setOnClickListener {
            viewModel.onCustomAccountClicked()
        }

        findViewById<MaterialButton>(R.id.btnGenerar).setOnClickListener {
            viewModel.onGenerateReportsClicked()
        }

        btnPdfsNube.setOnClickListener {
            viewModel.onViewCloudPdfsClicked()
        }

        btnLimpiar.setOnClickListener {
            viewModel.onClearAllClicked()
        }

        tvEstadoSincronizacion.setOnClickListener {
            viewModel.syncNow()
        }
    }

    private fun setupDialogResultListeners() {
        supportFragmentManager.setFragmentResultListener(
            CustomAccountDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val name = bundle.getString(CustomAccountDialogFragment.RESULT_NAME).orEmpty()
            val amountCents = bundle.getLong(CustomAccountDialogFragment.RESULT_AMOUNT_CENTS, 0L)
            val roleName = bundle.getString(CustomAccountDialogFragment.RESULT_ROLE_NAME).orEmpty()
            val role = runCatching { AccountRole.valueOf(roleName) }.getOrNull() ?: return@setFragmentResultListener

            viewModel.addCustomAccount(
                name = name,
                amountCents = amountCents,
                classification = role
            )
        }

        supportFragmentManager.setFragmentResultListener(
            ConfirmRemoveAccountDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val entryId = bundle.getString(ConfirmRemoveAccountDialogFragment.RESULT_ENTRY_ID)
                .orEmpty()
            if (entryId.isNotBlank()) {
                viewModel.confirmRemoveAccount(entryId)
            }
        }

        supportFragmentManager.setFragmentResultListener(
            ConfirmClearReportDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            if (bundle.getBoolean(ConfirmClearReportDialogFragment.RESULT_CONFIRMED, false)) {
                viewModel.confirmClearAll()
            }
        }

        supportFragmentManager.setFragmentResultListener(
            LocationPermissionDeniedDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            if (bundle.getBoolean(LocationPermissionDeniedDialogFragment.RESULT_OPEN_SETTINGS, false)) {
                viewModel.onOpenLocationSettingsConfirmed()
            }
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

        supportFragmentManager.setFragmentResultListener(
            UserRoleDialogFragment.REQUEST_KEY,
            this
        ) { _, bundle ->
            val role = UserRole.fromStored(bundle.getString(UserRoleDialogFragment.RESULT_ROLE_NAME))
            viewModel.onUserRoleSelected(role)
        }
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

    private fun renderUiState(state: MainUiState) {
        if (state.isLoaded) {
            isApplyingUiState = true
            try {
                setTextIfDifferent(etEmpresa, state.company)
                setTextIfDifferent(etPeriodo, state.period)
                setTextIfDifferent(etElaboro, state.elaboratedBy)
                setTextIfDifferent(etAutorizo, state.authorizedBy)
            } finally {
                isApplyingUiState = false
            }
        }

        renderRoleState(state.userRole)
        renderLocationState(state.locationLabel, state.isCapturingLocation, state.canEdit)
        renderSyncStatus(state.syncState)
        btnPdfsNube.isEnabled = !state.isLoadingCloudPdfs
        btnPdfsNube.text = if (state.isLoadingCloudPdfs) {
            "Consultando PDFs en la nube..."
        } else {
            "Ver PDFs en la nube"
        }

        if (renderedTemplates != state.filteredTemplates) {
            renderedTemplates = state.filteredTemplates
            renderAccountSpinner(state.filteredTemplates)
        }

        if (renderedEntries != state.entries || renderedCanEdit != state.canEdit) {
            renderedEntries = state.entries
            renderedCanEdit = state.canEdit
            renderEntries(state.entries, state.canEdit)
        }

        val summary = state.summary
        tvResumenActivos.text = summary.totalAssetsFormatted
        tvResumenPasivos.text = summary.totalLiabilitiesFormatted
        tvResumenResultado.text = summary.netIncomeFormatted
        tvResumenResultado.setTextColor(
            if (summary.isNetIncomePositive) {
                Color.parseColor("#16794B")
            } else {
                Color.parseColor("#B42318")
            }
        )
        tvAvisoBalance.text = summary.balanceNotice
    }

    private fun renderRoleState(role: UserRole) {
        val canEdit = role.canEdit
        btnRolUsuario.text = role.badgeText
        btnRolUsuario.setTextColor(
            ContextCompat.getColor(
                this,
                if (canEdit) R.color.navy else R.color.amber
            )
        )

        etEmpresa.isEnabled = canEdit
        etPeriodo.isEnabled = canEdit
        etElaboro.isEnabled = canEdit
        etAutorizo.isEnabled = canEdit
        etImporte.isEnabled = canEdit

        btnAgregar.isEnabled = canEdit
        btnAgregar.alpha = if (canEdit) 1f else 0.5f

        btnCuentaPersonalizada.isEnabled = canEdit
        btnCuentaPersonalizada.alpha = if (canEdit) 1f else 0.5f

        btnLimpiar.isEnabled = canEdit
        btnLimpiar.alpha = if (canEdit) 1f else 0.45f
    }

    private fun renderLocationState(
        locationLabel: String,
        isCapturing: Boolean,
        canEdit: Boolean
    ) {
        btnUbicacionGps.isEnabled = canEdit && !isCapturing
        btnUbicacionGps.alpha = if (canEdit) 1f else 0.5f
        btnUbicacionGps.text = when {
            isCapturing -> "Obteniendo ubicación GPS..."
            locationLabel.isNotBlank() -> "Actualizar ubicación GPS"
            else -> "Registrar ubicación GPS (opcional)"
        }

        if (locationLabel.isBlank()) {
            tvUbicacionGps.visibility = View.GONE
        } else {
            tvUbicacionGps.visibility = View.VISIBLE
            tvUbicacionGps.text = "Sede GPS: $locationLabel"
        }
    }

    private fun renderSyncStatus(syncState: SyncState) {
        when (syncState) {
            SyncState.PENDING_SYNC -> {
                tvEstadoSincronizacion.text = "Guardado localmente · Pendiente de sincronizar"
                tvEstadoSincronizacion.setTextColor(ContextCompat.getColor(this, R.color.amber))
            }

            SyncState.SYNCING -> {
                tvEstadoSincronizacion.text = "Sincronizando datos con la nube..."
                tvEstadoSincronizacion.setTextColor(ContextCompat.getColor(this, R.color.teal))
            }

            SyncState.SYNCED -> {
                tvEstadoSincronizacion.text = "Sincronizado en la nube · Respaldo actualizado"
                tvEstadoSincronizacion.setTextColor(ContextCompat.getColor(this, R.color.green))
            }

            SyncState.ERROR -> {
                tvEstadoSincronizacion.text = "Guardado localmente · Reintento de nube pendiente"
                tvEstadoSincronizacion.setTextColor(ContextCompat.getColor(this, R.color.amber))
            }

            SyncState.LOCAL_ONLY,
            SyncState.IDLE -> {
                tvEstadoSincronizacion.text = "Los datos se guardan automáticamente en este dispositivo."
                tvEstadoSincronizacion.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            }
        }
    }

    private fun handleUiEvent(event: MainUiEvent) {
        when (event) {
            is MainUiEvent.ShowSnackbar -> {
                showSnackbar(event.message, event.isLong)
            }

            is MainUiEvent.ShowFieldError -> {
                val target = when (event.field) {
                    FormField.COMPANY -> etEmpresa
                    FormField.PERIOD -> etPeriodo
                    FormField.ELABORATED_BY -> etElaboro
                    FormField.AUTHORIZED_BY -> etAutorizo
                    FormField.AMOUNT -> etImporte
                }
                target.error = event.message
                target.requestFocus()
            }

            MainUiEvent.ClearAmountInput -> {
                etImporte.text?.clear()
                etImporte.error = null
            }

            MainUiEvent.ClearAllInputs -> {
                isApplyingUiState = true
                try {
                    etEmpresa.setText("")
                    etPeriodo.setText("")
                    etElaboro.setText("")
                    etAutorizo.setText("")
                    etImporte.setText("")
                    etEmpresa.error = null
                    etPeriodo.error = null
                    etElaboro.error = null
                    etAutorizo.error = null
                    etImporte.error = null
                } finally {
                    isApplyingUiState = false
                }
            }

            MainUiEvent.ShowCustomAccountDialog -> {
                if (supportFragmentManager.findFragmentByTag(CustomAccountDialogFragment.TAG) == null) {
                    CustomAccountDialogFragment.newInstance()
                        .show(supportFragmentManager, CustomAccountDialogFragment.TAG)
                }
            }

            is MainUiEvent.ShowRemoveAccountDialog -> {
                if (supportFragmentManager.findFragmentByTag(ConfirmRemoveAccountDialogFragment.TAG) == null) {
                    ConfirmRemoveAccountDialogFragment.newInstance(event.entry)
                        .show(supportFragmentManager, ConfirmRemoveAccountDialogFragment.TAG)
                }
            }

            MainUiEvent.ShowClearConfirmDialog -> {
                if (supportFragmentManager.findFragmentByTag(ConfirmClearReportDialogFragment.TAG) == null) {
                    ConfirmClearReportDialogFragment.newInstance()
                        .show(supportFragmentManager, ConfirmClearReportDialogFragment.TAG)
                }
            }

            MainUiEvent.RequestLocationPermission -> {
                requestLocationOrCapture()
            }

            MainUiEvent.ShowLocationPermissionDeniedDialog -> {
                if (supportFragmentManager.findFragmentByTag(LocationPermissionDeniedDialogFragment.TAG) == null) {
                    LocationPermissionDeniedDialogFragment.newInstance()
                        .show(supportFragmentManager, LocationPermissionDeniedDialogFragment.TAG)
                }
            }

            MainUiEvent.OpenAppSettings -> {
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", packageName, null)
                        }
                    )
                }.onFailure {
                    showSnackbar("Abre Ajustes > Aplicaciones > ContaFacil para activar la ubicación.", true)
                }
            }

            is MainUiEvent.ShowUserRoleDialog -> {
                if (supportFragmentManager.findFragmentByTag(UserRoleDialogFragment.TAG) == null) {
                    UserRoleDialogFragment.newInstance(event.currentRole)
                        .show(supportFragmentManager, UserRoleDialogFragment.TAG)
                }
            }

            is MainUiEvent.ShowCloudPdfsDialog -> {
                if (supportFragmentManager.findFragmentByTag(CloudPdfsDialogFragment.TAG) == null) {
                    CloudPdfsDialogFragment.newInstance(event.items, event.canDelete)
                        .show(supportFragmentManager, CloudPdfsDialogFragment.TAG)
                }
            }

            is MainUiEvent.ShowConfirmDeleteCloudPdfDialog -> {
                if (supportFragmentManager.findFragmentByTag(ConfirmDeleteCloudPdfDialogFragment.TAG) == null) {
                    ConfirmDeleteCloudPdfDialogFragment.newInstance(event.pdfId, event.fileName)
                        .show(supportFragmentManager, ConfirmDeleteCloudPdfDialogFragment.TAG)
                }
            }

            is MainUiEvent.OpenCloudPdfViewer -> {
                if (supportFragmentManager.findFragmentByTag(PdfViewerDialogFragment.TAG) == null) {
                    PdfViewerDialogFragment.newInstance(event.filePath, event.fileName)
                        .show(supportFragmentManager, PdfViewerDialogFragment.TAG)
                }
            }

            is MainUiEvent.NavigateToReports -> {
                startActivity(
                    Intent(this, ReportsActivity::class.java).apply {
                        putExtra(ReportsActivity.EXTRA_COMPANY, event.company)
                        putExtra(ReportsActivity.EXTRA_PERIOD, event.period)
                        putExtra(ReportsActivity.EXTRA_ELABORATED_BY, event.elaboratedBy)
                        putExtra(ReportsActivity.EXTRA_AUTHORIZED_BY, event.authorizedBy)
                        putExtra(ReportsActivity.EXTRA_LOCATION, event.locationLabel)
                    }
                )
            }
        }
    }

    private fun requestLocationOrCapture() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            viewModel.onLocationPermissionGranted()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun renderAccountSpinner(templates: List<AccountTemplate>) {
        cuentaAdapter.clear()

        if (templates.isEmpty()) {
            cuentaAdapter.add("Sin coincidencias")
        } else {
            cuentaAdapter.addAll(templates.map { it.displayName })
        }

        cuentaAdapter.notifyDataSetChanged()

        if (templates.isNotEmpty()) {
            val restored = pendingRestoredSpinnerPosition
            val targetPos = if (restored != null && restored in templates.indices) restored else 0
            pendingRestoredSpinnerPosition = null
            spCuenta.setSelection(targetPos)
        }
    }

    private fun renderEntries(entries: List<AccountEntry>, canEdit: Boolean) {
        containerCuentas.removeAllViews()

        tvListaVacia.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        tvContador.text = "Cuentas registradas (${entries.size})"

        entries.forEach { entry ->
            val card = MaterialCardView(this).apply {
                radius = dp(13).toFloat()
                cardElevation = 0f
                strokeWidth = dp(1)
                strokeColor = Color.parseColor("#DCE5ED")
                setCardBackgroundColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(8)
                }
            }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(8), dp(10))
            }

            val detail = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }

            val name = TextView(this).apply {
                text = entry.accountName
                textSize = 14f
                setTextColor(Color.parseColor("#17324D"))
                setTypeface(typeface, Typeface.BOLD)
            }

            val group = TextView(this).apply {
                text = entry.role.groupName
                textSize = 11f
                setTextColor(Color.parseColor("#66788A"))
                setPadding(0, dp(3), 0, 0)
            }

            detail.addView(name)
            detail.addView(group)

            row.addView(
                detail,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            )

            val amount = TextView(this).apply {
                text = Money.format(entry.amountCents)
                textSize = 13f
                setTextColor(Color.parseColor("#17324D"))
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
            }

            row.addView(
                amount,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = dp(8)
                }
            )

            row.addView(Space(this), LinearLayout.LayoutParams(dp(6), 1))

            val remove = MaterialButton(this).apply {
                text = "Quitar"
                isAllCaps = false
                textSize = 11f
                minWidth = 0
                minimumWidth = 0
                insetTop = 0
                insetBottom = 0
                setPadding(dp(7), 0, dp(7), 0)
                backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FDECEC"))
                setTextColor(Color.parseColor("#B42318"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(36)
                )
                isEnabled = canEdit
                alpha = if (canEdit) 1f else 0.45f
                setOnClickListener {
                    viewModel.onRemoveAccountClicked(entry)
                }
            }

            row.addView(remove)
            card.addView(row)
            containerCuentas.addView(card)
        }
    }

    private fun showSnackbar(message: String, isLong: Boolean) {
        val rootView = findViewById<View>(android.R.id.content)
        val duration = if (isLong) Snackbar.LENGTH_LONG else Snackbar.LENGTH_SHORT
        Snackbar.make(rootView, message, duration).apply {
            if (currentBottomInset > 0) {
                (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
                    params.bottomMargin = currentBottomInset + dp(8)
                    view.layoutParams = params
                }
            }
        }.show()
    }

    private fun setTextIfDifferent(field: TextInputEditText, value: String) {
        if (field.text?.toString() != value) {
            field.setText(value)
        }
    }

    private fun simpleTextWatcher(onChanged: (String) -> Unit): TextWatcher {
        return object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                onChanged(s?.toString().orEmpty())
            }

            override fun afterTextChanged(s: Editable?) = Unit
        }
    }

    // Aplicar colores legibles a los campos de texto.
    private fun applyInputColors(vararg fields: TextInputEditText) {
        val textColor = ContextCompat.getColor(this, R.color.input_text)
        val hintColor = ContextCompat.getColor(this, R.color.input_hint)
        val highlight = ContextCompat.getColor(this, R.color.input_stroke_focused)

        fields.forEach { field ->
            field.setTextColor(textColor)
            field.setHintTextColor(hintColor)
            field.highlightColor = highlight
        }
    }

    // Ajustar la pantalla cuando aparece el teclado.
    @Suppress("DEPRECATION")
    private fun configureSystemBars() {
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        ViewCompat.setOnApplyWindowInsetsListener(mainScrollView) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(bars.bottom, ime.bottom)
            currentBottomInset = bottomInset

            view.setPadding(bars.left, bars.top, bars.right, bottomInset)

            if (ime.bottom > 0) {
                view.post {
                    currentFocus?.let { focusedView ->
                        val visibleRect = Rect()
                        focusedView.getDrawingRect(visibleRect)
                        focusedView.requestRectangleOnScreen(visibleRect, true)
                    }
                }
            }

            insets
        }

        ViewCompat.requestApplyInsets(mainScrollView)

        WindowInsetsControllerCompat(window, mainScrollView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }

    // Desplazar automáticamente la pantalla hasta el campo seleccionado.
    private fun keepFieldVisibleWhenFocused(field: View) {
        field.setOnFocusChangeListener { focusedView, hasFocus ->
            if (hasFocus) {
                focusedView.postDelayed({
                    val visibleRect = Rect()
                    focusedView.getDrawingRect(visibleRect)
                    focusedView.requestRectangleOnScreen(visibleRect, true)
                }, 300L)
            }
        }
    }

    // Convertir unidades de densidad.
    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val STATE_SPINNER_POSITION = "state_spinner_position"
    }
}
