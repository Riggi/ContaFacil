package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class ConfirmClearReportDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Limpiar el reporte")
            .setMessage(
                "Se eliminarán todas las cuentas y los datos de empresa y periodo guardados en este dispositivo."
            )
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Eliminar todo") { _, _ ->
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(RESULT_CONFIRMED to true)
                )
            }
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog)
        }

        return dialog
    }

    companion object {
        const val TAG = "ConfirmClearReportDialogFragment"
        const val REQUEST_KEY = "request_clear_report"
        const val RESULT_CONFIRMED = "result_confirmed"

        fun newInstance(): ConfirmClearReportDialogFragment = ConfirmClearReportDialogFragment()
    }
}
