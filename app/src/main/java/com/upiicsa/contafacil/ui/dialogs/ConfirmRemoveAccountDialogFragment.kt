package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.upiicsa.contafacil.AccountEntry
import com.upiicsa.contafacil.Money

class ConfirmRemoveAccountDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val entryId = requireArguments().getString(ARG_ENTRY_ID).orEmpty()
        val accountName = requireArguments().getString(ARG_ACCOUNT_NAME).orEmpty()
        val amountCents = requireArguments().getLong(ARG_AMOUNT_CENTS, 0L)

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("Quitar cuenta")
            .setMessage(
                "¿Deseas quitar $accountName (${Money.format(amountCents)}) del reporte?"
            )
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Quitar") { _, _ ->
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(RESULT_ENTRY_ID to entryId)
                )
            }
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog)
        }

        return dialog
    }

    companion object {
        const val TAG = "ConfirmRemoveAccountDialogFragment"
        const val REQUEST_KEY = "request_remove_account"
        const val RESULT_ENTRY_ID = "result_entry_id"

        private const val ARG_ENTRY_ID = "arg_entry_id"
        private const val ARG_ACCOUNT_NAME = "arg_account_name"
        private const val ARG_AMOUNT_CENTS = "arg_amount_cents"

        fun newInstance(entry: AccountEntry): ConfirmRemoveAccountDialogFragment {
            return ConfirmRemoveAccountDialogFragment().apply {
                arguments = bundleOf(
                    ARG_ENTRY_ID to entry.id,
                    ARG_ACCOUNT_NAME to entry.accountName,
                    ARG_AMOUNT_CENTS to entry.amountCents
                )
            }
        }
    }
}
