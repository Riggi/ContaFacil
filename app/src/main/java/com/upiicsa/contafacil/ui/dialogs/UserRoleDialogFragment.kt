package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.upiicsa.contafacil.R
import com.upiicsa.contafacil.domain.UserRole

/**
 * Permite alternar entre el rol Contador (edición completa) y Revisor (solo lectura),
 * persistiendo la preferencia en DataStore para pruebas de roles de usuario.
 */
class UserRoleDialogFragment : DialogFragment() {

    private var selectedIndex = 0

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val roles = UserRole.entries
        val currentRole = UserRole.fromStored(arguments?.getString(ARG_CURRENT_ROLE))
        selectedIndex = savedInstanceState?.getInt(STATE_SELECTED_INDEX)
            ?: roles.indexOf(currentRole).coerceAtLeast(0)

        val labels = roles.map { it.displayName }.toTypedArray()

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Seleccionar rol de usuario")
            .setSingleChoiceItems(labels, selectedIndex) { _, which ->
                selectedIndex = which
            }
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Aplicar") { _, _ ->
                val chosen = roles.getOrElse(selectedIndex) { UserRole.CONTADOR }
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(RESULT_ROLE_NAME to chosen.name)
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
        const val TAG = "UserRoleDialogFragment"
        const val REQUEST_KEY = "request_user_role"
        const val RESULT_ROLE_NAME = "result_role_name"

        private const val ARG_CURRENT_ROLE = "arg_current_role"
        private const val STATE_SELECTED_INDEX = "state_selected_index"

        fun newInstance(currentRole: UserRole): UserRoleDialogFragment {
            return UserRoleDialogFragment().apply {
                arguments = bundleOf(ARG_CURRENT_ROLE to currentRole.name)
            }
        }
    }
}
