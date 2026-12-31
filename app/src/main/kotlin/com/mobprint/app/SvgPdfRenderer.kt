package com.mobprint.app

import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.caverock.androidsvg.SVG
import dev.jenil.capt.PageGeometry
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

/** Renders a standalone SVG to a single PDF page, scaled to fit. */
object SvgPdfRenderer {
    fun render(input: InputStream, geometry: PageGeometry, output: File): Int {
        val svg = input.use { SVG.getFromInputStream(it) }
        val (pageW, pageH) = PdfFactory.pagePoints(geometry)

        val viewBox = svg.documentViewBox
        var width = svg.documentWidth
        var height = svg.documentHeight
        if (width <= 0f || height <= 0f) {
            if (viewBox != null && viewBox.width() > 0f && viewBox.height() > 0f) {
                width = viewBox.width()
                height = viewBox.height()
            } else {
                width = 300f
                height = 150f
            }
        }

        val margin = 36f
        val availableW = max(1f, pageW - margin * 2)
        val availableH = max(1f, pageH - margin * 2)
        val scale = min(availableW / width, availableH / height)
        val drawW = width * scale
        val drawH = height * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f

        val document = PdfDocument()
        try {
            val page = document.startPage(
                PdfDocument.PageInfo.Builder(pageW, pageH, 1).create(),
            )
            page.canvas.drawColor(Color.WHITE)
            svg.renderToCanvas(
                page.canvas,
                RectF(left, top, left + drawW, top + drawH),
            )
            document.finishPage(page)
            FileOutputStream(output).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return 1
    }
}
