package com.mobprint.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.UnderlineSpan
import android.util.Base64
import dev.jenil.capt.PageGeometry
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lays out the small, clean HTML subset produced by Mammoth for DOCX files.
 *
 * This is deliberately not a browser engine. It supports the structures
 * Mammoth emits: headings, paragraphs with inline emphasis, ordered and
 * unordered lists, tables, images, line breaks, preformatted text and rules.
 * Layout is paginated onto the same point-based pages used by the printer.
 */
object HtmlPdfRenderer {

    fun render(html: String, geometry: PageGeometry, output: File): Int {
        val writer = PdfPageWriter(geometry)
        return try {
            val document = Jsoup.parse(html)
            val renderer = Renderer(writer)
            renderer.render(document.body())
            if (writer.pageNumber == 0) writer.newPage()
            writer.writeTo(output)
            writer.pageNumber
        } finally {
            writer.close()
        }
    }
}

private data class BlockStyle(
    val fontSize: Float,
    val bold: Boolean,
    val before: Float,
    val after: Float,
    val lineSpacing: Float,
)

private data class InlineStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val superscript: Boolean = false,
    val subscript: Boolean = false,
)

private class Renderer(private val w: PdfPageWriter) {
    private val blockTags = setOf(
        "p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li", "table",
        "blockquote", "pre", "hr", "div", "section", "article", "header",
        "footer", "main", "aside", "figure", "figcaption",
    )
    private val paragraphBreakTags = setOf(
        "p", "div", "section", "article", "blockquote", "header", "footer",
        "main", "aside", "figure", "figcaption",
    )

    private val bodyStyle = BlockStyle(10.5f, false, 0f, 6f, 1.35f)
    private val cellTextSize = 9.5f
    private val tablePadH = 4f
    private val tablePadV = 4f

    private val headingStyles = mapOf(
        "h1" to BlockStyle(22f, true, 16f, 8f, 1.22f),
        "h2" to BlockStyle(18f, true, 14f, 6f, 1.22f),
        "h3" to BlockStyle(15f, true, 12f, 5f, 1.24f),
        "h4" to BlockStyle(12.5f, true, 10f, 4f, 1.28f),
        "h5" to BlockStyle(11f, true, 8f, 3f, 1.28f),
        "h6" to BlockStyle(10f, true, 6f, 3f, 1.28f),
    )

    fun render(body: Element) {
        renderFlow(body.childNodes(), 0f)
    }

    // ---- block flow --------------------------------------------------------

    private fun renderFlow(nodes: List<Node>, indent: Float) {
        val inlineNodes = ArrayList<Node>()

        fun flushInline() {
            if (inlineNodes.isEmpty()) return
            val images = ArrayList<String>()
            val text = buildInline(inlineNodes, images, InlineStyle(), baseBold = false)
            if (text != null) drawParagraph(text, bodyStyle, indent)
            for (src in images) renderImage(src, indent)
            inlineNodes.clear()
        }

        for (node in nodes) {
            if (node is Element && node.tagName() in blockTags) {
                flushInline()
                renderBlock(node, indent)
            } else {
                inlineNodes.add(node)
            }
        }
        flushInline()
    }

    private fun renderBlock(element: Element, indent: Float) {
        when (element.tagName()) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                val style = headingStyles.getValue(element.tagName())
                renderParagraphElement(element, style, indent)
            }
            "p" -> renderParagraphElement(element, bodyStyle, indent)
            "ul", "ol" -> renderList(element, depth = 0, baseIndent = indent)
            "table" -> renderTable(element, indent)
            "blockquote" -> renderFlow(element.childNodes(), indent + 18f)
            "pre" -> renderPre(element, indent)
            "hr" -> renderRule()
            "img" -> renderImage(element.attr("src"), indent)
            "div", "section", "article", "header", "footer", "main",
            "aside", "figure", "figcaption" -> renderFlow(element.childNodes(), indent)
            "li" -> {
                val list = Element("ul")
                list.appendChild(element.clone())
                renderList(list, depth = 0, baseIndent = indent)
            }
            else -> {
                if (element.children().any { it.tagName() in blockTags }) {
                    renderFlow(element.childNodes(), indent)
                } else {
                    renderParagraphElement(element, bodyStyle, indent)
                }
            }
        }
    }

    private fun renderParagraphElement(
        element: Element,
        style: BlockStyle,
        indent: Float,
        prefix: String? = null,
        prefixX: Float = w.contentLeft + indent,
    ) {
        val images = ArrayList<String>()
        val text = buildInline(element.childNodes(), images, InlineStyle(), style.bold)
        if (text != null) {
            drawParagraph(text, style, indent, prefix, prefixX)
        } else if (prefix != null && images.isNotEmpty()) {
            // Rare: a list item whose only content is an image.
            drawParagraph(prefix, style, indent, null, prefixX)
        }
        for (src in images) renderImage(src, indent)
    }

    private fun renderPre(element: Element, indent: Float) {
        val text = element.wholeText().trim('\n')
        val style = BlockStyle(9.5f, false, 6f, 6f, 1.25f)
        val paint = paragraphPaint(style, monospace = true)
        val builder = SpannableStringBuilder(text)
        drawWithPaint(builder, style, paint, indent)
    }

    private fun renderRule() {
        w.ensureSpace(14f)
        val canvas = w.canvas
        val y = w.cursorY + 5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(160, 160, 160)
            strokeWidth = 0.6f
        }
        canvas.drawLine(w.contentLeft, y, w.contentRight, y, paint)
        w.markContent()
        w.advance(12f)
    }

    // ---- lists -------------------------------------------------------------

    private fun renderList(list: Element, depth: Int, baseIndent: Float) {
        val ordered = list.tagName() == "ol"
        var number = 0
        for (item in list.children().filter { it.tagName() == "li" }) {
            number++
            val marker = if (ordered) "$number." else if (depth == 0) "•" else "◦"
            val markerIndent = baseIndent + depth * 16f
            val bodyIndent = markerIndent + 16f
            renderListItem(
                item = item,
                marker = marker,
                markerIndent = markerIndent,
                bodyIndent = bodyIndent,
                depth = depth,
                baseIndent = baseIndent,
            )
        }
    }

    private fun renderListItem(
        item: Element,
        marker: String,
        markerIndent: Float,
        bodyIndent: Float,
        depth: Int,
        baseIndent: Float,
    ) {
        var markerUsed = false
        val inlineNodes = ArrayList<Node>()

        fun drawText(nodes: List<Node>) {
            val images = ArrayList<String>()
            val text = buildInline(nodes, images, InlineStyle(), baseBold = false)
            if (text != null) {
                drawParagraph(
                    text = text,
                    style = bodyStyle,
                    indent = bodyIndent,
                    prefix = if (!markerUsed) marker else null,
                    prefixX = w.contentLeft + markerIndent,
                )
                markerUsed = true
            }
            for (src in images) renderImage(src, bodyIndent)
        }

        fun flushInline() {
            if (inlineNodes.isEmpty()) return
            drawText(inlineNodes.toList())
            inlineNodes.clear()
        }

        for (node in item.childNodes()) {
            if (node is Element) {
                when {
                    node.tagName() == "ul" || node.tagName() == "ol" -> {
                        flushInline()
                        renderList(node, depth + 1, baseIndent)
                    }
                    node.tagName() == "p" -> {
                        flushInline()
                        drawText(node.childNodes())
                    }
                    node.tagName() in blockTags && node.tagName() != "img" -> {
                        flushInline()
                        if (node.tagName() == "table") {
                            renderTable(node, bodyIndent)
                        } else if (node.tagName() in paragraphBreakTags) {
                            drawText(node.childNodes())
                        } else {
                            renderBlock(node, bodyIndent)
                        }
                    }
                    else -> inlineNodes.add(node)
                }
            } else {
                inlineNodes.add(node)
            }
        }
        flushInline()
    }

    // ---- inline text -------------------------------------------------------

    /**
     * Builds a trimmed, span-carrying run of text. Images are collected into
     * [images] so the caller can lay them out after the paragraph. Returns
     * null for whitespace-only content.
     */
    private fun buildInline(
        nodes: List<Node>,
        images: MutableList<String>,
        style: InlineStyle,
        baseBold: Boolean,
    ): CharSequence? {
        val builder = SpannableStringBuilder()
        appendInline(builder, nodes, images, style, baseBold)
        var start = 0
        var end = builder.length
        while (start < end && builder[start].isWhitespace()) start++
        while (end > start && builder[end - 1].isWhitespace()) end--
        if (start >= end) return null
        if (start == 0 && end == builder.length) return builder
        return SpannableStringBuilder(builder, start, end)
    }

    private fun appendInline(
        builder: SpannableStringBuilder,
        nodes: List<Node>,
        images: MutableList<String>,
        style: InlineStyle,
        baseBold: Boolean,
    ) {
        for (node in nodes) {
            when (node) {
                is TextNode -> appendText(builder, node.wholeText, style, baseBold)
                is Element -> when (val tag = node.tagName()) {
                    "br" -> builder.append('\n')
                    "img" -> {
                        val src = node.attr("src")
                        if (src.isNotEmpty()) images.add(src)
                    }
                    "strong", "b" -> appendInline(
                        builder, node.childNodes(), images, style.copy(bold = true), baseBold,
                    )
                    "em", "i", "cite", "var", "dfn" -> appendInline(
                        builder, node.childNodes(), images, style.copy(italic = true), baseBold,
                    )
                    "u", "ins", "a" -> appendInline(
                        builder, node.childNodes(), images, style.copy(underline = true), baseBold,
                    )
                    "s", "strike", "del" -> appendInline(
                        builder, node.childNodes(), images, style.copy(strike = true), baseBold,
                    )
                    "sup" -> appendInline(
                        builder, node.childNodes(), images,
                        style.copy(superscript = true, subscript = false), baseBold,
                    )
                    "sub" -> appendInline(
                        builder, node.childNodes(), images,
                        style.copy(subscript = true, superscript = false), baseBold,
                    )
                    "code", "kbd", "samp", "tt" -> appendInline(
                        builder, node.childNodes(), images, style, baseBold,
                    )
                    else -> {
                        // Inline elements such as span, small, mark and abbr.
                        appendInline(builder, node.childNodes(), images, style, baseBold)
                    }
                }
            }
        }
    }

    private fun appendText(
        builder: SpannableStringBuilder,
        raw: String,
        style: InlineStyle,
        baseBold: Boolean,
    ) {
        var text = raw.replace(HTML_WHITESPACE, " ")
        if (text.isEmpty()) return
        val at = builder.length
        if (at > 0 && (builder[at - 1] == ' ' || builder[at - 1] == '\n')) {
            text = text.trimStart(' ')
        }
        if (text.isEmpty()) return
        val start = builder.length
        builder.append(text)
        val end = builder.length
        val desiredStyle = (if (baseBold || style.bold) Typeface.BOLD else 0) or
            (if (style.italic) Typeface.ITALIC else 0)
        if (desiredStyle != Typeface.NORMAL) {
            builder.setSpan(FontStyleSpan(desiredStyle), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.underline) {
            builder.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.strike) {
            builder.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (style.superscript) {
            builder.setSpan(SuperscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(RelativeSizeSpan(0.72f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else if (style.subscript) {
            builder.setSpan(SubscriptSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(RelativeSizeSpan(0.72f), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    // ---- paragraphs --------------------------------------------------------

    private fun paragraphPaint(style: BlockStyle, monospace: Boolean = false): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = style.fontSize
            typeface = Typeface.create(
                if (monospace) Typeface.MONOSPACE else Typeface.SANS_SERIF,
                Typeface.NORMAL,
            )
        }

    private fun buildLayout(
        text: CharSequence,
        paint: TextPaint,
        width: Float,
        lineSpacing: Float,
    ): StaticLayout {
        val safeWidth = max(8, width.toInt())
        return StaticLayout.Builder
            .obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .setLineSpacing(0f, lineSpacing)
            .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .build()
    }

    private fun drawParagraph(
        text: CharSequence,
        style: BlockStyle,
        indent: Float,
        prefix: String? = null,
        prefixX: Float = w.contentLeft + indent,
    ) {
        drawWithPaint(text, style, paragraphPaint(style), indent, prefix, prefixX)
    }

    private fun drawWithPaint(
        text: CharSequence,
        style: BlockStyle,
        paint: TextPaint,
        indent: Float,
        prefix: String? = null,
        prefixX: Float = w.contentLeft + indent,
    ) {
        val availableWidth = w.contentWidth - indent
        if (availableWidth < 12f) return
        val layout = buildLayout(text, paint, availableWidth, style.lineSpacing)
        // drawWithPaint can be the first thing a document renders; make sure
        // a page exists before we ask for its canvas.
        w.ensureSpace(1f)
        if (w.hasContent) w.advance(style.before)

        var line = 0
        var firstFragment = true
        while (line < layout.lineCount) {
            val remaining = w.contentBottom - w.cursorY
            var last = line
            if (layout.getLineBottom(line) - layout.getLineTop(line) > remaining + 0.01f) {
                if (w.hasContent) {
                    w.newPage()
                    continue
                }
            } else {
                while (last + 1 < layout.lineCount &&
                    layout.getLineBottom(last + 1) - layout.getLineTop(line) <= remaining + 0.01f
                ) {
                    last++
                }
            }
            val fragmentHeight = layout.getLineBottom(last) - layout.getLineTop(line)
            if (w.hasContent && fragmentHeight > remaining + 0.5f) {
                w.newPage()
                continue
            }

            val top = w.cursorY
            w.markContent()
            val canvas = w.canvas
            val bodyX = w.contentLeft + indent
            if (prefix != null && firstFragment) {
                // Draw the list marker directly in page coordinates. Drawing
                // it inside the translated/clipped text pass can leave it
                // outside the clip on some Skia PDF canvases.
                val baseline = top + layout.getLineBaseline(line) - layout.getLineTop(line)
                canvas.drawText(prefix, prefixX, baseline, paint)
            }
            canvas.save()
            canvas.clipRect(
                // Include the hanging-indent gutter so list markers to the
                // left of the body text are not clipped away.
                w.contentLeft,
                top,
                w.contentRight,
                min(w.contentBottom, top + fragmentHeight + 0.01f),
            )
            canvas.translate(bodyX, top - layout.getLineTop(line))
            layout.draw(canvas)
            canvas.restore()
            w.advance(fragmentHeight.toFloat())
            line = last + 1
            firstFragment = false
            if (line < layout.lineCount) w.newPage()
        }
        w.advance(style.after)
    }

    // ---- images ------------------------------------------------------------

    private fun renderImage(src: String, indent: Float) {
        val bitmap = decodeDataImage(src) ?: return
        try {
            val availableWidth = max(20f, (w.contentWidth - indent) * 0.85f)
            val availableHeight = w.contentHeight * 0.78f
            // A screen-oriented natural size: 96 dpi converted to PDF points.
            val naturalW = bitmap.width * 0.75f
            val naturalH = bitmap.height * 0.75f
            val scale = min(1f, min(availableWidth / naturalW, availableHeight / naturalH))
            val drawW = naturalW * scale
            val drawH = naturalH * scale

            w.ensureSpace(drawH + 6f)
            val top = w.cursorY
            val left = w.contentLeft + indent + (w.contentWidth - indent - drawW) / 2f
            w.canvas.drawBitmap(
                bitmap,
                null,
                RectF(left, top, left + drawW, top + drawH),
                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
            )
            w.markContent()
            w.advance(drawH + 6f)
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeDataImage(src: String): Bitmap? {
        if (!src.startsWith("data:image/")) return null
        val marker = src.indexOf(";base64,")
        if (marker < 0) return null
        val mime = src.substring(5, marker).lowercase()
        if (mime.contains("svg")) return null
        val payload = runCatching {
            Base64.decode(src.substring(marker + 8), Base64.DEFAULT)
        }.getOrNull() ?: return null
        if (payload.isEmpty()) return null

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(payload, 0, payload.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            var sample = 1
            while (bounds.outWidth / sample > MAX_IMAGE_DIM ||
                bounds.outHeight / sample > MAX_IMAGE_DIM
            ) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(payload, 0, payload.size, options)
        }.getOrNull()
    }

    // ---- tables ------------------------------------------------------------

    private fun renderTable(table: Element, indent: Float) {
        val rows = tableRowElements(table)
        if (rows.isEmpty()) return
        val rowCells = rows.map { row ->
            row.children().filter { it.tagName() == "td" || it.tagName() == "th" }
        }
        val columnCount = rowCells.maxOfOrNull { cells ->
            cells.sumOf { colSpan(it) }
        } ?: 0
        if (columnCount <= 0) return

        val widths = columnWidths(rowCells, columnCount, w.contentWidth - indent)
        val xStarts = FloatArray(columnCount + 1)
        for (i in 0 until columnCount) xStarts[i + 1] = xStarts[i] + widths[i]
        val tableLeft = w.contentLeft + indent

        w.ensureSpace(1f)
        if (w.hasContent) w.advance(4f)

        for (cells in rowCells) {
            if (cells.isEmpty()) continue
            val prepared = ArrayList<TableCellLayout>()
            var column = 0
            for (cell in cells) {
                if (column >= columnCount) break
                val span = min(colSpan(cell), columnCount - column)
                val x = tableLeft + xStarts[column]
                val cellWidth = xStarts[column + span] - xStarts[column]
                val header = cell.tagName() == "th"
                val layout = buildCellLayout(cell, cellWidth - tablePadH * 2f, header)
                prepared.add(
                    TableCellLayout(
                        x = x,
                        width = cellWidth,
                        header = header,
                        layout = layout,
                    ),
                )
                column += span
            }
            if (prepared.isEmpty()) continue
            renderTableRow(prepared)
        }
        w.advance(6f)
    }

    private data class TableCellLayout(
        val x: Float,
        val width: Float,
        val header: Boolean,
        val layout: StaticLayout?,
    )

    private fun tableRowElements(table: Element): List<Element> {
        val rows = ArrayList<Element>()
        for (child in table.children()) {
            when (child.tagName()) {
                "tr" -> rows.add(child)
                "tbody", "thead", "tfoot" ->
                    rows.addAll(child.children().filter { it.tagName() == "tr" })
            }
        }
        return rows
    }

    private fun colSpan(cell: Element): Int =
        cell.attr("colspan").toIntOrNull()?.coerceIn(1, 20) ?: 1

    private fun columnWidths(
        rowCells: List<List<Element>>,
        columnCount: Int,
        totalWidth: Float,
    ): FloatArray {
        val hasSpans = rowCells.any { cells -> cells.any { colSpan(it) > 1 } } ||
            rowCells.any { cells -> cells.size != columnCount }
        val weights = FloatArray(columnCount) { 1f }
        if (!hasSpans) {
            val longest = IntArray(columnCount)
            for (cells in rowCells) {
                for (column in cells.indices) {
                    longest[column] = max(longest[column], cells[column].text().trim().length)
                }
            }
            for (column in 0 until columnCount) {
                weights[column] = 0.6f + sqrt(longest[column].coerceAtLeast(4).toFloat())
            }
        }
        val totalWeight = weights.sum().coerceAtLeast(0.001f)
        return FloatArray(columnCount) { totalWidth * weights[it] / totalWeight }
    }

    /** Builds one combined layout for everything inside a table cell. */
    private fun buildCellLayout(cell: Element, width: Float, header: Boolean): StaticLayout? {
        val builder = SpannableStringBuilder()
        val imageSink = ArrayList<String>()
        var hasParagraph = false

        fun addParagraph(text: CharSequence?, prefix: String? = null) {
            if (text == null && prefix == null) return
            if (hasParagraph) builder.append('\n')
            if (prefix != null) builder.append(prefix)
            if (text != null) builder.append(text)
            hasParagraph = true
        }

        fun collect(node: Element) {
            val inlineNodes = ArrayList<Node>()

            fun flushInline() {
                if (inlineNodes.isEmpty()) return
                addParagraph(buildInline(inlineNodes, imageSink, InlineStyle(), header))
                inlineNodes.clear()
            }

            for (child in node.childNodes()) {
                if (child is TextNode) {
                    inlineNodes.add(child)
                    continue
                }
                if (child !is Element) continue
                when (child.tagName()) {
                    "p", "div", "section", "article", "blockquote", "header",
                    "footer", "main", "aside", "figure", "figcaption" -> {
                        flushInline()
                        collect(child)
                    }
                    "h1", "h2", "h3", "h4", "h5", "h6" -> {
                        flushInline()
                        addParagraph(buildInline(child.childNodes(), imageSink, InlineStyle(), true))
                    }
                    "ul", "ol" -> {
                        flushInline()
                        collectCellList(child, header, ::addParagraph)
                    }
                    "table" -> {
                        flushInline()
                        // Nested tables: preserve their text as plain rows.
                        for (row in tableRowElements(child)) {
                            val rowText = row.children()
                                .filter { it.tagName() == "td" || it.tagName() == "th" }
                                .joinToString("  |  ") { it.text().trim() }
                                .trim()
                            if (rowText.isNotEmpty()) addParagraph(rowText)
                        }
                    }
                    "img" -> Unit
                    "br" -> inlineNodes.add(child)
                    else -> inlineNodes.add(child)
                }
            }
            flushInline()
        }

        collect(cell)

        if (builder.isEmpty()) return null
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = cellTextSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        return buildLayout(builder, paint, max(8f, width), 1.25f)
    }

    private fun collectCellList(
        list: Element,
        header: Boolean,
        addParagraph: (CharSequence?, String?) -> Unit,
    ) {
        var count = 0
        for (item in list.children().filter { it.tagName() == "li" }) {
            count++
            val marker = if (list.tagName() == "ol") "$count. " else "• "
            val nestedLists = item.children().filter { it.tagName() == "ul" || it.tagName() == "ol" }
            val contentNodes = item.childNodes().filter { node ->
                !(node is Element && (node.tagName() == "ul" || node.tagName() == "ol" ||
                    node.tagName() == "table" || node.tagName() == "img"))
            }
            val imageSink = ArrayList<String>()
            val text = buildInline(contentNodes, imageSink, InlineStyle(), header)
            if (text != null) addParagraph(text, marker)
            for (nested in nestedLists) collectCellList(nested, header, addParagraph)
        }
    }

    private fun renderTableRow(cells: List<TableCellLayout>) {
        val maxLayoutHeight = cells.maxOfOrNull { it.layout?.height?.toFloat() ?: 0f } ?: 0f
        val fullHeight = maxLayoutHeight + tablePadV * 2f

        if (fullHeight <= w.contentHeight) {
            if (w.hasContent && w.cursorY + fullHeight > w.contentBottom) w.newPage()
            val top = w.cursorY
            w.markContent()
            for (cell in cells) {
                drawCellFragment(
                    cell = cell,
                    top = top,
                    fragmentHeight = fullHeight,
                    startLine = 0,
                    endLine = (cell.layout?.lineCount ?: 0) - 1,
                )
            }
            w.advance(fullHeight)
            return
        }

        // A row taller than a page: split it across pages line by line.
        if (w.hasContent) w.newPage()
        val nextLine = IntArray(cells.size)
        while (cells.indices.any { index ->
                val layout = cells[index].layout
                layout != null && nextLine[index] < layout.lineCount
            }
        ) {
            w.ensureSpace(1f)
            val available = w.contentBottom - w.cursorY - tablePadV * 2f
            if (available <= 0f && w.hasContent) {
                w.newPage()
                continue
            }
            val fragmentEnd = IntArray(cells.size) { -1 }
            var anyLine = false
            for (index in cells.indices) {
                val layout = cells[index].layout ?: continue
                val start = nextLine[index]
                if (start >= layout.lineCount) continue
                var last = start - 1
                if (layout.getLineBottom(start) - layout.getLineTop(start) <= available + 0.01f) {
                    last = start
                    while (last + 1 < layout.lineCount &&
                        layout.getLineBottom(last + 1) - layout.getLineTop(start) <= available + 0.01f
                    ) {
                        last++
                    }
                }
                fragmentEnd[index] = last
                if (last >= start) anyLine = true
            }
            if (!anyLine) {
                if (w.hasContent) {
                    w.newPage()
                    continue
                }
                // Fresh page and still nothing fits (e.g. a pathologically
                // tall line): draw one line per cell to guarantee progress.
                for (index in cells.indices) {
                    val layout = cells[index].layout ?: continue
                    val start = nextLine[index]
                    if (start < layout.lineCount) {
                        fragmentEnd[index] = start
                        anyLine = true
                    }
                }
            }
            if (!anyLine) break

            var usedHeight = 0f
            for (index in cells.indices) {
                val layout = cells[index].layout ?: continue
                val start = nextLine[index]
                val end = fragmentEnd[index]
                if (end >= start) {
                    usedHeight = max(
                        usedHeight,
                        (layout.getLineBottom(end) - layout.getLineTop(start)).toFloat(),
                    )
                }
            }
            val fragmentHeight = usedHeight + tablePadV * 2f
            val top = w.cursorY
            w.markContent()
            for (index in cells.indices) {
                drawCellFragment(
                    cell = cells[index],
                    top = top,
                    fragmentHeight = fragmentHeight,
                    startLine = nextLine[index],
                    endLine = fragmentEnd[index],
                )
            }
            w.advance(fragmentHeight)
            for (index in cells.indices) {
                if (fragmentEnd[index] >= nextLine[index]) nextLine[index] = fragmentEnd[index] + 1
            }
        }
    }

    private fun drawCellFragment(
        cell: TableCellLayout,
        top: Float,
        fragmentHeight: Float,
        startLine: Int,
        endLine: Int,
    ) {
        val canvas = w.canvas
        if (cell.header) {
            canvas.drawRect(
                cell.x, top, cell.x + cell.width, top + fragmentHeight,
                Paint().apply { color = Color.rgb(242, 242, 247) },
            )
        }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(150, 150, 155)
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }
        canvas.drawRect(cell.x, top, cell.x + cell.width, top + fragmentHeight, border)

        val layout = cell.layout ?: return
        if (endLine < startLine) return
        val left = cell.x + tablePadH
        val clipTop = top + tablePadV
        val clipBottom = min(w.contentBottom, top + fragmentHeight - tablePadV + 0.01f)
        canvas.save()
        canvas.clipRect(left, clipTop, cell.x + cell.width - tablePadH, clipBottom)
        canvas.translate(left, top + tablePadV - layout.getLineTop(startLine))
        layout.draw(canvas)
        canvas.restore()
    }

    // ---- statistics --------------------------------------------------------

    private companion object {
        const val MAX_IMAGE_DIM = 2200
        val HTML_WHITESPACE = Regex("[ \\t\\n\\r\\f\\u000B]+")
    }
}

/** Sets bold/italic independently of the base paint's typeface. */
private class FontStyleSpan(private val style: Int) : CharacterStyle() {
    override fun updateDrawState(tp: TextPaint) {
        tp.typeface = Typeface.create(Typeface.SANS_SERIF, style)
    }
}
