package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.upiicsa.contafacil.R

/**
 * Diálogo amigable mostrado cuando el usuario deniega el permiso de ubicación (GPS).
 * Evita cualquier cierre inesperado y ofrece acceso directo a los ajustes de la app.
 */
class LocationPermissionDeniedDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Permiso de ubicación denegado")
            .setMessage(
                "El permiso de GPS es opcional y se utiliza para registrar la sede en los " +
                    "estados financieros. Puedes continuar sin ubicación o habilitar el permiso en Ajustes."
            )
            .setNegativeButton("Continuar sin GPS", null)
            .setPositiveButton("Abrir Ajustes") { _, _ ->
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(RESULT_OPEN_SETTINGS to true)
                )
            }
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog, R.color.teal)
        }

        return dialog
    }

    companion object {
        const val TAG = "LocationPermissionDeniedDialogFragment"
        const val REQUEST_KEY = "request_location_permission_denied"
        const val RESULT_OPEN_SETTINGS = "result_open_settings"

        fun newInstance(): LocationPermissionDeniedDialogFragment =
            LocationPermissionDeniedDialogFragment()
    }
}
