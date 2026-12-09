package com.app.ecos.core.print

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PrintPdfItem(
    val title: String,
    val targetImageFile: File,
    val format: PrintFormat,
    val orientation: PrintOrientation = PrintOrientation.PORTRAIT
) {
    val effectiveOrientation: PrintOrientation
        get() = format.resolveOrientation(orientation)
}

interface PrintPdfGenerator {
    fun estimatePageCount(items: List<PrintPdfItem>): Int

    suspend fun generateA4Pdf(
        items: List<PrintPdfItem>,
        outputFile: File
    ): File
}

class AndroidPrintPdfGenerator(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PrintPdfGenerator {

    private data class SheetCandidate(
        val item: PrintPdfItem,
        val sheetWidthMm: Float,
        val sheetHeightMm: Float,
        val rotatedOnSheet: Boolean
    )

    private data class PlacedItem(
        val item: PrintPdfItem,
        val leftMm: Float,
        val topMm: Float,
        val sheetWidthMm: Float,
        val sheetHeightMm: Float,
        val rotatedOnSheet: Boolean
    )

    private data class PlannedPage(
        val isLandscapeSheet: Boolean,
        val pageWidthMm: Float,
        val pageHeightMm: Float,
        val items: List<PlacedItem>
    ) {
        val pageWidthPt: Int
            get() = (pageWidthMm * POINTS_PER_INCH / MM_PER_INCH).roundToInt()

        val pageHeightPt: Int
            get() = (pageHeightMm * POINTS_PER_INCH / MM_PER_INCH).roundToInt()
    }

    override fun estimatePageCount(items: List<PrintPdfItem>): Int {
        if (items.isEmpty()) return 0
        return planPages(items).size
    }

    override suspend fun generateA4Pdf(
        items: List<PrintPdfItem>,
        outputFile: File
    ): File = withContext(ioDispatcher) {
        require(items.isNotEmpty()) {
            "É necessário ao menos uma foto para gerar o PDF de impressão."
        }

        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) {
            outputFile.delete()
        }

        val pages = planPages(items)
        val document = PdfDocument()

        try {
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val whiteFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val polaroidOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(212, 216, 226)
                style = Paint.Style.STROKE
                strokeWidth = 0.5f
            }
            val cropMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(74, 85, 104)
                style = Paint.Style.STROKE
                strokeWidth = 0.55f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 112, 134)
                textSize = 7.5f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }

            pages.forEachIndexed { pageIndex, plannedPage ->
                coroutineContext.ensureActive()

                val pageInfo = PdfDocument.PageInfo.Builder(
                    plannedPage.pageWidthPt,
                    plannedPage.pageHeightPt,
                    pageIndex + 1
                ).create()

                val page = document.startPage(pageInfo)
                try {
                    val canvas = page.canvas
                    canvas.drawRect(
                        0f,
                        0f,
                        plannedPage.pageWidthPt.toFloat(),
                        plannedPage.pageHeightPt.toFloat(),
                        whiteFillPaint
                    )

                    plannedPage.items.forEach { placed ->
                        coroutineContext.ensureActive()
                        drawPlacedItem(
                            canvas = canvas,
                            placed = placed,
                            pageWidthMm = plannedPage.pageWidthMm,
                            pageHeightMm = plannedPage.pageHeightMm,
                            bitmapPaint = bitmapPaint,
                            whiteFillPaint = whiteFillPaint,
                            polaroidOutlinePaint = polaroidOutlinePaint,
                            cropMarkPaint = cropMarkPaint
                        )
                    }

                    drawFooter(
                        canvas = canvas,
                        page = plannedPage,
                        pageNumber = pageIndex + 1,
                        totalPages = pages.size,
                        paint = footerPaint
                    )
                } finally {
                    document.finishPage(page)
                }
            }

            FileOutputStream(outputFile).use { stream ->
                document.writeTo(stream)
            }
        } catch (error: Throwable) {
            if (outputFile.exists()) {
                outputFile.delete()
            }
            throw error
        } finally {
            document.close()
        }

        outputFile
    }

    private fun drawPlacedItem(
        canvas: Canvas,
        placed: PlacedItem,
        pageWidthMm: Float,
        pageHeightMm: Float,
        bitmapPaint: Paint,
        whiteFillPaint: Paint,
        polaroidOutlinePaint: Paint,
        cropMarkPaint: Paint
    ) {
        val format = placed.item.format
        val orientation = placed.item.effectiveOrientation

        val outerRectPt = RectF(
            mmToPoints(placed.leftMm),
            mmToPoints(placed.topMm),
            mmToPoints(placed.leftMm + placed.sheetWidthMm),
            mmToPoints(placed.topMm + placed.sheetHeightMm)
        )

        val itemWidthPt = mmToPoints(format.totalWidthMm(orientation))
        val itemHeightPt = mmToPoints(format.totalHeightMm(orientation))

        val bitmap = decodeBitmapForPrint(placed.item)
        try {
            canvas.save()
            if (placed.rotatedOnSheet) {
                canvas.translate(outerRectPt.centerX(), outerRectPt.centerY())
                canvas.rotate(90f)
                canvas.translate(-itemWidthPt / 2f, -itemHeightPt / 2f)
            } else {
                canvas.translate(outerRectPt.left, outerRectPt.top)
            }

            val localOuterRect = RectF(0f, 0f, itemWidthPt, itemHeightPt)
            if (format.hasPhysicalBorder) {
                canvas.drawRect(localOuterRect, whiteFillPaint)
                canvas.drawRect(localOuterRect, polaroidOutlinePaint)
            }

            val imageLeftPt = mmToPoints(format.imageMarginHorizontalMm)
            val imageTopPt = mmToPoints(format.imageMarginTopMm)
            val imageRectPt = RectF(
                imageLeftPt,
                imageTopPt,
                imageLeftPt + mmToPoints(format.imageWidthMm(orientation)),
                imageTopPt + mmToPoints(format.imageHeightMm(orientation))
            )

            val srcRect = Rect(0, 0, bitmap.width, bitmap.height)
            canvas.drawBitmap(bitmap, srcRect, imageRectPt, bitmapPaint)
            canvas.restore()
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }

        val minHorizontalMarginMm = min(placed.leftMm, pageWidthMm - (placed.leftMm + placed.sheetWidthMm))
        val minVerticalMarginMm = min(placed.topMm, pageHeightMm - (placed.topMm + placed.sheetHeightMm))
        val tightestMarginMm = min(minHorizontalMarginMm, minVerticalMarginMm)

        drawCropMarks(
            canvas = canvas,
            boundsPt = outerRectPt,
            tightestMarginMm = tightestMarginMm,
            paint = cropMarkPaint
        )
    }

    private fun drawCropMarks(
        canvas: Canvas,
        boundsPt: RectF,
        tightestMarginMm: Float,
        paint: Paint
    ) {
        val offsetMm = if (tightestMarginMm < 6f) 0.7f else CROP_MARK_OFFSET_MM
        val maxSafeLengthMm = (tightestMarginMm - offsetMm - 1.0f).coerceAtLeast(1.4f)
        val lengthMm = min(CROP_MARK_LENGTH_MM, maxSafeLengthMm)

        val offset = mmToPoints(offsetMm)
        val length = mmToPoints(lengthMm)

        // Canto superior esquerdo
        canvas.drawLine(boundsPt.left - offset - length, boundsPt.top, boundsPt.left - offset, boundsPt.top, paint)
        canvas.drawLine(boundsPt.left, boundsPt.top - offset - length, boundsPt.left, boundsPt.top - offset, paint)

        // Canto superior direito
        canvas.drawLine(boundsPt.right + offset, boundsPt.top, boundsPt.right + offset + length, boundsPt.top, paint)
        canvas.drawLine(boundsPt.right, boundsPt.top - offset - length, boundsPt.right, boundsPt.top - offset, paint)

        // Canto inferior esquerdo
        canvas.drawLine(boundsPt.left - offset - length, boundsPt.bottom, boundsPt.left - offset, boundsPt.bottom, paint)
        canvas.drawLine(boundsPt.left, boundsPt.bottom + offset, boundsPt.left, boundsPt.bottom + offset + length, paint)

        // Canto inferior direito
        canvas.drawLine(boundsPt.right + offset, boundsPt.bottom, boundsPt.right + offset + length, boundsPt.bottom, paint)
        canvas.drawLine(boundsPt.right, boundsPt.bottom + offset, boundsPt.right, boundsPt.bottom + offset + length, paint)
    }

    private fun drawFooter(
        canvas: Canvas,
        page: PlannedPage,
        pageNumber: Int,
        totalPages: Int,
        paint: Paint
    ) {
        val pageSuffix = if (totalPages > 1) " • Página $pageNumber/$totalPages" else ""
        val footerText =
            "Ecos AR • Imprimir em Tamanho Real (100%) — desative \"Ajustar à página\" • 300 DPI$pageSuffix"

        val maxItemBottomMm = page.items.maxOfOrNull { it.topMm + it.sheetHeightMm } ?: 0f
        val bottomSpaceMm = page.pageHeightMm - maxItemBottomMm

        if (page.isLandscapeSheet && bottomSpaceMm < 10f) {
            // Na folha paisagem com 25×20 cm, usa a margem lateral direita (23,5 mm livres)
            canvas.save()
            val x = page.pageWidthPt - mmToPoints(6.5f)
            val y = page.pageHeightPt / 2f
            canvas.rotate(-90f, x, y)
            canvas.drawText(footerText, x, y, paint)
            canvas.restore()
        } else {
            val y = page.pageHeightPt - mmToPoints(FOOTER_BOTTOM_OFFSET_MM)
            canvas.drawText(footerText, page.pageWidthPt / 2f, y, paint)
        }
    }

    private fun planPages(items: List<PrintPdfItem>): List<PlannedPage> {
        val usablePortraitWidthMm = A4_SHORT_MM - (PAGE_SIDE_MARGIN_MM * 2f)
        val usablePortraitHeightMm = A4_LONG_MM - PAGE_TOP_MARGIN_MM - PAGE_BOTTOM_MARGIN_MM

        val dedicatedLandscapeItems = mutableListOf<PrintPdfItem>()
        val portraitBatchItems = mutableListOf<PrintPdfItem>()

        items.forEach { item ->
            val itemW = item.format.totalWidthMm(item.effectiveOrientation)
            if (itemW > usablePortraitWidthMm) {
                dedicatedLandscapeItems.add(item)
            } else {
                portraitBatchItems.add(item)
            }
        }

        val allowRotate10x15ForPacking = portraitBatchItems.size > 1
        val candidates = portraitBatchItems.map { item ->
            val orientation = item.effectiveOrientation
            val rawW = item.format.totalWidthMm(orientation)
            val rawH = item.format.totalHeightMm(orientation)

            val shouldRotateOnSheet = allowRotate10x15ForPacking &&
                    item.format == PrintFormat.FRAME_10X15 &&
                    orientation == PrintOrientation.PORTRAIT

            if (shouldRotateOnSheet) {
                SheetCandidate(
                    item = item,
                    sheetWidthMm = rawH,
                    sheetHeightMm = rawW,
                    rotatedOnSheet = true
                )
            } else {
                SheetCandidate(
                    item = item,
                    sheetWidthMm = rawW,
                    sheetHeightMm = rawH,
                    rotatedOnSheet = false
                )
            }
        }.sortedWith(
            compareBy<SheetCandidate> { it.sheetWidthMm }
                .thenBy { it.sheetHeightMm }
        )

        val pages = mutableListOf<PlannedPage>()
        val currentRows = mutableListOf<List<SheetCandidate>>()
        val currentRow = mutableListOf<SheetCandidate>()

        var currentRowWidthMm = 0f
        var currentRowHeightMm = 0f
        var currentPageUsedHeightMm = 0f

        fun flushPortraitPage() {
            if (currentRow.isNotEmpty()) {
                currentRows.add(currentRow.toList())
                currentRow.clear()
            }
            if (currentRows.isEmpty()) return

            val totalRowsHeightMm = currentRows.sumOf { row ->
                row.maxOf { it.sheetHeightMm }.toDouble()
            }.toFloat() + (ITEM_GAP_MM * max(0, currentRows.size - 1))

            var cursorY = PAGE_TOP_MARGIN_MM +
                    ((usablePortraitHeightMm - totalRowsHeightMm).coerceAtLeast(0f) / 2f)
            val placed = mutableListOf<PlacedItem>()

            currentRows.forEach { row ->
                val rowWidthMm = row.sumOf { it.sheetWidthMm.toDouble() }.toFloat() +
                        (ITEM_GAP_MM * max(0, row.size - 1))
                val rowHeightMm = row.maxOf { it.sheetHeightMm }
                var cursorX = (A4_SHORT_MM - rowWidthMm) / 2f

                row.forEach { candidate ->
                    val verticalOffset = (rowHeightMm - candidate.sheetHeightMm) / 2f
                    placed.add(
                        PlacedItem(
                            item = candidate.item,
                            leftMm = cursorX,
                            topMm = cursorY + verticalOffset,
                            sheetWidthMm = candidate.sheetWidthMm,
                            sheetHeightMm = candidate.sheetHeightMm,
                            rotatedOnSheet = candidate.rotatedOnSheet
                        )
                    )
                    cursorX += candidate.sheetWidthMm + ITEM_GAP_MM
                }
                cursorY += rowHeightMm + ITEM_GAP_MM
            }

            pages.add(
                PlannedPage(
                    isLandscapeSheet = false,
                    pageWidthMm = A4_SHORT_MM,
                    pageHeightMm = A4_LONG_MM,
                    items = placed
                )
            )
            currentRows.clear()
            currentRowWidthMm = 0f
            currentRowHeightMm = 0f
            currentPageUsedHeightMm = 0f
        }

        candidates.forEach { candidate ->
            val gapBeforeItem = if (currentRow.isEmpty()) 0f else ITEM_GAP_MM
            val fitsInCurrentRow =
                (currentRowWidthMm + gapBeforeItem + candidate.sheetWidthMm) <= usablePortraitWidthMm

            if (currentRow.isNotEmpty() && !fitsInCurrentRow) {
                currentRows.add(currentRow.toList())
                currentPageUsedHeightMm += currentRowHeightMm + ITEM_GAP_MM
                currentRow.clear()
                currentRowWidthMm = 0f
                currentRowHeightMm = 0f
            }

            val projectedRowHeight = max(currentRowHeightMm, candidate.sheetHeightMm)
            val fitsVertically =
                (currentPageUsedHeightMm + projectedRowHeight) <= usablePortraitHeightMm

            if (!fitsVertically && (currentRows.isNotEmpty() || currentRow.isNotEmpty())) {
                flushPortraitPage()
            }

            val effectiveGap = if (currentRow.isEmpty()) 0f else ITEM_GAP_MM
            currentRow.add(candidate)
            currentRowWidthMm += effectiveGap + candidate.sheetWidthMm
            currentRowHeightMm = max(currentRowHeightMm, candidate.sheetHeightMm)
        }

        flushPortraitPage()

        dedicatedLandscapeItems.forEach { item ->
            val orientation = item.effectiveOrientation
            val itemW = item.format.totalWidthMm(orientation)
            val itemH = item.format.totalHeightMm(orientation)

            val leftMm = (A4_LONG_MM - itemW) / 2f
            val topMm = (A4_SHORT_MM - itemH) / 2f

            pages.add(
                PlannedPage(
                    isLandscapeSheet = true,
                    pageWidthMm = A4_LONG_MM,
                    pageHeightMm = A4_SHORT_MM,
                    items = listOf(
                        PlacedItem(
                            item = item,
                            leftMm = leftMm,
                            topMm = topMm,
                            sheetWidthMm = itemW,
                            sheetHeightMm = itemH,
                            rotatedOnSheet = false
                        )
                    )
                )
            )
        }

        return pages
    }

    private fun decodeBitmapForPrint(item: PrintPdfItem): Bitmap {
        val file = item.targetImageFile
        require(file.exists()) {
            "Imagem-alvo não encontrada para gerar o PDF: ${file.name}"
        }

        val decoded = BitmapFactory.decodeFile(file.absolutePath)
            ?: error("Não foi possível decodificar a imagem para impressão: ${file.name}")

        val (maxWidthPx, maxHeightPx) = item.format.targetImagePixelsAt(
            orientation = item.effectiveOrientation,
            dpi = TARGET_DPI
        )
        if (decoded.width <= maxWidthPx && decoded.height <= maxHeightPx) {
            return decoded
        }

        val scaled = Bitmap.createScaledBitmap(decoded, maxWidthPx, maxHeightPx, true)
        if (scaled !== decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return scaled
    }

    private fun mmToPoints(mm: Float): Float = mm * POINTS_PER_INCH / MM_PER_INCH

    private companion object {
        const val TARGET_DPI = 300
        const val MM_PER_INCH = 25.4f
        const val POINTS_PER_INCH = 72f

        const val A4_SHORT_MM = 210f
        const val A4_LONG_MM = 297f

        const val PAGE_SIDE_MARGIN_MM = 5f
        const val PAGE_TOP_MARGIN_MM = 10f
        const val PAGE_BOTTOM_MARGIN_MM = 14f
        const val ITEM_GAP_MM = 8f

        const val CROP_MARK_OFFSET_MM = 1.0f
        const val CROP_MARK_LENGTH_MM = 3.5f
        const val FOOTER_BOTTOM_OFFSET_MM = 5.5f
    }
}