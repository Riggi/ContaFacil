package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class ConfirmDeleteCloudPdfDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val pdfId = arguments?.getString(ARG_PDF_ID).orEmpty()
        val fileName = arguments?.getString(ARG_FILE_NAME).orEmpty()
        val deleteAll = pdfId.isBlank()

        val title = if (deleteAll) {
            "Borrar todos los PDFs"
        } else {
            "Eliminar PDF de la nube"
        }

        val message = if (deleteAll) {
            "Se eliminarán todos los archivos PDF respaldados en la nube. Esta acción no se puede deshacer."
        } else {
            "¿Deseas eliminar \"$fileName\" de la nube? Esta acción no se puede deshacer."
        }

        val positiveLabel = if (deleteAll) "Borrar todos" else "Eliminar"

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton(positiveLabel) { _, _ ->
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(
                        RESULT_DELETE_ALL to deleteAll,
                        RESULT_PDF_ID to pdfId
                    )
                )
            }
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog)
        }

        return dialog
    }

    companion object {
        const val TAG = "ConfirmDeleteCloudPdfDialogFragment"
        const val REQUEST_KEY = "request_confirm_delete_cloud_pdf"
        const val RESULT_DELETE_ALL = "result_delete_all"
        const val RESULT_PDF_ID = "result_pdf_id"

        private const val ARG_PDF_ID = "arg_pdf_id"
        private const val ARG_FILE_NAME = "arg_file_name"

        fun newInstance(
            pdfId: String?,
            fileName: String?
        ): ConfirmDeleteCloudPdfDialogFragment {
            return ConfirmDeleteCloudPdfDialogFragment().apply {
                arguments = bundleOf(
                    ARG_PDF_ID to pdfId.orEmpty(),
                    ARG_FILE_NAME to fileName.orEmpty()
                )
            }
        }
    }
}
