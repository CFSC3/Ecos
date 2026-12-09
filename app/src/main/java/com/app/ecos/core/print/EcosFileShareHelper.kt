package com.app.ecos.core.print

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EcosFileShareHelper(
    private val context: Context
) {
    private val authority: String
        get() = "${context.packageName}.fileprovider"

    fun createVideoCaptureUri(): Uri {
        val capturesDir = File(context.cacheDir, CAPTURES_DIR_NAME).apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val captureFile = File(capturesDir, "ecos_capture_$timestamp.mp4")
        return getUriForFile(captureFile)
    }

    fun createPrintPdfOutputFile(baseTitle: String): File {
        val printsDir = File(context.filesDir, PRINTS_DIR_NAME).apply { mkdirs() }
        val sanitizedTitle = sanitizeFileName(baseTitle).ifBlank { "foto_viva" }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return File(printsDir, "ecos_${sanitizedTitle}_$timestamp.pdf")
    }

    fun getUriForFile(file: File): Uri {
        return FileProvider.getUriForFile(context, authority, file)
    }

    fun openPdf(pdfFile: File): Result<Unit> = runCatching {
        require(pdfFile.exists()) { "Arquivo PDF não encontrado para visualização." }

        val uri = getUriForFile(pdfFile)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, MIME_TYPE_PDF)
            clipData = ClipData.newRawUri(pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        try {
            context.startActivity(viewIntent)
        } catch (_: ActivityNotFoundException) {
            error("Nenhum leitor de PDF instalado neste aparelho.")
        }
    }

    fun sharePdf(pdfFile: File, title: String): Result<Unit> = runCatching {
        require(pdfFile.exists()) { "Arquivo PDF não encontrado para compartilhamento." }

        val uri = getUriForFile(pdfFile)
        val safeTitle = title.trim().ifBlank { "Foto Viva" }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = MIME_TYPE_PDF
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Ecos AR — $safeTitle")
            putExtra(
                Intent.EXTRA_TEXT,
                "PDF do Ecos pronto para impressão em A4 (use Tamanho Real / 100%)."
            )
            clipData = ClipData.newRawUri(pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        val chooser = Intent.createChooser(sendIntent, "Compartilhar PDF para impressão").apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    fun cleanupStaleCaptures(maxAgeMillis: Long = DEFAULT_CAPTURE_MAX_AGE_MS) {
        val capturesDir = File(context.cacheDir, CAPTURES_DIR_NAME)
        if (!capturesDir.exists()) return

        val cutoff = System.currentTimeMillis() - maxAgeMillis
        capturesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) {
                file.delete()
            }
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        return normalized
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(36)
    }

    private companion object {
        const val CAPTURES_DIR_NAME = "ecos_captures"
        const val PRINTS_DIR_NAME = "ecos_prints"
        const val MIME_TYPE_PDF = "application/pdf"
        const val DEFAULT_CAPTURE_MAX_AGE_MS = 24L * 60L * 60L * 1_000L
    }
}