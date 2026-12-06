package com.upiicsa.contafacil.data.local

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class StagedPdfDocument(
    val id: String,
    val fileName: String,
    val company: String = "",
    val period: String = "",
    val pdfBytes: ByteArray,
    val updatedAtMillis: Long
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StagedPdfDocument) return false
        return id == other.id &&
            fileName == other.fileName &&
            company == other.company &&
            period == other.period &&
            updatedAtMillis == other.updatedAtMillis &&
            pdfBytes.contentEquals(other.pdfBytes)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + company.hashCode()
        result = 31 * result + period.hashCode()
        result = 31 * result + pdfBytes.contentHashCode()
        result = 31 * result + updatedAtMillis.hashCode()
        return result
    }
}

interface LocalPdfMediaStore {
    suspend fun savePendingPdf(
        fileName: String,
        pdfBytes: ByteArray,
        updatedAtMillis: Long,
        company: String = "",
        period: String = ""
    ): String

    suspend fun loadPendingPdfs(): List<StagedPdfDocument>
    suspend fun removePendingPdf(id: String)
    suspend fun clearAllPendingPdfs()
}

/**
 * Cola local offline de documentos PDF generados sin conexión.
 * Cada PDF se almacena de forma independiente ({id}.pdf + {id}.meta) para
 * soportar múltiples exportaciones en Modo Avión y despacharlas en orden al reconectar.
 */
class FileLocalPdfMediaStore(
    context: Context
) : LocalPdfMediaStore {

    private val reportsDir = File(context.applicationContext.filesDir, "reports")

    override suspend fun savePendingPdf(
        fileName: String,
        pdfBytes: ByteArray,
        updatedAtMillis: Long,
        company: String,
        period: String
    ): String = withContext(Dispatchers.IO) {
        if (!reportsDir.exists()) {
            reportsDir.mkdirs()
        }
        val suffix = UUID.randomUUID().toString().take(6)
        val id = "pdf_${updatedAtMillis}_$suffix"
        val pdfFile = File(reportsDir, "$id.pdf")
        val metaFile = File(reportsDir, "$id.meta")

        pdfFile.writeBytes(pdfBytes)
        val cleanCompany = company.replace("\n", " ")
        val cleanPeriod = period.replace("\n", " ")
        metaFile.writeText(
            "$updatedAtMillis\n$fileName\n$id\n$cleanCompany\n$cleanPeriod",
            Charsets.UTF_8
        )
        id
    }

    override suspend fun loadPendingPdfs(): List<StagedPdfDocument> = withContext(Dispatchers.IO) {
        if (!reportsDir.exists()) return@withContext emptyList()
        val metaFiles = reportsDir.listFiles { file -> file.isFile && file.name.endsWith(".meta") }
            ?: return@withContext emptyList()

        metaFiles.mapNotNull { metaFile ->
            runCatching {
                val baseName = metaFile.name.removeSuffix(".meta")
                val pdfFile = File(reportsDir, "$baseName.pdf")
                if (!pdfFile.exists()) return@runCatching null

                val lines = metaFile.readLines(Charsets.UTF_8)
                val updatedAt = lines.firstOrNull()?.toLongOrNull() ?: return@runCatching null
                val fileName = lines.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Estados_Financieros.pdf"
                val id = lines.getOrNull(2)?.takeIf { it.isNotBlank() } ?: baseName
                val company = lines.getOrNull(3).orEmpty()
                val period = lines.getOrNull(4).orEmpty()
                val bytes = pdfFile.readBytes()
                if (bytes.isEmpty()) return@runCatching null

                StagedPdfDocument(
                    id = id,
                    fileName = fileName,
                    company = company,
                    period = period,
                    pdfBytes = bytes,
                    updatedAtMillis = updatedAt
                )
            }.getOrNull()
        }.sortedBy { it.updatedAtMillis }
    }

    override suspend fun removePendingPdf(id: String) = withContext(Dispatchers.IO) {
        runCatching {
            File(reportsDir, "$id.pdf").takeIf { it.exists() }?.delete()
            File(reportsDir, "$id.meta").takeIf { it.exists() }?.delete()
            // Limpiar también archivos legados si existieran
            File(reportsDir, "latest_report.pdf").takeIf { it.exists() }?.delete()
            File(reportsDir, "latest_report.meta").takeIf { it.exists() }?.delete()
        }
        Unit
    }

    override suspend fun clearAllPendingPdfs() = withContext(Dispatchers.IO) {
        runCatching {
            reportsDir.listFiles()?.forEach { it.delete() }
        }
        Unit
    }
}
