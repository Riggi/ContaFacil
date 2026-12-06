package com.upiicsa.contafacil

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val LEFT = 38f
    private const val RIGHT = 557f
    private const val BOTTOM_LIMIT = 780f

    // Espacio reservado para las firmas en la última página.
    private const val SIGNATURE_CONTENT_LIMIT = 670f
    private const val SIGNATURE_DIVIDER_Y = 686f
    private const val SIGNATURE_LABEL_Y = 704f
    private const val SIGNATURE_LINE_Y = 715f
    private const val SIGNATURE_NAME_Y = 734f

    // Generar los dos estados financieros en un solo PDF.
    fun write(
        output: OutputStream,
        company: String,
        period: String,
        report: FinancialReport,
        elaboratedBy: String = "",
        authorizedBy: String = "",
        locationLabel: String = ""
    ) {

        val document = PdfDocument()

        try {

            var nextPage = 1

            // Preparar las líneas del Estado de Resultados.
            val incomeLines = report.income.lines.toMutableList()

            if (report.income.warnings.isNotEmpty()) {

                incomeLines.add(
                    StatementLine(
                        "OBSERVACIONES",
                        style = LineStyle.SECTION
                    )
                )

                report.income.warnings.forEach { warning ->

                    incomeLines.add(
                        StatementLine(
                            "• $warning",
                            style = LineStyle.WARNING
                        )
                    )
                }
            }

            // Generar el Estado de Resultados.
            nextPage = drawReport(
                document = document,
                firstPageNumber = nextPage,
                title = "ESTADO DE RESULTADOS",
                company = company,
                period = period,
                lines = incomeLines,
                elaboratedBy = elaboratedBy,
                authorizedBy = authorizedBy,
                locationLabel = locationLabel
            )

            // Preparar las líneas del Estado de Situación Financiera.
            val positionLines = report.position.lines.toMutableList()

            if (report.position.warnings.isNotEmpty()) {

                positionLines.add(
                    StatementLine(
                        "OBSERVACIONES",
                        style = LineStyle.SECTION
                    )
                )

                report.position.warnings.forEach { warning ->

                    positionLines.add(
                        StatementLine(
                            "• $warning",
                            style = LineStyle.WARNING
                        )
                    )
                }
            }

            // Generar el Estado de Situación Financiera.
            drawReport(
                document = document,
                firstPageNumber = nextPage,
                title = "ESTADO DE SITUACIÓN FINANCIERA",
                company = company,
                period = period,
                lines = positionLines,
                elaboratedBy = elaboratedBy,
                authorizedBy = authorizedBy,
                locationLabel = locationLabel
            )

            document.writeTo(output)

        } finally {
            document.close()
        }
    }

    // Dibujar un estado financiero y controlar su paginación.
    private fun drawReport(
        document: PdfDocument,
        firstPageNumber: Int,
        title: String,
        company: String,
        period: String,
        lines: List<StatementLine>,
        elaboratedBy: String,
        authorizedBy: String,
        locationLabel: String
    ): Int {

        var pageNumber = firstPageNumber

        var page = createPage(
            document,
            pageNumber,
            title,
            company,
            period,
            locationLabel,
            false
        )

        var canvas = page.canvas
        var y = 150f

        lines.forEachIndexed { index, line ->

            val rowHeight = calculateRowHeight(line)
            val isLastLine = index == lines.lastIndex

            // En la última línea se reserva espacio para las firmas.
            val availableBottom = if (isLastLine) {
                SIGNATURE_CONTENT_LIMIT
            } else {
                BOTTOM_LIMIT
            }

            // Crear otra página cuando no exista espacio suficiente.
            if (y + rowHeight > availableBottom) {

                drawFooter(canvas, pageNumber)
                document.finishPage(page)

                pageNumber++

                page = createPage(
                    document,
                    pageNumber,
                    title,
                    company,
                    period,
                    locationLabel,
                    true
                )

                canvas = page.canvas
                y = 150f
            }

            drawLine(
                canvas,
                line,
                y
            )

            y += rowHeight
        }

        // Firmas únicamente al final de este estado financiero.
        drawSignatures(
            canvas,
            elaboratedBy,
            authorizedBy
        )

        drawFooter(
            canvas,
            pageNumber
        )

        document.finishPage(page)

        return pageNumber + 1
    }

    // Calcular la altura de cada renglón.
    private fun calculateRowHeight(
        line: StatementLine
    ): Float {

        return when (line.style) {

            LineStyle.SECTION -> 24f

            LineStyle.NORMAL,
            LineStyle.TOTAL -> 19f

            LineStyle.WARNING -> {

                val paint = textPaint(8.7f, false)

                val wrapped = wrapText(
                    line.label,
                    RIGHT - LEFT - 10f,
                    paint
                )

                (wrapped.size * 11f + 8f).coerceAtLeast(19f)
            }
        }
    }

    // Dibujar cada tipo de línea del reporte.
    private fun drawLine(
        canvas: Canvas,
        line: StatementLine,
        y: Float
    ) {

        when (line.style) {

            LineStyle.SECTION -> {

                val sectionPaint = Paint(
                    Paint.ANTI_ALIAS_FLAG
                ).apply {
                    color = android.graphics.Color.rgb(
                        234,
                        241,
                        247
                    )
                }

                canvas.drawRect(
                    LEFT,
                    y - 13f,
                    RIGHT,
                    y + 7f,
                    sectionPaint
                )

                val paint = textPaint(
                    10f,
                    true
                ).apply {
                    color = android.graphics.Color.rgb(
                        23,
                        50,
                        77
                    )
                }

                canvas.drawText(
                    line.label.uppercase(),
                    LEFT + 5f,
                    y + 1f,
                    paint
                )
            }

            LineStyle.TOTAL -> {

                val totalPaint = Paint(
                    Paint.ANTI_ALIAS_FLAG
                ).apply {
                    color = android.graphics.Color.rgb(
                        245,
                        248,
                        251
                    )
                }

                canvas.drawRect(
                    LEFT,
                    y - 13f,
                    RIGHT,
                    y + 6f,
                    totalPaint
                )

                val paint = textPaint(
                    10f,
                    true
                ).apply {
                    color = android.graphics.Color.rgb(
                        23,
                        50,
                        77
                    )
                }

                canvas.drawText(
                    line.label,
                    LEFT + 5f,
                    y + 1f,
                    paint
                )

                drawAmount(
                    canvas,
                    line.amountCents,
                    y + 1f,
                    paint
                )
            }

            LineStyle.WARNING -> {

                val paint = textPaint(
                    8.7f,
                    false
                ).apply {
                    color = android.graphics.Color.rgb(
                        180,
                        35,
                        24
                    )
                }

                drawWrapped(
                    canvas,
                    line.label,
                    LEFT + 5f,
                    y,
                    RIGHT - LEFT - 10f,
                    paint
                )
            }

            LineStyle.NORMAL -> {

                val paint = textPaint(
                    9.5f,
                    false
                ).apply {
                    color = android.graphics.Color.rgb(
                        65,
                        86,
                        107
                    )
                }

                canvas.drawText(
                    line.label,
                    LEFT + 5f,
                    y + 1f,
                    paint
                )

                drawAmount(
                    canvas,
                    line.amountCents,
                    y + 1f,
                    paint
                )
            }
        }
    }

    // Crear una página del PDF.
    private fun createPage(
        document: PdfDocument,
        pageNumber: Int,
        title: String,
        company: String,
        period: String,
        locationLabel: String,
        continuation: Boolean
    ): PdfDocument.Page {

        val pageInfo = PdfDocument.PageInfo.Builder(
            PAGE_WIDTH,
            PAGE_HEIGHT,
            pageNumber
        ).create()

        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawColor(
            android.graphics.Color.WHITE
        )

        // Encabezado azul oscuro.
        val header = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = android.graphics.Color.rgb(
                23,
                50,
                77
            )
        }

        canvas.drawRect(
            0f,
            0f,
            PAGE_WIDTH.toFloat(),
            115f,
            header
        )

        // Título del estado.
        val titlePaint = textPaint(
            if (title.length > 30) 15f else 18f,
            true
        ).apply {
            color = android.graphics.Color.WHITE
        }

        canvas.drawText(
            title,
            LEFT,
            36f,
            titlePaint
        )

        // Nombre de la empresa.
        val companyPaint = textPaint(
            11f,
            true
        ).apply {
            color = android.graphics.Color.WHITE
        }

        canvas.drawText(
            company.take(65),
            LEFT,
            61f,
            companyPaint
        )

        // Periodo contable.
        val periodPaint = textPaint(
            9.5f,
            false
        ).apply {
            color = android.graphics.Color.rgb(
                218,
                230,
                240
            )
        }

        canvas.drawText(
            "Periodo: ${period.take(75)}",
            LEFT,
            82f,
            periodPaint
        )

        if (locationLabel.isNotBlank()) {
            val locationPaint = textPaint(
                8.3f,
                false
            ).apply {
                color = android.graphics.Color.rgb(
                    188,
                    224,
                    220
                )
            }
            canvas.drawText(
                "Sede GPS: ${locationLabel.take(75)}",
                LEFT,
                95f,
                locationPaint
            )
        }

        // Línea verde azulado del encabezado.
        val accent = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = android.graphics.Color.rgb(
                18,
                175,
                160
            )
        }

        val accentTop = if (locationLabel.isNotBlank()) 103f else 100f
        canvas.drawRect(
            LEFT,
            accentTop,
            LEFT + 90f,
            accentTop + 4f,
            accent
        )

        // Indicador de continuación.
        if (continuation) {

            val continuationPaint = textPaint(
                8.5f,
                false
            ).apply {
                color = android.graphics.Color.rgb(
                    102,
                    120,
                    138
                )
            }

            canvas.drawText(
                "Continuación del estado",
                LEFT,
                135f,
                continuationPaint
            )
        }

        return page
    }

    // Dibujar las firmas al final del estado financiero.
    private fun drawSignatures(
        canvas: Canvas,
        elaboratedBy: String,
        authorizedBy: String
    ) {

        // Separador de las firmas.
        val dividerPaint = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = android.graphics.Color.rgb(
                220,
                229,
                237
            )
            strokeWidth = 0.9f
        }

        canvas.drawLine(
            LEFT,
            SIGNATURE_DIVIDER_Y,
            RIGHT,
            SIGNATURE_DIVIDER_Y,
            dividerPaint
        )

        // Distribución en dos columnas.
        val gap = 30f

        val columnWidth = (
                RIGHT - LEFT - gap
                ) / 2f

        val leftX = LEFT

        val rightX = LEFT + columnWidth + gap

        // Etiquetas.
        val labelPaint = textPaint(
            9f,
            true
        ).apply {
            color = android.graphics.Color.rgb(
                23,
                50,
                77
            )
            textAlign = Paint.Align.CENTER
        }

        canvas.drawText(
            "ELABORÓ",
            leftX + columnWidth / 2f,
            SIGNATURE_LABEL_Y,
            labelPaint
        )

        canvas.drawText(
            "AUTORIZÓ",
            rightX + columnWidth / 2f,
            SIGNATURE_LABEL_Y,
            labelPaint
        )

        // Líneas para las firmas manuscritas.
        val signatureLinePaint = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = android.graphics.Color.rgb(
                102,
                120,
                138
            )
            strokeWidth = 0.8f
        }

        canvas.drawLine(
            leftX + 8f,
            SIGNATURE_LINE_Y,
            leftX + columnWidth - 8f,
            SIGNATURE_LINE_Y,
            signatureLinePaint
        )

        canvas.drawLine(
            rightX + 8f,
            SIGNATURE_LINE_Y,
            rightX + columnWidth - 8f,
            SIGNATURE_LINE_Y,
            signatureLinePaint
        )

        // Nombres centrados.
        val namePaint = textPaint(
            8.5f,
            true
        ).apply {
            color = android.graphics.Color.rgb(
                65,
                86,
                107
            )
            textAlign = Paint.Align.CENTER
        }

        drawCenteredName(
            canvas,
            elaboratedBy,
            leftX + columnWidth / 2f,
            columnWidth - 12f,
            SIGNATURE_NAME_Y,
            namePaint
        )

        drawCenteredName(
            canvas,
            authorizedBy,
            rightX + columnWidth / 2f,
            columnWidth - 12f,
            SIGNATURE_NAME_Y,
            namePaint
        )
    }

    // Ajustar el nombre para que quede centrado.
    private fun drawCenteredName(
        canvas: Canvas,
        name: String,
        centerX: Float,
        maxWidth: Float,
        startY: Float,
        paint: Paint
    ) {

        val text = name.ifBlank {
            " "
        }

        val lines = wrapText(
            text,
            maxWidth,
            paint
        ).take(3)

        lines.forEachIndexed { index, line ->

            canvas.drawText(
                line,
                centerX,
                startY + index * 11f,
                paint
            )
        }
    }

    // Dibujar un importe alineado a la derecha.
    private fun drawAmount(
        canvas: Canvas,
        amountCents: Long?,
        y: Float,
        paint: Paint
    ) {

        if (amountCents == null) return

        val text = Money.format(amountCents)

        canvas.drawText(
            text,
            RIGHT - paint.measureText(text) - 5f,
            y,
            paint
        )
    }

    // Dibujar texto dividido en varias líneas.
    private fun drawWrapped(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        paint: Paint
    ) {

        wrapText(
            text,
            maxWidth,
            paint
        ).forEachIndexed { index, line ->

            canvas.drawText(
                line,
                x,
                y + index * 11f,
                paint
            )
        }
    }

    // Separar el texto según el ancho disponible.
    private fun wrapText(
        text: String,
        maxWidth: Float,
        paint: Paint
    ): List<String> {

        val words = text.split(
            Regex("\\s+")
        )

        val lines = mutableListOf<String>()

        var currentLine = ""

        words.forEach { word ->

            val candidate = if (currentLine.isBlank()) {
                word
            } else {
                "$currentLine $word"
            }

            if (
                paint.measureText(candidate) > maxWidth &&
                currentLine.isNotBlank()
            ) {

                lines.add(currentLine)
                currentLine = word

            } else {

                currentLine = candidate
            }
        }

        if (currentLine.isNotBlank()) {
            lines.add(currentLine)
        }

        return lines.ifEmpty {
            listOf("")
        }
    }

    // Pie de página de cada hoja.
    private fun drawFooter(
        canvas: Canvas,
        pageNumber: Int
    ) {

        val divider = Paint(
            Paint.ANTI_ALIAS_FLAG
        ).apply {
            color = android.graphics.Color.rgb(
                220,
                229,
                237
            )
            strokeWidth = 0.8f
        }

        canvas.drawLine(
            LEFT,
            808f,
            RIGHT,
            808f,
            divider
        )

        val paint = textPaint(
            8f,
            false
        ).apply {
            color = android.graphics.Color.rgb(
                102,
                120,
                138
            )
        }

        canvas.drawText(
            "ContaFacil · Estados financieros generados en Android",
            LEFT,
            824f,
            paint
        )

        val number = "Página $pageNumber"

        canvas.drawText(
            number,
            RIGHT - paint.measureText(number),
            824f,
            paint
        )
    }

    // Configuración de los estilos de texto.
    private fun textPaint(
        size: Float,
        bold: Boolean
    ): Paint = Paint(
        Paint.ANTI_ALIAS_FLAG
    ).apply {

        textSize = size

        typeface = if (bold) {

            Typeface.create(
                Typeface.SANS_SERIF,
                Typeface.BOLD
            )

        } else {

            Typeface.create(
                Typeface.SANS_SERIF,
                Typeface.NORMAL
            )
        }
    }
}