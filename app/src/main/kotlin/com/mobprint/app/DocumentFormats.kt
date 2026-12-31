package com.mobprint.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale

/** File types mobPRINT knows how to turn into printable sheets. */
enum class DocumentKind(val labelRes: Int) {
    PDF(R.string.kind_pdf),
    DOCX(R.string.kind_docx),
    TXT(R.string.kind_txt),
    SVG(R.string.kind_svg),
    IMAGE(R.string.kind_image),
    UNSUPPORTED(R.string.kind_unsupported),
    ;

    /** True when the source must be converted to a PDF before printing. */
    val needsPreparation: Boolean
        get() = this == DOCX || this == TXT || this == SVG || this == IMAGE
}

/**
 * Content URIs do not always carry a reliable MIME type, so both the
 * provider's type and the file extension are considered. Extension wins for
 * formats whose provider type is commonly reported as
 * application/octet-stream (DOCX, TXT, SVG).
 */
object DocumentFormats {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")

    fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(
                uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) cursor.getString(index) else null
                } else {
                    null
                }
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "document"
    }

    fun mimeType(context: Context, uri: Uri): String =
        runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()

    fun extensionOf(name: String): String =
        name.substringAfterLast('.', "").lowercase(Locale.US)

    fun detect(displayName: String, mimeType: String?): DocumentKind {
        val mime = mimeType.orEmpty().lowercase(Locale.US)
        val extension = extensionOf(displayName)
        return when {
            extension == "pdf" || mime == "application/pdf" -> DocumentKind.PDF
            extension == "docx" ||
                mime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                DocumentKind.DOCX
            extension == "txt" || mime == "text/plain" -> DocumentKind.TXT
            extension == "svg" || mime == "image/svg+xml" -> DocumentKind.SVG
            extension in imageExtensions || mime.startsWith("image/") -> DocumentKind.IMAGE
            else -> DocumentKind.UNSUPPORTED
        }
    }

    fun isLegacyWord(displayName: String, mimeType: String?): Boolean =
        extensionOf(displayName) == "doc" ||
            mimeType.equals("application/msword", ignoreCase = true)
}
