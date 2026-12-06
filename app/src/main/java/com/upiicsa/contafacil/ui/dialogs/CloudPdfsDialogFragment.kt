package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.upiicsa.contafacil.R
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Muestra el historial de documentos PDF respaldados en Firebase Realtime Database,
 * permitiendo abrirlos dentro de la app o eliminarlos (individualmente o todos).
 */
class CloudPdfsDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val ids = requireArguments().getStringArrayList(ARG_IDS).orEmpty()
        val titles = requireArguments().getStringArrayList(ARG_TITLES).orEmpty()
        val subtitles = requireArguments().getStringArrayList(ARG_SUBTITLES).orEmpty()
        val canDelete = requireArguments().getBoolean(ARG_CAN_DELETE, true)

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }

        if (ids.isEmpty()) {
            val emptyView = TextView(context).apply {
                text = "Aún no hay PDFs respaldados en la nube.\nExporta un reporte a la nube para verlo aquí."
                textSize = 13f
                setTextColor(Color.parseColor("#66788A"))
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(16), dp(8), dp(16))
            }
            listContainer.addView(emptyView)
        } else {
            ids.forEachIndexed { index, pdfId ->
                val title = titles.getOrNull(index).orEmpty()
                val subtitle = subtitles.getOrNull(index).orEmpty()

                val card = MaterialCardView(context).apply {
                    radius = dp(12).toFloat()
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

                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(10), dp(8), dp(10))
                }

                val detail = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        setFragmentResult(
                            REQUEST_KEY,
                            bundleOf(
                                RESULT_ACTION to ACTION_OPEN,
                                RESULT_PDF_ID to pdfId,
                                RESULT_FILE_NAME to title
                            )
                        )
                        dismiss()
                    }
                }

                val tvTitle = TextView(context).apply {
                    text = title
                    textSize = 13.5f
                    setTextColor(Color.parseColor("#17324D"))
                    setTypeface(typeface, Typeface.BOLD)
                }

                val tvSub = TextView(context).apply {
                    text = subtitle
                    textSize = 11.5f
                    setTextColor(Color.parseColor("#66788A"))
                    setPadding(0, dp(3), 0, 0)
                }

                val tvAction = TextView(context).apply {
                    text = "Tocar para abrir PDF"
                    textSize = 11f
                    setTextColor(Color.parseColor("#12AFA0"))
                    setTypeface(typeface, Typeface.BOLD)
                    setPadding(0, dp(4), 0, 0)
                }

                detail.addView(tvTitle)
                detail.addView(tvSub)
                detail.addView(tvAction)

                row.addView(
                    detail,
                    LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f
                    )
                )

                row.addView(Space(context), LinearLayout.LayoutParams(dp(8), 1))

                val deleteButton = MaterialButton(context).apply {
                    text = "Borrar"
                    isAllCaps = false
                    textSize = 11f
                    minWidth = 0
                    minimumWidth = 0
                    insetTop = 0
                    insetBottom = 0
                    setPadding(dp(8), 0, dp(8), 0)
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FDECEC"))
                    setTextColor(Color.parseColor("#B42318"))
                    isEnabled = canDelete
                    alpha = if (canDelete) 1f else 0.45f
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        dp(36)
                    )
                    setOnClickListener {
                        setFragmentResult(
                            REQUEST_KEY,
                            bundleOf(
                                RESULT_ACTION to ACTION_DELETE_ONE,
                                RESULT_PDF_ID to pdfId,
                                RESULT_FILE_NAME to title
                            )
                        )
                        dismiss()
                    }
                }

                row.addView(deleteButton)
                card.addView(row)
                listContainer.addView(card)
            }
        }

        val scroll = ScrollView(context).apply {
            addView(listContainer)
        }

        val builder = MaterialAlertDialogBuilder(context)
            .setTitle("PDFs en la nube (${ids.size})")
            .setView(scroll)
            .setNegativeButton("Cerrar", null)

        if (ids.isNotEmpty() && canDelete) {
            builder.setPositiveButton("Borrar todos") { _, _ ->
                setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(RESULT_ACTION to ACTION_DELETE_ALL)
                )
            }
        }

        val dialog = builder.create()
        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog, R.color.dialog_confirm_background)
        }

        return dialog
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "CloudPdfsDialogFragment"
        const val REQUEST_KEY = "request_cloud_pdfs_action"
        const val RESULT_ACTION = "result_action"
        const val RESULT_PDF_ID = "result_pdf_id"
        const val RESULT_FILE_NAME = "result_file_name"

        const val ACTION_OPEN = "action_open"
        const val ACTION_DELETE_ONE = "action_delete_one"
        const val ACTION_DELETE_ALL = "action_delete_all"

        private const val ARG_IDS = "arg_ids"
        private const val ARG_TITLES = "arg_titles"
        private const val ARG_SUBTITLES = "arg_subtitles"
        private const val ARG_CAN_DELETE = "arg_can_delete"

        fun newInstance(
            items: List<CloudPdfMediaPayload>,
            canDelete: Boolean = true
        ): CloudPdfsDialogFragment {
            val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-MX"))
            val ids = ArrayList<String>(items.size)
            val titles = ArrayList<String>(items.size)
            val subtitles = ArrayList<String>(items.size)

            items.forEach { item ->
                ids.add(item.id)
                titles.add(item.fileName)
                val sizeKb = ((item.sizeBytes + 1023) / 1024).coerceAtLeast(1)
                val dateStr = if (item.updatedAtMillis > 0L) {
                    dateFormat.format(Date(item.updatedAtMillis))
                } else {
                    "Respaldo en nube"
                }
                val metaPrefix = listOf(item.company, item.period)
                    .filter { it.isNotBlank() }
                    .joinToString(" · ")
                val subtitle = if (metaPrefix.isNotBlank()) {
                    "$metaPrefix\n$dateStr · $sizeKb KB"
                } else {
                    "$dateStr · $sizeKb KB"
                }
                subtitles.add(subtitle)
            }

            return CloudPdfsDialogFragment().apply {
                arguments = bundleOf(
                    ARG_IDS to ids,
                    ARG_TITLES to titles,
                    ARG_SUBTITLES to subtitles,
                    ARG_CAN_DELETE to canDelete
                )
            }
        }
    }
}
