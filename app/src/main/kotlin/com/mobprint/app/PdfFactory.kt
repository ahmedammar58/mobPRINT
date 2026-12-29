package com.mobprint.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import dev.jenil.capt.PageGeometry
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Builds single-page PDFs for things that are not PDFs already:
 * images from the gallery and the built-in test page.
 *
 * Going through a PDF costs one extra rasterisation step, but it means
 * images, test pages and real PDFs all use the exact same 600-dpi
 * rasteriser / dither / HiSCoA pipeline that is already verified.
 */
object PdfFactory {

    /** Page size in PDF points. */
    fun pagePoints(geometry: PageGeometry): Pair<Int, Int> =
        if (geometry.name.equals("Letter", ignoreCase = true)) 612 to 792 else 595 to 842

    /** Converts an image to a one-page PDF, honouring EXIF rotation. */
    fun imageToPdf(context: Context, uri: Uri, geometry: PageGeometry): File {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = resolver.openInputStream(uri)
            ?: throw IllegalArgumentException("cannot open image")
        // decodeStream returns null by design when inJustDecodeBounds is set;
        // the decoded size lands in `bounds`.
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("not a readable image")
        }

        // A phone photo can be 4000px+ wide. 3508px is A4 at 300dpi, already
        // more than the printer's 600dpi mono output needs after dithering.
        var sample = 1
        while (bounds.outWidth / sample > 3508 || bounds.outHeight / sample > 3508) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: throw IllegalArgumentException("cannot decode image")

        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (!matrix.isIdentity) {
            val rotated = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true,
            )
            if (rotated != bitmap) bitmap.recycle()
            bitmap = rotated
        }

        val (pageW, pageH) = pagePoints(geometry)
        val document = PdfDocument()
        val page = document.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val scale = minOf(pageW.toFloat() / bitmap.width, pageH.toFloat() / bitmap.height)
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
        document.finishPage(page)
        bitmap.recycle()

        val file = File(context.cacheDir, "mobprint_image_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    /**
     * The built-in test page. Deliberately contains solid black, thin rules,
     * grey tones and text: it tells you at a glance whether the engine got
     * the whole page, whether dithering works and whether text is legible.
     */
    fun testPagePdf(
        context: Context,
        geometry: PageGeometry,
        heading: String,
        subtitle: String,
        meta: String,
    ): File {
        val (pageW, pageH) = pagePoints(geometry)
        val document = PdfDocument()
        val page = document.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val border = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRect(28f, 28f, pageW - 28f, pageH - 28f, border)

        var y = 74f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        y = drawWrapped(canvas, heading, titlePaint, 48f, y, pageW - 96f) + 10f

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 14f
        }
        y = drawWrapped(canvas, subtitle, bodyPaint, 48f, y, pageW - 96f) + 16f

        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 11f
        }
        canvas.drawText("$meta  ·  $date  ·  600 dpi", 48f, y + 11f, metaPaint)
        y += 38f

        // Thin rules of increasing weight: reveals skipped or doubled lines.
        for (i in 0 until 10) {
            val rule = Paint().apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = 0.3f + i * 0.25f
                isAntiAlias = true
            }
            canvas.drawLine(48f, y, pageW - 48f, y, rule)
            y += 13f
        }
        y += 18f

        // Grey patches: from solid black to white, dithered by the rasteriser.
        val tones = intArrayOf(0, 51, 102, 153, 204, 255)
        var x = 48f
        for (v in tones) {
            val patch = Paint().apply { color = Color.rgb(v, v, v) }
            canvas.drawRect(x, y, x + 42f, y + 42f, patch)
            x += 50f
        }
        y += 70f

        // A solid bar and a text block near the bottom edge.
        val bar = Paint().apply { color = Color.BLACK }
        canvas.drawRect(48f, y, pageW - 48f, y + 18f, bar)
        y += 34f
        val endPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 12f
        }
        drawWrapped(
            canvas,
            "End of test page. If the border is complete and the text is sharp, the page reached the paper intact.",
            endPaint, 48f, y, pageW - 96f,
        )

        document.finishPage(page)
        val file = File(context.cacheDir, "mobprint_test_${System.currentTimeMillis()}.pdf")
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun drawWrapped(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        width: Float,
    ): Float {
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, width.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }
}
