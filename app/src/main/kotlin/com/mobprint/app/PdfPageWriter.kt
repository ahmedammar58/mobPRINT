package com.mobprint.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import dev.jenil.capt.PageGeometry
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream

/**
 * Small pagination helper shared by the PDF generators for TXT and DOCX.
 *
 * PdfDocument pages are created in points and the canvas therefore uses
 * printer-independent points as its unit. The renderers use the same unit
 * for text sizes, margins and spacing.
 */
class PdfPageWriter(val geometry: PageGeometry) : Closeable {
    private val document = PdfDocument()
    private var currentPage: PdfDocument.Page? = null
    private var closed = false

    val pageWidth: Float
    val pageHeight: Float

    val marginLeft = 48f
    val marginRight = 48f
    val marginTop = 54f
    val marginBottom = 58f

    val contentLeft: Float get() = marginLeft
    val contentTop: Float get() = marginTop
    val contentRight: Float get() = pageWidth - marginRight
    val contentBottom: Float get() = pageHeight - marginBottom
    val contentWidth: Float get() = contentRight - contentLeft
    val contentHeight: Float get() = contentBottom - contentTop

    /** 1-based page counter; 0 before the first page starts. */
    var pageNumber: Int = 0
        private set

    /** True once anything has been drawn on the current page. */
    var hasContent: Boolean = false
        private set

    /** Top of the next line of content. */
    var cursorY: Float = contentTop
        private set

    val canvas: Canvas
        get() = currentPage?.canvas ?: throw IllegalStateException("no page started")

    private val pageNumberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(102, 102, 102)
        textSize = 8.5f
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    }

    init {
        val (w, h) = PdfFactory.pagePoints(geometry)
        pageWidth = w.toFloat()
        pageHeight = h.toFloat()
    }

    /** Finishes the current page (if any) and starts a fresh one. */
    fun newPage() {
        check(!closed) { "writer is closed" }
        finishPage()
        pageNumber++
        val info = PdfDocument.PageInfo.Builder(pageWidth.toInt(), pageHeight.toInt(), pageNumber).create()
        val page = document.startPage(info)
        currentPage = page
        page.canvas.drawColor(Color.WHITE)
        hasContent = false
        cursorY = contentTop
    }

    /** Makes sure the current page has at least [height] points left. */
    fun ensureSpace(height: Float) {
        if (currentPage == null) {
            newPage()
            return
        }
        if (hasContent && cursorY + height > contentBottom) newPage()
    }

    fun advance(delta: Float) {
        cursorY += delta
    }

    fun markContent() {
        hasContent = true
    }

    /** Reserves vertical space for a block and returns its top position. */
    fun take(height: Float): Float {
        ensureSpace(height)
        markContent()
        val top = cursorY
        cursorY += height
        return top
    }

    private fun finishPage() {
        val page = currentPage ?: return
        if (pageNumber > 0) {
            page.canvas.drawText(
                pageNumber.toString(),
                pageWidth / 2f,
                pageHeight - 24f,
                pageNumberPaint,
            )
        }
        document.finishPage(page)
        currentPage = null
    }

    /** Finishes the document, writes it to [file] and closes it. */
    fun writeTo(file: File) {
        check(!closed) { "writer is closed" }
        if (pageNumber == 0 && currentPage == null) newPage()
        finishPage()
        FileOutputStream(file).use { document.writeTo(it) }
        document.close()
        closed = true
    }

    override fun close() {
        if (!closed) {
            runCatching { finishPage() }
            runCatching { document.close() }
            closed = true
        }
    }
}
