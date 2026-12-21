package com.example.data

enum class OriginalTextAlign {
    START,
    CENTER,
    END,
    JUSTIFY
}

enum class OriginalFontStyle {
    SANS,
    SERIF,
    MONO
}

enum class OriginalVerticalAnchor {
    TOP,
    CENTER,
    BOTTOM
}

data class OriginalStyledRun(
    val text: String,
    val fontSizePt: Float = 11f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val colorArgb: Int? = null,
    val highlightColorArgb: Int? = null,
    val fontFamily: OriginalFontStyle = OriginalFontStyle.SANS
)

data class OriginalStyledParagraph(
    val runs: List<OriginalStyledRun>,
    val align: OriginalTextAlign = OriginalTextAlign.START,
    val bulletPrefix: String = "",
    val leftIndentPt: Float = 0f,
    val firstLineIndentPt: Float = 0f,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 4f,
    val lineSpacingMultiplier: Float = 1.20f,
    val shadingColorArgb: Int? = null,
    val bottomBorderColorArgb: Int? = null
)

data class OriginalTableCell(
    val paragraphs: List<OriginalStyledParagraph>,
    val fillColorArgb: Int? = null,
    val borderColorArgb: Int? = null
)

data class OriginalTableRow(
    val cells: List<OriginalTableCell>
)

sealed interface OriginalVisualDocument {
    val aspectRatio: Float
    val visualPageCount: Int

    data class PptxSlide(
        val slideNumber: Int,
        val backgroundColorArgb: Int,
        val backgroundImageBytes: ByteArray? = null,
        val elements: List<PptxElement>
    )

    sealed interface PptxElement {
        data class TextShape(
            val leftNorm: Float,
            val topNorm: Float,
            val widthNorm: Float,
            val heightNorm: Float,
            val fillColorArgb: Int? = null,
            val borderColorArgb: Int? = null,
            val borderWidthPt: Float = 0f,
            val isRoundRect: Boolean = false,
            val verticalAnchor: OriginalVerticalAnchor = OriginalVerticalAnchor.TOP,
            val marginLeftPt: Float = 7.2f,
            val marginTopPt: Float = 3.6f,
            val marginRightPt: Float = 7.2f,
            val marginBottomPt: Float = 3.6f,
            val paragraphs: List<OriginalStyledParagraph>
        ) : PptxElement

        data class ImageBox(
            val leftNorm: Float,
            val topNorm: Float,
            val widthNorm: Float,
            val heightNorm: Float,
            val imageBytes: ByteArray,
            val borderColorArgb: Int? = null,
            val borderWidthPt: Float = 0f
        ) : PptxElement

        data class TableBox(
            val leftNorm: Float,
            val topNorm: Float,
            val widthNorm: Float,
            val heightNorm: Float,
            val colWidthRatios: List<Float>,
            val rows: List<OriginalTableRow>
        ) : PptxElement
    }

    data class PptxDocument(
        val slideWidthPt: Float,
        val slideHeightPt: Float,
        val slides: List<PptxSlide>
    ) : OriginalVisualDocument {
        override val aspectRatio: Float
            get() = (slideWidthPt / slideHeightPt.coerceAtLeast(1f)).coerceIn(0.4f, 3.0f)
        override val visualPageCount: Int
            get() = slides.size
    }

    sealed interface DocxPageBlock {
        val startsNewPage: Boolean

        data class Paragraph(
            val paragraph: OriginalStyledParagraph,
            override val startsNewPage: Boolean = false
        ) : DocxPageBlock

        data class Table(
            val colWidthRatios: List<Float>,
            val rows: List<OriginalTableRow>,
            val spaceAfterPt: Float = 8f,
            override val startsNewPage: Boolean = false
        ) : DocxPageBlock

        data class Image(
            val imageBytes: ByteArray,
            val widthPt: Float,
            val heightPt: Float,
            val align: OriginalTextAlign = OriginalTextAlign.CENTER,
            val spaceAfterPt: Float = 8f,
            override val startsNewPage: Boolean = false
        ) : DocxPageBlock
    }

    data class DocxVisualPage(
        val pageNumber: Int,
        val blocks: List<DocxPageBlock>
    )

    data class DocxDocument(
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val marginLeftPt: Float,
        val marginTopPt: Float,
        val marginRightPt: Float,
        val marginBottomPt: Float,
        val pages: List<DocxVisualPage>
    ) : OriginalVisualDocument {
        override val aspectRatio: Float
            get() = (pageWidthPt / pageHeightPt.coerceAtLeast(1f)).coerceIn(0.4f, 2.2f)
        override val visualPageCount: Int
            get() = pages.size
    }

    data class TxtVisualPage(
        val pageNumber: Int,
        val startLineNumber: Int,
        val lines: List<String>,
        val lineNumbers: List<Int?>
    )

    data class TxtDocument(
        val pageWidthPt: Float,
        val pageHeightPt: Float,
        val fontSizePt: Float,
        val maxLineNumberDigits: Int,
        val pages: List<TxtVisualPage>
    ) : OriginalVisualDocument {
        override val aspectRatio: Float
            get() = (pageWidthPt / pageHeightPt.coerceAtLeast(1f)).coerceIn(0.4f, 2.2f)
        override val visualPageCount: Int
            get() = pages.size
    }
}
