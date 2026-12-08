package no.nav.syfo.client.dokArkivClient

import java.awt.Color
import java.awt.Transparency
import java.awt.color.ColorSpace
import java.awt.image.BufferedImage
import java.awt.image.ComponentColorModel
import java.awt.image.DataBuffer
import java.awt.image.Raster
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceGray
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class ImageUtilsTest {
    @ParameterizedTest
    @CsvSource("32, 64", "64, 32")
    fun `Converts 16-bit grayscale PNG to PDF`(width: Int, height: Int) {
        assertPngConvertsToPdf(BufferedImage(width, height, BufferedImage.TYPE_USHORT_GRAY))
    }

    @ParameterizedTest
    @CsvSource("32, 64, false", "64, 32, false", "32, 64, true", "64, 32, true")
    fun `Converts 16-bit RGB PNG to PDF`(width: Int, height: Int, hasAlpha: Boolean) {
        val colorModel =
            ComponentColorModel(
                ColorSpace.getInstance(ColorSpace.CS_sRGB),
                hasAlpha,
                false,
                if (hasAlpha) Transparency.TRANSLUCENT else Transparency.OPAQUE,
                DataBuffer.TYPE_USHORT,
            )
        val raster =
            Raster.createInterleavedRaster(
                DataBuffer.TYPE_USHORT,
                width,
                height,
                if (hasAlpha) 4 else 3,
                null,
            )
        assertPngConvertsToPdf(BufferedImage(colorModel, raster, false, null))
    }

    private fun assertPngConvertsToPdf(image: BufferedImage) {
        val color = Color(64, 128, 192, if (image.colorModel.hasAlpha()) 128 else 255)
        for (x in 0 until image.width) {
            for (y in 0 until image.height) {
                image.setRGB(x, y, color.rgb)
            }
        }
        val png =
            ByteArrayOutputStream().use {
                assertTrue(ImageIO.write(image, "png", it))
                it.toByteArray()
            }
        val pdf =
            ByteArrayOutputStream().use {
                imageToPDF(png.inputStream(), it)
                it.toByteArray()
            }
        PDDocument.load(pdf).use { document ->
            assertEquals(1, document.numberOfPages)
            val resources = document.getPage(0).resources
            val embeddedImage =
                assertInstanceOf(
                    PDImageXObject::class.java,
                    resources.getXObject(resources.xObjectNames.single()),
                )
            assertEquals(minOf(image.width, image.height), embeddedImage.width)
            assertEquals(maxOf(image.width, image.height), embeddedImage.height)
            assertEquals(8, embeddedImage.bitsPerComponent)
            assertNull(embeddedImage.softMask)
            val expectedColorSpace =
                if (image.colorModel.colorSpace.type == ColorSpace.TYPE_GRAY) PDDeviceGray.INSTANCE
                else PDDeviceRGB.INSTANCE
            assertEquals(expectedColorSpace, embeddedImage.colorSpace)
            val expected = expectedColor(image)
            val actual = Color(embeddedImage.image.getRGB(0, 0))
            assertEquals(expected.red.toDouble(), actual.red.toDouble(), 2.0)
            assertEquals(expected.green.toDouble(), actual.green.toDouble(), 2.0)
            assertEquals(expected.blue.toDouble(), actual.blue.toDouble(), 2.0)
        }
    }

    private fun expectedColor(image: BufferedImage): Color {
        if (image.colorModel.colorSpace.type == ColorSpace.TYPE_GRAY) {
            val gray = image.raster.getSample(0, 0, 0) shr 8
            return Color(gray, gray, gray)
        }
        val color = Color(image.getRGB(0, 0), true)
        val alpha = color.alpha / 255.0
        fun onWhite(component: Int) = (component * alpha + 255 * (1 - alpha)).roundToInt()
        return Color(onWhite(color.red), onWhite(color.green), onWhite(color.blue))
    }
}
