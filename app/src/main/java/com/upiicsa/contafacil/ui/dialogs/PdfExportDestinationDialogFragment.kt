package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.upiicsa.contafacil.R

enum class PdfExportDestination(val label: String) {
    LOCAL_AND_CLOUD("En este dispositivo y en la nube"),
    LOCAL_ONLY("Solo en este dispositivo (local)"),
    CLOUD_ONLY("Solo en la nube");

    companion object {
        fun fromStored(name: String?): PdfExportDestination =
            entries.firstOrNull { it.name == name } ?: LOCAL_AND_CLOUD
    }
}

class PdfExportDestinationDialogFragment : DialogFragment() {

    private var selectedIndex = 0

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val options = PdfExportDestination.entries
        selectedIndex = savedInstanceState?.getInt(STATE_SELECTED_INDEX) ?: 0

        val labels = options.map { it.label }.toTypedArray()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("¿Dónde deseas guardar el PDF?")
            .setSingleChoiceItems(labels, selectedIndex) { _, which ->
                selectedIndex = which
            }
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Continuar") { _, _ ->
                val chosen = options.getOrElse(selectedIndex) {
                    PdfExportDestination.LOCAL_AND_CLOUD
                }
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(RESULT_DESTINATION to chosen.name)
                )
            }
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog, R.color.teal)
        }

        return dialog
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SELECTED_INDEX, selectedIndex)
    }

    companion object {
        const val TAG = "PdfExportDestinationDialogFragment"
        const val REQUEST_KEY = "request_pdf_export_destination"
        const val RESULT_DESTINATION = "result_destination"

        private const val STATE_SELECTED_INDEX = "state_selected_index"

        fun newInstance(): PdfExportDestinationDialogFragment =
            PdfExportDestinationDialogFragment()
    }
}
