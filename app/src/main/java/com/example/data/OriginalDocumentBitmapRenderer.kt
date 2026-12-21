package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

object OriginalDocumentBitmapRenderer {

    private const val DEFAULT_DARK_TEXT = 0xFF1F2429.toInt()
    private const val DEFAULT_MUTED_TEXT = 0xFF646B73.toInt()
    private const val DEFAULT_TABLE_BORDER = 0xFFC5CCD4.toInt()
    private const val TXT_GUTTER_BG = 0xFFF7F8FA.toInt()
    private const val TXT_GUTTER_BORDER = 0xFFE3E7EC.toInt()
    private const val TXT_LINE_NUMBER_COLOR = 0xFF8A94A0.toInt()

    fun renderPage(
        doc: OriginalVisualDocument,
        pageIndex: Int,
        targetWidthPx: Int
    ): Bitmap? {
        if (pageIndex < 0 || pageIndex >= doc.visualPageCount) return null
        val safeWidth = targetWidthPx.coerceIn(360, 2200)
        val safeHeight = (safeWidth.toFloat() / doc.aspectRatio.coerceAtLeast(0.35f))
            .roundToInt()
            .coerceIn(200, 4096)

        val bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
        when (doc) {
            is OriginalVisualDocument.PptxDocument -> {
                val slide = doc.slides.getOrNull(pageIndex) ?: return bitmap
                bitmap.eraseColor(slide.backgroundColorArgb)
                drawPptxSlide(Canvas(bitmap), doc, slide, safeWidth, safeHeight)
            }
            is OriginalVisualDocument.DocxDocument -> {
                val page = doc.pages.getOrNull(pageIndex) ?: return bitmap
                bitmap.eraseColor(Color.WHITE)
                drawDocxPage(Canvas(bitmap), doc, page, safeWidth, safeHeight)
            }
            is OriginalVisualDocument.TxtDocument -> {
                val page = doc.pages.getOrNull(pageIndex) ?: return bitmap
                bitmap.eraseColor(Color.WHITE)
                drawTxtPage(Canvas(bitmap), doc, page, safeWidth, safeHeight)
            }
        }
        return bitmap
    }

    fun measureDocxBlockHeightPt(
        block: OriginalVisualDocument.DocxPageBlock,
        contentWidthPt: Float
    ): Float {
        return when (block) {
            is OriginalVisualDocument.DocxPageBlock.Paragraph -> {
                val para = block.paragraph
                val indent = para.leftIndentPt.coerceIn(0f, contentWidthPt * 0.65f)
                val availWidth = (contentWidthPt - indent).coerceAtLeast(60f)
                val layout = buildParagraphLayout(
                    para = para,
                    widthPx = ceil(availWidth).roundToInt().coerceAtLeast(16),
                    pxPerPt = 1f,
                    defaultColorArgb = DEFAULT_DARK_TEXT
                )
                para.spaceBeforePt + layout.height.toFloat() + para.spaceAfterPt
            }
            is OriginalVisualDocument.DocxPageBlock.Image -> {
                val aspect = block.widthPt / block.heightPt.coerceAtLeast(1f)
                val fittedW = block.widthPt.coerceIn(24f, contentWidthPt)
                val fittedH = (fittedW / aspect.coerceAtLeast(0.1f)).coerceAtLeast(24f)
                fittedH + block.spaceAfterPt
            }
            is OriginalVisualDocument.DocxPageBlock.Table -> {
                measureTableHeightPt(
                    colWidthRatios = block.colWidthRatios,
                    rows = block.rows,
                    tableWidthPx = contentWidthPt,
                    pxPerPt = 1f
                ) + block.spaceAfterPt
            }
        }
    }

    private fun drawPptxSlide(
        canvas: Canvas,
        deck: OriginalVisualDocument.PptxDocument,
        slide: OriginalVisualDocument.PptxSlide,
        widthPx: Int,
        heightPx: Int
    ) {
        canvas.drawColor(slide.backgroundColorArgb)
        canvas.drawRect(
            0f,
            0f,
            widthPx.toFloat(),
            heightPx.toFloat(),
            Paint().apply {
                style = Paint.Style.FILL
                color = slide.backgroundColorArgb
            }
        )
        slide.backgroundImageBytes?.let { bgBytes ->
            decodeScaledBitmap(bgBytes, widthPx, heightPx)?.let { bgBmp ->
                canvas.drawBitmap(bgBmp, null, Rect(0, 0, widthPx, heightPx), Paint(Paint.FILTER_BITMAP_FLAG))
                bgBmp.recycle()
            }
        }

        val pxPerPt = widthPx.toFloat() / deck.slideWidthPt.coerceAtLeast(1f)

        slide.elements.forEach { element ->
            when (element) {
                is OriginalVisualDocument.PptxElement.ImageBox -> {
                    val dst = RectF(
                        element.leftNorm * widthPx,
                        element.topNorm * heightPx,
                        (element.leftNorm + element.widthNorm) * widthPx,
                        (element.topNorm + element.heightNorm) * heightPx
                    )
                    if (dst.width() >= 2f && dst.height() >= 2f) {
                        decodeScaledBitmap(
                            element.imageBytes,
                            dst.width().roundToInt().coerceAtLeast(32),
                            dst.height().roundToInt().coerceAtLeast(32)
                        )?.let { bmp ->
                            drawBitmapFitCenter(canvas, bmp, dst)
                            bmp.recycle()
                        }
                        element.borderColorArgb?.let { borderCol ->
                            if (element.borderWidthPt > 0f) {
                                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    style = Paint.Style.STROKE
                                    color = borderCol
                                    strokeWidth = (element.borderWidthPt * pxPerPt).coerceAtLeast(1f)
                                }
                                canvas.drawRect(dst, strokePaint)
                            }
                        }
                    }
                }

                is OriginalVisualDocument.PptxElement.TextShape -> {
                    val box = RectF(
                        element.leftNorm * widthPx,
                        element.topNorm * heightPx,
                        (element.leftNorm + element.widthNorm) * widthPx,
                        (element.topNorm + element.heightNorm) * heightPx
                    )
                    if (box.width() < 2f || box.height() < 2f) return@forEach

                    val radiusPx = if (element.isRoundRect) minOf(box.width(), box.height()) * 0.14f else 0f
                    element.fillColorArgb?.let { fillCol ->
                        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style = Paint.Style.FILL
                            color = fillCol
                        }
                        if (radiusPx > 0f) {
                            canvas.drawRoundRect(box, radiusPx, radiusPx, fillPaint)
                        } else {
                            canvas.drawRect(box, fillPaint)
                        }
                    }
                    element.borderColorArgb?.let { borderCol ->
                        if (element.borderWidthPt > 0f) {
                            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                style = Paint.Style.STROKE
                                color = borderCol
                                strokeWidth = (element.borderWidthPt * pxPerPt).coerceAtLeast(1f)
                            }
                            if (radiusPx > 0f) {
                                canvas.drawRoundRect(box, radiusPx, radiusPx, strokePaint)
                            } else {
                                canvas.drawRect(box, strokePaint)
                            }
                        }
                    }

                    if (element.paragraphs.isEmpty()) return@forEach

                    val padL = element.marginLeftPt * pxPerPt
                    val padT = element.marginTopPt * pxPerPt
                    val padR = element.marginRightPt * pxPerPt
                    val padB = element.marginBottomPt * pxPerPt
                    val innerWidthPx = (box.width() - padL - padR).roundToInt().coerceAtLeast(12)
                    val innerHeightPx = (box.height() - padT - padB).coerceAtLeast(8f)

                    val defaultTextCol = if (isDarkColor(element.fillColorArgb ?: slide.backgroundColorArgb)) {
                        Color.WHITE
                    } else {
                        DEFAULT_DARK_TEXT
                    }

                    val measuredLayouts = element.paragraphs.map { para ->
                        val indentPx = para.leftIndentPt * pxPerPt
                        val availW = (innerWidthPx - indentPx.roundToInt()).coerceAtLeast(12)
                        val layout = buildParagraphLayout(
                            para = para,
                            widthPx = availW,
                            pxPerPt = pxPerPt,
                            defaultColorArgb = defaultTextCol
                        )
                        Triple(para, layout, indentPx)
                    }

                    val totalTextHeight = measuredLayouts.sumOf { (para, layout, _) ->
                        ((para.spaceBeforePt + para.spaceAfterPt) * pxPerPt + layout.height).toDouble()
                    }.toFloat()

                    var curY = when (element.verticalAnchor) {
                        OriginalVerticalAnchor.TOP -> box.top + padT
                        OriginalVerticalAnchor.CENTER ->
                            box.top + padT + ((innerHeightPx - totalTextHeight).coerceAtLeast(0f) / 2f)
                        OriginalVerticalAnchor.BOTTOM ->
                            box.top + padT + (innerHeightPx - totalTextHeight).coerceAtLeast(0f)
                    }

                    canvas.save()
                    canvas.clipRect(box.left + 1f, box.top + 1f, box.right - 1f, box.bottom - 1f)
                    measuredLayouts.forEach { (para, layout, indentPx) ->
                        curY += para.spaceBeforePt * pxPerPt
                        drawParagraphLayout(
                            canvas = canvas,
                            para = para,
                            layout = layout,
                            x = box.left + padL + indentPx,
                            y = curY,
                            widthPx = (innerWidthPx - indentPx).coerceAtLeast(12f),
                            pxPerPt = pxPerPt,
                            defaultColorArgb = defaultTextCol
                        )
                        curY += layout.height + para.spaceAfterPt * pxPerPt
                    }
                    canvas.restore()
                }

                is OriginalVisualDocument.PptxElement.TableBox -> {
                    val box = RectF(
                        element.leftNorm * widthPx,
                        element.topNorm * heightPx,
                        (element.leftNorm + element.widthNorm) * widthPx,
                        (element.topNorm + element.heightNorm) * heightPx
                    )
                    if (box.width() >= 8f && box.height() >= 8f) {
                        canvas.save()
                        canvas.clipRect(box)
                        drawTable(
                            canvas = canvas,
                            colWidthRatios = element.colWidthRatios,
                            rows = element.rows,
                            startX = box.left,
                            startY = box.top,
                            tableWidthPx = box.width(),
                            pxPerPt = pxPerPt,
                            defaultColorArgb = DEFAULT_DARK_TEXT
                        )
                        canvas.restore()
                    }
                }
            }
        }
    }

    private fun drawDocxPage(
        canvas: Canvas,
        doc: OriginalVisualDocument.DocxDocument,
        page: OriginalVisualDocument.DocxVisualPage,
        widthPx: Int,
        heightPx: Int
    ) {
        canvas.drawColor(Color.WHITE)
        canvas.drawRect(
            0f,
            0f,
            widthPx.toFloat(),
            heightPx.toFloat(),
            Paint().apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
        )
        val pxPerPt = widthPx.toFloat() / doc.pageWidthPt.coerceAtLeast(1f)
        val leftPx = doc.marginLeftPt * pxPerPt
        val rightPx = doc.marginRightPt * pxPerPt
        val topPx = doc.marginTopPt * pxPerPt
        val bottomPx = doc.marginBottomPt * pxPerPt
        val contentWidthPx = (widthPx - leftPx - rightPx).coerceAtLeast(48f)
        val contentWidthPt = (doc.pageWidthPt - doc.marginLeftPt - doc.marginRightPt).coerceAtLeast(48f)

        var curY = topPx
        val maxY = heightPx - bottomPx * 0.4f

        canvas.save()
        canvas.clipRect(0f, 0f, widthPx.toFloat(), maxY.coerceAtLeast(topPx + 40f))

        page.blocks.forEach { block ->
            when (block) {
                is OriginalVisualDocument.DocxPageBlock.Paragraph -> {
                    val para = block.paragraph
                    val indentPx = (para.leftIndentPt * pxPerPt).coerceIn(0f, contentWidthPx * 0.65f)
                    val availW = (contentWidthPx - indentPx).roundToInt().coerceAtLeast(16)
                    val layout = buildParagraphLayout(
                        para = para,
                        widthPx = availW,
                        pxPerPt = pxPerPt,
                        defaultColorArgb = DEFAULT_DARK_TEXT
                    )
                    curY += para.spaceBeforePt * pxPerPt
                    drawParagraphLayout(
                        canvas = canvas,
                        para = para,
                        layout = layout,
                        x = leftPx + indentPx,
                        y = curY,
                        widthPx = availW.toFloat(),
                        pxPerPt = pxPerPt,
                        defaultColorArgb = DEFAULT_DARK_TEXT
                    )
                    curY += layout.height + para.spaceAfterPt * pxPerPt
                }

                is OriginalVisualDocument.DocxPageBlock.Image -> {
                    val aspect = block.widthPt / block.heightPt.coerceAtLeast(1f)
                    val fittedWPt = block.widthPt.coerceIn(24f, contentWidthPt)
                    val fittedHPt = (fittedWPt / aspect.coerceAtLeast(0.1f)).coerceAtLeast(24f)
                    val imgWPx = fittedWPt * pxPerPt
                    val imgHPx = fittedHPt * pxPerPt
                    val imgLeft = when (block.align) {
                        OriginalTextAlign.CENTER -> leftPx + (contentWidthPx - imgWPx).coerceAtLeast(0f) / 2f
                        OriginalTextAlign.END -> leftPx + (contentWidthPx - imgWPx).coerceAtLeast(0f)
                        else -> leftPx
                    }
                    val dst = RectF(imgLeft, curY, imgLeft + imgWPx, curY + imgHPx)
                    decodeScaledBitmap(
                        block.imageBytes,
                        imgWPx.roundToInt().coerceAtLeast(32),
                        imgHPx.roundToInt().coerceAtLeast(32)
                    )?.let { bmp ->
                        drawBitmapFitCenter(canvas, bmp, dst)
                        bmp.recycle()
                    }
                    curY += imgHPx + block.spaceAfterPt * pxPerPt
                }

                is OriginalVisualDocument.DocxPageBlock.Table -> {
                    val tableH = drawTable(
                        canvas = canvas,
                        colWidthRatios = block.colWidthRatios,
                        rows = block.rows,
                        startX = leftPx,
                        startY = curY,
                        tableWidthPx = contentWidthPx,
                        pxPerPt = pxPerPt,
                        defaultColorArgb = DEFAULT_DARK_TEXT
                    )
                    curY += tableH + block.spaceAfterPt * pxPerPt
                }
            }
        }
        canvas.restore()

        // Subtle footer page number matching Word print layout
        if (doc.pages.size > 1) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = DEFAULT_MUTED_TEXT
                textSize = (8.5f * pxPerPt).coerceAtLeast(9f)
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.SANS_SERIF
            }
            canvas.drawText(
                "${page.pageNumber} / ${doc.pages.size}",
                widthPx - rightPx * 0.85f,
                heightPx - (bottomPx * 0.42f).coerceAtLeast(10f * pxPerPt),
                footerPaint
            )
        }
    }

    private fun drawTxtPage(
        canvas: Canvas,
        doc: OriginalVisualDocument.TxtDocument,
        page: OriginalVisualDocument.TxtVisualPage,
        widthPx: Int,
        heightPx: Int
    ) {
        canvas.drawColor(Color.WHITE)
        canvas.drawRect(
            0f,
            0f,
            widthPx.toFloat(),
            heightPx.toFloat(),
            Paint().apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
        )
        val pxPerPt = widthPx.toFloat() / doc.pageWidthPt.coerceAtLeast(1f)
        val fontSizePx = (doc.fontSizePt * pxPerPt).coerceAtLeast(8f)
        val lineStepPx = fontSizePx * 1.42f

        val gutterWidthPx = ((doc.maxLineNumberDigits.coerceAtLeast(2) + 1.8f) * fontSizePx * 0.65f)
            .coerceAtLeast(28f * pxPerPt)
        val gutterPaint = Paint().apply {
            style = Paint.Style.FILL
            color = TXT_GUTTER_BG
        }
        canvas.drawRect(0f, 0f, gutterWidthPx, heightPx.toFloat(), gutterPaint)

        val borderPaint = Paint().apply {
            style = Paint.Style.STROKE
            color = TXT_GUTTER_BORDER
            strokeWidth = (0.8f * pxPerPt).coerceAtLeast(1f)
        }
        canvas.drawLine(gutterWidthPx, 0f, gutterWidthPx, heightPx.toFloat(), borderPaint)

        val lineNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TXT_LINE_NUMBER_COLOR
            textSize = fontSizePx * 0.86f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.MONOSPACE
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = DEFAULT_DARK_TEXT
            textSize = fontSizePx
            typeface = Typeface.MONOSPACE
        }

        val topMarginPx = 28f * pxPerPt
        val textStartX = gutterWidthPx + 12f * pxPerPt
        val maxTextRightX = widthPx - 16f * pxPerPt

        canvas.save()
        canvas.clipRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        page.lines.forEachIndexed { idx, lineText ->
            val baselineY = topMarginPx + (idx + 1) * lineStepPx
            if (baselineY > heightPx - 14f * pxPerPt) return@forEachIndexed
            val lineNum = page.lineNumbers.getOrNull(idx)
            if (lineNum != null) {
                canvas.drawText(
                    lineNum.toString(),
                    gutterWidthPx - 6f * pxPerPt,
                    baselineY,
                    lineNumPaint
                )
            }
            if (lineText.isNotEmpty()) {
                canvas.save()
                canvas.clipRect(textStartX, baselineY - lineStepPx, maxTextRightX, baselineY + fontSizePx * 0.35f)
                canvas.drawText(lineText, textStartX, baselineY, textPaint)
                canvas.restore()
            }
        }
        canvas.restore()

        if (doc.pages.size > 1) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TXT_LINE_NUMBER_COLOR
                textSize = (8.5f * pxPerPt).coerceAtLeast(9f)
                textAlign = Paint.Align.RIGHT
                typeface = Typeface.MONOSPACE
            }
            canvas.drawText(
                "${page.pageNumber} / ${doc.pages.size}",
                widthPx - 18f * pxPerPt,
                heightPx - 12f * pxPerPt,
                footerPaint
            )
        }
    }

    private fun buildParagraphLayout(
        para: OriginalStyledParagraph,
        widthPx: Int,
        pxPerPt: Float,
        defaultColorArgb: Int
    ): StaticLayout {
        val builder = SpannableStringBuilder()
        if (para.bulletPrefix.isNotBlank()) {
            val firstRun = para.runs.firstOrNull()
            val prefixStart = builder.length
            builder.append(para.bulletPrefix)
            builder.append(" ")
            val sizePx = ((firstRun?.fontSizePt ?: 11f) * pxPerPt).roundToInt().coerceAtLeast(4)
            builder.setSpan(AbsoluteSizeSpan(sizePx, false), prefixStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            builder.setSpan(
                ForegroundColorSpan(firstRun?.colorArgb ?: defaultColorArgb),
                prefixStart,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            if (firstRun?.bold == true) {
                builder.setSpan(StyleSpan(Typeface.BOLD), prefixStart, builder.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        if (para.runs.isEmpty()) {
            builder.append(" ")
        } else {
            para.runs.forEach { run ->
                if (run.text.isEmpty()) return@forEach
                val start = builder.length
                builder.append(run.text)
                val end = builder.length
                val sizePx = (run.fontSizePt * pxPerPt).roundToInt().coerceAtLeast(4)
                builder.setSpan(AbsoluteSizeSpan(sizePx, false), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                builder.setSpan(
                    ForegroundColorSpan(run.colorArgb ?: defaultColorArgb),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
                val style = when {
                    run.bold && run.italic -> Typeface.BOLD_ITALIC
                    run.bold -> Typeface.BOLD
                    run.italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                }
                if (style != Typeface.NORMAL) {
                    builder.setSpan(StyleSpan(style), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (run.underline) {
                    builder.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                if (run.strike) {
                    builder.setSpan(StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                run.highlightColorArgb?.let { bg ->
                    builder.setSpan(BackgroundColorSpan(bg), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val familyName = when (run.fontFamily) {
                    OriginalFontStyle.SANS -> "sans-serif"
                    OriginalFontStyle.SERIF -> "serif"
                    OriginalFontStyle.MONO -> "monospace"
                }
                builder.setSpan(TypefaceSpan(familyName), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = defaultColorArgb
            textSize = 11f * pxPerPt
            typeface = Typeface.SANS_SERIF
        }

        val align = when (para.align) {
            OriginalTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            OriginalTextAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }

        return StaticLayout.Builder.obtain(builder, 0, builder.length, textPaint, widthPx.coerceAtLeast(8))
            .setAlignment(align)
            .setLineSpacing(0f, para.lineSpacingMultiplier.coerceIn(1.0f, 1.8f))
            .setIncludePad(false)
            .apply {
                if (para.align == OriginalTextAlign.JUSTIFY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
                }
            }
            .build()
    }

    private fun drawParagraphLayout(
        canvas: Canvas,
        para: OriginalStyledParagraph,
        layout: StaticLayout,
        x: Float,
        y: Float,
        widthPx: Float,
        pxPerPt: Float,
        defaultColorArgb: Int
    ) {
        para.shadingColorArgb?.let { shadeCol ->
            val shadePaint = Paint().apply {
                style = Paint.Style.FILL
                color = shadeCol
            }
            val pad = 2f * pxPerPt
            canvas.drawRect(x - pad, y - pad, x + widthPx + pad, y + layout.height + pad, shadePaint)
        }

        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()

        para.bottomBorderColorArgb?.let { borderCol ->
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = borderCol
                strokeWidth = (1f * pxPerPt).coerceAtLeast(1f)
            }
            val lineY = y + layout.height + 2.5f * pxPerPt
            canvas.drawLine(x, lineY, x + widthPx, lineY, borderPaint)
        }
    }

    private fun measureTableHeightPt(
        colWidthRatios: List<Float>,
        rows: List<OriginalTableRow>,
        tableWidthPx: Float,
        pxPerPt: Float
    ): Float {
        if (rows.isEmpty()) return 0f
        val colCount = max(colWidthRatios.size, rows.maxOfOrNull { it.cells.size } ?: 1).coerceAtLeast(1)
        val ratios = normalizeColumnRatios(colWidthRatios, colCount)
        val padPx = 5f * pxPerPt
        var totalHeight = 0f

        rows.forEach { row ->
            var rowMaxH = 16f * pxPerPt
            for (c in 0 until colCount) {
                val cell = row.cells.getOrNull(c) ?: continue
                val cellWidth = (tableWidthPx * ratios[c] - padPx * 2f).roundToInt().coerceAtLeast(14)
                var cellContentH = padPx * 2f
                cell.paragraphs.forEach { para ->
                    val layout = buildParagraphLayout(para, cellWidth, pxPerPt, DEFAULT_DARK_TEXT)
                    cellContentH += para.spaceBeforePt * pxPerPt + layout.height + para.spaceAfterPt * pxPerPt
                }
                if (cellContentH > rowMaxH) rowMaxH = cellContentH
            }
            totalHeight += rowMaxH
        }
        return totalHeight
    }

    private fun drawTable(
        canvas: Canvas,
        colWidthRatios: List<Float>,
        rows: List<OriginalTableRow>,
        startX: Float,
        startY: Float,
        tableWidthPx: Float,
        pxPerPt: Float,
        defaultColorArgb: Int
    ): Float {
        if (rows.isEmpty()) return 0f
        val colCount = max(colWidthRatios.size, rows.maxOfOrNull { it.cells.size } ?: 1).coerceAtLeast(1)
        val ratios = normalizeColumnRatios(colWidthRatios, colCount)
        val padPx = 5f * pxPerPt
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (0.75f * pxPerPt).coerceAtLeast(1f)
        }
        val fillPaint = Paint().apply { style = Paint.Style.FILL }

        var curY = startY
        rows.forEach { row ->
            val measuredCells = (0 until colCount).map { c ->
                val cell = row.cells.getOrNull(c)
                val colW = tableWidthPx * ratios[c]
                val innerW = (colW - padPx * 2f).roundToInt().coerceAtLeast(14)
                val layouts = cell?.paragraphs?.map { para ->
                    para to buildParagraphLayout(para, innerW, pxPerPt, defaultColorArgb)
                }.orEmpty()
                var h = padPx * 2f
                layouts.forEach { (p, l) ->
                    h += p.spaceBeforePt * pxPerPt + l.height + p.spaceAfterPt * pxPerPt
                }
                Triple(cell, colW, layouts) to h
            }
            val rowH = measuredCells.maxOfOrNull { it.second }?.coerceAtLeast(18f * pxPerPt) ?: (18f * pxPerPt)

            var curX = startX
            measuredCells.forEach { (triple, _) ->
                val (cell, colW, layouts) = triple
                val cellRect = RectF(curX, curY, curX + colW, curY + rowH)
                cell?.fillColorArgb?.let { bg ->
                    fillPaint.color = bg
                    canvas.drawRect(cellRect, fillPaint)
                }
                strokePaint.color = cell?.borderColorArgb ?: DEFAULT_TABLE_BORDER
                canvas.drawRect(cellRect, strokePaint)

                var textY = curY + padPx
                canvas.save()
                canvas.clipRect(cellRect.left + 1f, cellRect.top + 1f, cellRect.right - 1f, cellRect.bottom - 1f)
                layouts.forEach { (para, layout) ->
                    textY += para.spaceBeforePt * pxPerPt
                    drawParagraphLayout(
                        canvas = canvas,
                        para = para,
                        layout = layout,
                        x = curX + padPx,
                        y = textY,
                        widthPx = (colW - padPx * 2f).coerceAtLeast(12f),
                        pxPerPt = pxPerPt,
                        defaultColorArgb = defaultColorArgb
                    )
                    textY += layout.height + para.spaceAfterPt * pxPerPt
                }
                canvas.restore()
                curX += colW
            }
            curY += rowH
        }
        return curY - startY
    }

    private fun normalizeColumnRatios(ratios: List<Float>, colCount: Int): FloatArray {
        val safe = FloatArray(colCount) { 1f / colCount.toFloat() }
        if (ratios.size == colCount) {
            val sum = ratios.sum()
            if (sum > 0.01f) {
                for (i in 0 until colCount) {
                    safe[i] = (ratios[i] / sum).coerceAtLeast(0.05f)
                }
                val renorm = safe.sum()
                for (i in 0 until colCount) safe[i] /= renorm
            }
        }
        return safe
    }

    private fun decodeScaledBitmap(
        bytes: ByteArray,
        targetW: Int,
        targetH: Int
    ): Bitmap? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return@runCatching null

        var sampleSize = 1
        val maxDim = max(targetW, targetH).coerceAtLeast(64)
        while ((rawW / sampleSize) > maxDim * 2 || (rawH / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }.getOrNull()

    private fun drawBitmapFitCenter(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val srcRatio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
        val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
        val fitted = if (srcRatio > dstRatio) {
            val fittedH = dst.width() / srcRatio
            val top = dst.top + (dst.height() - fittedH) / 2f
            RectF(dst.left, top, dst.right, top + fittedH)
        } else {
            val fittedW = dst.height() * srcRatio
            val left = dst.left + (dst.width() - fittedW) / 2f
            RectF(left, dst.top, left + fittedW, dst.bottom)
        }
        canvas.drawBitmap(bitmap, null, fitted, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun isDarkColor(argb: Int): Boolean {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        val luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        return luminance < 0.45
    }
}
