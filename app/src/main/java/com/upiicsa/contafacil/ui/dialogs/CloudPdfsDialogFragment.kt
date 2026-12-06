package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.upiicsa.contafacil.R
import com.upiicsa.contafacil.data.cloud.CloudPdfMediaPayload
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Muestra el historial de documentos PDF respaldados en Firebase Realtime Database
 * y devuelve el identificador elegido para abrirlo dentro de la app.
 */
class CloudPdfsDialogFragment : DialogFragment() {

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val ids = requireArguments().getStringArrayList(ARG_IDS).orEmpty()
        val titles = requireArguments().getStringArrayList(ARG_TITLES).orEmpty()
        val subtitles = requireArguments().getStringArrayList(ARG_SUBTITLES).orEmpty()

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }

        if (ids.isEmpty()) {
            val emptyView = TextView(context).apply {
                text = "Aún no hay PDFs respaldados en la nube.\nExporta un reporte con internet para verlo aquí."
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
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = dp(8)
                    }
                    setOnClickListener {
                        setFragmentResult(
                            REQUEST_KEY,
                            bundleOf(RESULT_PDF_ID to pdfId)
                        )
                        dismiss()
                    }
                }

                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(10), dp(12), dp(10))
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

                row.addView(tvTitle)
                row.addView(tvSub)
                row.addView(tvAction)
                card.addView(row)
                listContainer.addView(card)
            }
        }

        val scroll = ScrollView(context).apply {
            addView(listContainer)
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle("PDFs en la nube (${ids.size})")
            .setView(scroll)
            .setNegativeButton("Cerrar", null)
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog, R.color.teal)
        }

        return dialog
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "CloudPdfsDialogFragment"
        const val REQUEST_KEY = "request_open_cloud_pdf"
        const val RESULT_PDF_ID = "result_pdf_id"

        private const val ARG_IDS = "arg_ids"
        private const val ARG_TITLES = "arg_titles"
        private const val ARG_SUBTITLES = "arg_subtitles"

        fun newInstance(items: List<CloudPdfMediaPayload>): CloudPdfsDialogFragment {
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
                    ARG_SUBTITLES to subtitles
                )
            }
        }
    }
}
