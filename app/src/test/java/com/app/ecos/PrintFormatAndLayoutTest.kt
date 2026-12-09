package com.app.ecos.core.print

import com.app.ecos.domain.model.ArTargetMedia
import com.app.ecos.domain.model.MediaSource
import com.app.ecos.domain.model.PrintFormat
import com.app.ecos.domain.model.PrintOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrintFormatAndLayoutTest {

    private val pdfGenerator = AndroidPrintPdfGenerator()

    @Test
    fun `Polaroid mantem proporcao quadrada fixa e ignora paisagem`() {
        val polaroid = PrintFormat.POLAROID

        assertFalse(polaroid.supportsLandscape)
        assertTrue(polaroid.hasPhysicalBorder)
        assertEquals(PrintOrientation.PORTRAIT, polaroid.resolveOrientation(PrintOrientation.LANDSCAPE))
        assertEquals(0.079f, polaroid.widthMeters(PrintOrientation.LANDSCAPE), 0.0001f)
        assertEquals(0.079f, polaroid.heightMeters(PrintOrientation.LANDSCAPE), 0.0001f)
        assertEquals(933 to 933, polaroid.targetImagePixelsAt(PrintOrientation.PORTRAIT, dpi = 300))
    }

    @Test
    fun `formatos retangulares invertem dimensoes e rotulos em paisagem`() {
        val format = PrintFormat.FRAME_10X15

        assertTrue(format.supportsLandscape)
        assertEquals(0.10f, format.widthMeters(PrintOrientation.PORTRAIT), 0.0001f)
        assertEquals(0.15f, format.heightMeters(PrintOrientation.PORTRAIT), 0.0001f)
        assertEquals(0.15f, format.widthMeters(PrintOrientation.LANDSCAPE), 0.0001f)
        assertEquals(0.10f, format.heightMeters(PrintOrientation.LANDSCAPE), 0.0001f)
        assertEquals("15×10", format.shortLabel(PrintOrientation.LANDSCAPE))
        assertEquals("3:2", format.aspectRatioLabel(PrintOrientation.LANDSCAPE))
        assertEquals(1181 to 1772, format.targetImagePixelsAt(PrintOrientation.PORTRAIT, dpi = 300))
    }

    @Test
    fun `ArTargetMedia resolve dimensoes fisicas conforme orientacao efetiva`() {
        val landscapeFrame = ArTargetMedia(
            id = "eco_1",
            title = "Quadro Paisagem",
            targetImage = MediaSource.Asset("t.jpg"),
            video = MediaSource.Asset("v.mp4"),
            format = PrintFormat.FRAME_15X21,
            orientation = PrintOrientation.LANDSCAPE
        )
        val forcedPortraitPolaroid = landscapeFrame.copy(
            format = PrintFormat.POLAROID,
            orientation = PrintOrientation.LANDSCAPE
        )

        assertEquals(PrintOrientation.LANDSCAPE, landscapeFrame.effectiveOrientation)
        assertEquals(0.21f, landscapeFrame.physicalWidthMeters, 0.0001f)
        assertEquals(0.15f, landscapeFrame.physicalHeightMeters, 0.0001f)

        assertEquals(PrintOrientation.PORTRAIT, forcedPortraitPolaroid.effectiveOrientation)
        assertEquals(0.079f, forcedPortraitPolaroid.physicalWidthMeters, 0.0001f)
    }

    @Test
    fun `estimatePageCount empacota ate 4 Polaroids ou 2 fotos 10x15 na mesma folha A4`() {
        assertEquals(0, pdfGenerator.estimatePageCount(emptyList()))
        assertEquals(1, pdfGenerator.estimatePageCount(List(4) { fakeItem(PrintFormat.POLAROID) }))
        assertEquals(2, pdfGenerator.estimatePageCount(List(5) { fakeItem(PrintFormat.POLAROID) }))

        assertEquals(1, pdfGenerator.estimatePageCount(List(2) { fakeItem(PrintFormat.FRAME_10X15) }))
        assertEquals(2, pdfGenerator.estimatePageCount(List(3) { fakeItem(PrintFormat.FRAME_10X15) }))
    }

    @Test
    fun `estimatePageCount combina 1 foto 10x15 e 2 Polaroids na mesma folha e isola paisagens grandes`() {
        val mixedBatch = listOf(
            fakeItem(PrintFormat.FRAME_10X15, PrintOrientation.PORTRAIT),
            fakeItem(PrintFormat.POLAROID),
            fakeItem(PrintFormat.POLAROID)
        )
        assertEquals(1, pdfGenerator.estimatePageCount(mixedBatch))

        val largeLandscapes = listOf(
            fakeItem(PrintFormat.FRAME_15X21, PrintOrientation.LANDSCAPE),
            fakeItem(PrintFormat.FRAME_20X25, PrintOrientation.LANDSCAPE)
        )
        assertEquals(2, pdfGenerator.estimatePageCount(largeLandscapes))
    }

    private fun fakeItem(
        format: PrintFormat,
        orientation: PrintOrientation = PrintOrientation.PORTRAIT
    ) = PrintPdfItem(
        title = "Teste",
        targetImageFile = File("fake.jpg"),
        format = format,
        orientation = orientation
    )
}