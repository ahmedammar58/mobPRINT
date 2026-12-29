package com.mobprint.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import dev.jenil.capt.BandCompressor
import dev.jenil.capt.CaptLogger
import dev.jenil.capt.PageGeometry
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Runs on a device or emulator, not on the host JVM. It verifies the parts
 * of the print path that the host unit tests cannot touch: PdfDocument
 * generation, PdfRenderer, 600-dpi dithered rasterisation and HiSCoA
 * compression of a real page. The USB transport itself still needs the
 * physical printer.
 */
class PdfPipelineTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun testTestPagePdfAndRasterPipeline() {
        val ctx = context
        // The actual LBP3100-family geometry: 160-line bands, 13 pt margins,
        // 4736 x 6794 printable pixels.
        val geometry = PageGeometry.A4_LBP3010
        val pdf = PdfFactory.testPagePdf(
            ctx,
            geometry,
            "mobPRINT — Test Page",
            "If you can read this, your phone is talking directly to the printer.",
            "Printer: Canon LBP3100",
        )
        assertTrue("test page PDF should not be empty", pdf.length() > 1000)

        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                assertEquals(1, renderer.pageCount)
            } finally {
                renderer.close()
            }
        }

        // Fresh descriptor: the page-count check above owns and closes its own
        // PdfRenderer/PFD pair, just like PrintController does before printing.
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val started = System.currentTimeMillis()
            PdfRasterizer(pfd, geometry, CaptLogger.NONE, ScaleMode.FIT).use { rasterizer ->
                val bands = BandCompressor(geometry).compressPage(rasterizer.sourceFor(0))
                assertEquals(geometry.bandCount, bands.size)
                val total = bands.sumOf { it.size }
                assertTrue("compressed A4 page should not be empty", total > 2000)
                Log.i(
                    TAG,
                    "LBP3010 A4 test page: ${bands.size} bands, $total bytes, " +
                        "${System.currentTimeMillis() - started} ms",
                )
            }
        }
    }

    @Test
    fun testImageToPdf() {
        val ctx = context
        val image = File(ctx.cacheDir, "pipeline-test-image.png")
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paint = Paint().apply { color = Color.BLACK }
        canvas.drawRect(100f, 100f, 500f, 400f, paint)
        FileOutputStream(image).use { out ->
            assertTrue("PNG encode", bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        }
        bitmap.recycle()

        val pdf = PdfFactory.imageToPdf(ctx, Uri.fromFile(image), PageGeometry.LETTER)
        assertTrue("image PDF should not be empty", pdf.length() > 1000)
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val renderer = PdfRenderer(pfd)
            try {
                assertEquals(1, renderer.pageCount)
            } finally {
                renderer.close()
            }
        }
    }

    private companion object { const val TAG = "PdfPipelineTest" }
}
