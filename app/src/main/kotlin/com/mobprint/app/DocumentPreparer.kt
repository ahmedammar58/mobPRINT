package com.mobprint.app

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import dev.jenil.capt.CaptLogger
import dev.jenil.capt.PageGeometry
import org.zwobble.mammoth.DocumentConverter
import java.io.File
import java.io.InputStream

/** A PDF-ready copy of the selected source, plus how many pages it has. */
data class PreparedDocument(
    val pdfFile: File,
    val pageCount: Int,
    val kind: DocumentKind,
    val paperSize: String,
)

/**
 * Converts every supported non-PDF source into a temporary PDF.
 *
 * All work is blocking and belongs on a worker thread. The returned file is
 * owned by the caller and lives in the app cache until it is deleted or the
 * cache is cleared.
 */
object DocumentPreparer {
    private const val MAX_DOCX_HTML_CHARS = 12 * 1024 * 1024

    fun prepare(
        context: Context,
        uri: Uri,
        kind: DocumentKind,
        geometry: PageGeometry,
        logger: CaptLogger = CaptLogger.NONE,
    ): PreparedDocument {
        require(kind.needsPreparation) { "only non-PDF documents need preparation" }
        val started = System.currentTimeMillis()
        val output = File(context.cacheDir, "mobprint_${kind.name.lowercase()}_${System.nanoTime()}.pdf")
        try {
            val pages: Int = when (kind) {
                DocumentKind.IMAGE -> {
                    val pdf = PdfFactory.imageToPdf(context, uri, geometry)
                    moveInto(pdf, output)
                    1
                }
                DocumentKind.SVG -> {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        SvgPdfRenderer.render(input, geometry, output)
                    } ?: error("cannot open SVG file")
                }
                DocumentKind.TXT -> {
                    val text = context.contentResolver.openInputStream(uri)?.use { input ->
                        PlainTextPdfRenderer.readText(input)
                    } ?: error("cannot open text file")
                    PlainTextPdfRenderer.render(text, geometry, output)
                    countPages(output)
                }
                DocumentKind.DOCX -> {
                    val html = convertDocx(context, uri)
                    if (html.length > MAX_DOCX_HTML_CHARS) {
                        throw DocumentTooLargeException("Word document is too large to prepare")
                    }
                    HtmlPdfRenderer.render(html, geometry, output).also {
                        logger.log("DOCX converted: ${html.length} chars -> $it page(s)")
                    }
                }
                else -> error("unsupported document kind: $kind")
            }
            logger.log(
                "${kind.name.lowercase()} prepared in ${System.currentTimeMillis() - started}ms " +
                    "($pages page(s), ${output.length() / 1024} KB)",
            )
            return PreparedDocument(output, pages, kind, geometry.name)
        } catch (t: Throwable) {
            output.delete()
            throw t
        }
    }

    private fun convertDocx(context: Context, uri: Uri): String {
        val converter = DocumentConverter()
            // Mammoth reads an embedded style map only to write it back with
            // javax.xml.stream, which Android does not ship. We do not need it.
            .disableEmbeddedStyleMap()
            .addStyleMap(
                """
                p.Title => h1:fresh
                p.Subtitle => h2:fresh
                u => u
                """.trimIndent(),
            )
        val input: InputStream = context.contentResolver.openInputStream(uri)
            ?: error("cannot open Word document")
        input.use {
            val result = converter.convertToHtml(it)
            return result.value
        }
    }

    private fun moveInto(source: File, destination: File) {
        if (!source.renameTo(destination)) {
            source.copyTo(destination, overwrite = true)
            source.delete()
        }
    }

    fun countPages(file: File): Int =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            val renderer = PdfRenderer(descriptor)
            try {
                renderer.pageCount
            } finally {
                renderer.close()
            }
        }
}
