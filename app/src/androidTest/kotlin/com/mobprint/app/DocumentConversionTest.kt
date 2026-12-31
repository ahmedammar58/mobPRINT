package com.mobprint.app

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.jenil.capt.PageGeometry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device conversion checks for the formats added in 0.4.9. They run
 * against real Android PdfDocument/PdfRenderer/font code, which is where
 * the JVM-side unit tests cannot help.
 */
@RunWith(AndroidJUnit4::class)
class DocumentConversionTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testContext get() = InstrumentationRegistry.getInstrumentation().context

    @Test
    fun textFileIsPaginated() {
        val source = File(context.cacheDir, "fixture.txt")
        val body = buildString {
            repeat(320) {
                append("Line ${it + 1}: ")
                append("mobPRINT text layout ")
                repeat(6) { append("word ") }
                append("\n")
            }
            append("\u000CSecond page after a form feed")
        }
        source.writeText(body)
        val prepared = DocumentPreparer.prepare(
            context, Uri.fromFile(source), DocumentKind.TXT, PageGeometry.A4,
        )
        assertTrue("text PDF should exist", prepared.pdfFile.length() > 1000)
        assertTrue("long text should produce at least two pages", prepared.pageCount >= 2)
        assertEquals(
            prepared.pageCount,
            pdfPageCount(prepared.pdfFile),
        )
    }

    @Test
    fun svgIsRendered() {
        val source = File(context.cacheDir, "fixture.svg")
        source.writeText(
            """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 240">
              <rect width="400" height="240" fill="#fff"/>
              <rect x="20" y="20" width="360" height="200" fill="none" stroke="#000" stroke-width="6"/>
              <circle cx="200" cy="120" r="60" fill="#007AFF"/>
              <path d="M60 200 L340 40" stroke="#000" stroke-width="4"/>
              <text x="200" y="128" font-size="20" text-anchor="middle" fill="#fff">mobPRINT</text>
            </svg>
            """.trimIndent(),
        )
        val prepared = DocumentPreparer.prepare(
            context, Uri.fromFile(source), DocumentKind.SVG, PageGeometry.A4,
        )
        assertEquals(1, prepared.pageCount)
        assertTrue("SVG PDF should be non-trivial", prepared.pdfFile.length() > 1000)
    }

    @Test
    fun pngAndJpegAreRendered() {
        val bitmap = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val png = File(context.cacheDir, "fixture.png")
        FileOutputStream(png).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val jpeg = File(context.cacheDir, "fixture.jpg")
        FileOutputStream(jpeg).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()

        for (file in listOf(png, jpeg)) {
            val prepared = DocumentPreparer.prepare(
                context, Uri.fromFile(file), DocumentKind.IMAGE, PageGeometry.A4,
            )
            assertEquals(1, prepared.pageCount)
            assertTrue("${file.name} PDF should be non-trivial", prepared.pdfFile.length() > 1000)
        }
    }

    @Test
    fun docxWithListsTableAndImageIsRendered() {
        val source = File(context.cacheDir, "fixture.docx")
        testContext.assets.open("sample.docx").use { input ->
            FileOutputStream(source).use { output -> input.copyTo(output) }
        }
        val prepared = DocumentPreparer.prepare(
            context, Uri.fromFile(source), DocumentKind.DOCX, PageGeometry.A4,
        )
        assertTrue("DOCX PDF should exist", prepared.pdfFile.length() > 1000)
        assertTrue("fixture should produce at least one page", prepared.pageCount >= 1)
        assertEquals(prepared.pageCount, pdfPageCount(prepared.pdfFile))
    }

    private fun pdfPageCount(file: File): Int =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                renderer.pageCount
            } finally {
                renderer.close()
            }
        }
}
