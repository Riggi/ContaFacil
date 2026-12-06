package com.upiicsa.contafacil.ui.dialogs

import android.app.Dialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.upiicsa.contafacil.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Visor nativo de documentos PDF dentro de la app mediante [PdfRenderer],
 * con opción adicional para abrir el archivo con un lector externo vía [FileProvider].
 */
class PdfViewerDialogFragment : DialogFragment() {

    private val renderedBitmaps = mutableListOf<Bitmap>()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        val filePath = requireArguments().getString(ARG_FILE_PATH).orEmpty()
        val title = requireArguments().getString(ARG_TITLE).orEmpty()
            .ifBlank { "Vista previa del PDF" }

        val pagesContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(12))
            setBackgroundColor(Color.parseColor("#F3F6FA"))
        }

        val statusLabel = TextView(context).apply {
            text = "Cargando páginas del PDF..."
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#66788A"))
            setPadding(dp(8), dp(20), dp(8), dp(20))
        }
        pagesContainer.addView(statusLabel)

        val scrollView = ScrollView(context).apply {
            addView(pagesContainer)
        }

        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(scrollView)
            .setNegativeButton("Cerrar", null)
            .setPositiveButton("Abrir externo", null)
            .create()

        dialog.setOnShowListener {
            DialogStyling.applyButtonColors(context, dialog, R.color.teal)

            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
                openExternally(filePath, pagesContainer)
            }

            lifecycleScope.launch {
                val pages = withContext(Dispatchers.IO) {
                    renderPdfPages(File(filePath))
                }

                if (!isAdded) {
                    pages.forEach { it.recycle() }
                    return@launch
                }

                pagesContainer.removeAllViews()
                if (pages.isEmpty()) {
                    statusLabel.text = "No fue posible renderizar el archivo PDF."
                    pagesContainer.addView(statusLabel)
                    return@launch
                }

                renderedBitmaps.addAll(pages)
                pages.forEachIndexed { index, bitmap ->
                    val pageHeader = TextView(context).apply {
                        text = "Página ${index + 1} de ${pages.size}"
                        textSize = 11f
                        setTextColor(Color.parseColor("#66788A"))
                        setPadding(dp(4), dp(if (index == 0) 2 else 10), dp(4), dp(4))
                    }
                    pagesContainer.addView(pageHeader)

                    val pageCard = MaterialCardView(context).apply {
                        radius = dp(8).toFloat()
                        cardElevation = 0f
                        strokeWidth = dp(1)
                        strokeColor = Color.parseColor("#DCE5ED")
                        setCardBackgroundColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    }

                    val imageView = ImageView(context).apply {
                        setImageBitmap(bitmap)
                        adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    }

                    pageCard.addView(imageView)
                    pagesContainer.addView(pageCard)
                }
            }
        }

        return dialog
    }

    override fun onDestroy() {
        renderedBitmaps.forEach { bmp ->
            if (!bmp.isRecycled) bmp.recycle()
        }
        renderedBitmaps.clear()
        super.onDestroy()
    }

    private fun renderPdfPages(file: File): List<Bitmap> {
        if (!file.exists()) return emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val maxRenderWidth = 1080
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val scale = (maxRenderWidth.toFloat() / page.width.coerceAtLeast(1))
                                .coerceIn(1f, 2f)
                            val width = (page.width * scale).toInt().coerceAtLeast(1)
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmaps.add(bitmap)
                        }
                    }
                }
            }
        }
        return bitmaps
    }

    private fun openExternally(filePath: String, anchor: LinearLayout) {
        val context = requireContext()
        val file = File(filePath)
        if (!file.exists()) {
            Snackbar.make(anchor, "El archivo PDF ya no está disponible.", Snackbar.LENGTH_SHORT).show()
            return
        }

        runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        }.onFailure {
            Snackbar.make(
                anchor,
                "No se encontró un lector PDF externo; puedes verlo aquí mismo.",
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "PdfViewerDialogFragment"
        private const val ARG_FILE_PATH = "arg_file_path"
        private const val ARG_TITLE = "arg_title"

        fun newInstance(filePath: String, title: String): PdfViewerDialogFragment {
            return PdfViewerDialogFragment().apply {
                arguments = bundleOf(
                    ARG_FILE_PATH to filePath,
                    ARG_TITLE to title
                )
            }
        }
    }
}
