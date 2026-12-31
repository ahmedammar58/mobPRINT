package com.mobprint.app

import android.graphics.Color
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import dev.jenil.capt.PageGeometry
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import kotlin.math.min

/** Raised when a source document is larger than mobPRINT can prepare safely. */
class DocumentTooLargeException(message: String) : Exception(message)

/**
 * Turns a plain-text file into a paginated PDF.
 *
 * UTF-8 (with or without BOM), UTF-16 with BOM, and Windows-1256 are accepted
 * so Arabic text files saved by older Windows tools also print correctly.
 * Form-feed characters start a new page, like a text editor's print command.
 */
object PlainTextPdfRenderer {
    private const val MAX_TEXT_BYTES = 4 * 1024 * 1024
    private const val TEXT_WINDOW = 24_000
    private const val FONT_SIZE = 11f
    private const val LINE_SPACING = 1.32f

    fun readText(input: InputStream): String {
        val bytes = readBounded(input, MAX_TEXT_BYTES)
        if (bytes.isEmpty()) return ""
        return decode(bytes)
    }

    fun render(text: String, geometry: PageGeometry, output: File) {
        val normalized = text
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace("\t", "    ")
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = FONT_SIZE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        PdfPageWriter(geometry).use { writer ->
            val sections = normalized.split('\u000C')
            for ((index, section) in sections.withIndex()) {
                if (index > 0) writer.newPage()
                renderSection(section, writer, paint)
            }
            if (writer.pageNumber == 0) writer.newPage()
            writer.writeTo(output)
        }
    }

    private fun renderSection(section: String, writer: PdfPageWriter, paint: TextPaint) {
        if (section.isEmpty()) return
        var offset = 0
        while (offset < section.length) {
            writer.ensureSpace(1f)
            val windowLength = min(section.length - offset, TEXT_WINDOW)
            val window = section.substring(offset, offset + windowLength)
            val layout = StaticLayout.Builder
                .obtain(window, 0, window.length, paint, writer.contentWidth.toInt())
                .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(0f, LINE_SPACING)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .build()

            val available = writer.contentBottom - writer.cursorY
            var lastLine = -1
            for (line in 0 until layout.lineCount) {
                if (layout.getLineBottom(line) <= available) lastLine = line else break
            }
            if (lastLine < 0) {
                if (writer.hasContent) {
                    writer.newPage()
                    continue
                }
                // A single line taller than the page (absurdly large glyphs
                // from corrupt input): draw it anyway rather than loop.
                lastLine = 0
            }

            val canvas = writer.canvas
            canvas.save()
            canvas.clipRect(
                writer.contentLeft, writer.cursorY,
                writer.contentRight, writer.contentBottom,
            )
            canvas.translate(writer.contentLeft, writer.cursorY)
            layout.draw(canvas)
            canvas.restore()
            writer.markContent()
            writer.advance(layout.getLineBottom(lastLine).toFloat())

            val consumed = layout.getLineEnd(lastLine)
            if (consumed <= 0) break
            offset += consumed
            if (offset < section.length) writer.newPage()
        }
    }

    private fun readBounded(input: InputStream, limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) {
                throw DocumentTooLargeException(
                    "Text file is larger than ${limit / (1024 * 1024)} MB",
                )
            }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): String {
        // Byte-order marks are authoritative.
        when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        // UTF-16 without a BOM shows up as many NUL bytes at every other
        // position in Latin text.
        utf16Guess(bytes)?.let { return it }

        return try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            // Arabic text files produced by older Windows software are often
            // Windows-1256. UTF-8 was already ruled out, so this is the most
            // useful fallback.
            runCatching {
                String(bytes, Charset.forName("windows-1256"))
            }.getOrElse { String(bytes, StandardCharsets.ISO_8859_1) }
        }
    }

    private fun utf16Guess(bytes: ByteArray): String? {
        if (bytes.size < 8 || bytes.size % 2 != 0) return null
        var evenZero = 0
        var oddZero = 0
        val sample = min(bytes.size, 4096)
        var i = 0
        while (i + 1 < sample) {
            if (bytes[i].toInt() == 0) evenZero++
            if (bytes[i + 1].toInt() == 0) oddZero++
            i += 2
        }
        val pairs = sample / 2
        return when {
            oddZero > pairs * 0.3 && evenZero < pairs * 0.05 ->
                String(bytes, StandardCharsets.UTF_16LE)
            evenZero > pairs * 0.3 && oddZero < pairs * 0.05 ->
                String(bytes, StandardCharsets.UTF_16BE)
            else -> null
        }
    }
}
