package ru.sfedu.syntara.data.content

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import java.io.File
import java.io.FileOutputStream

/**
 * Pure-JVM raster representation of a rendered QR code so rendering and ZXing decoding
 * can be verified end-to-end in plain JVM unit tests as well as on Android devices.
 */
data class QrRaster(
    val width: Int,
    val height: Int,
    val pixels: IntArray,
    val moduleCount: Int,
    val scale: Int
)

/**
 * Generates ISO/IEC 18004 compliant crisp QR code bitmaps (4-module quiet zone, exact integer
 * module scaling) and decodes QR codes from gallery images and full-screen phone screenshots
 * without requiring the Android CAMERA permission.
 */
object QrCodeHelper {

    private const val BLACK_ARGB = 0xFF000000.toInt()
    private const val WHITE_ARGB = 0xFFFFFFFF.toInt()
    private const val QUIET_ZONE_MODULES = 4
    private const val MAX_DECODE_DIMENSION = 2400
    private const val DOWNSCALE_FALLBACK_DIMENSION = 1200

    /**
     * Renders an exact pixel-aligned QR code raster with a 4-module white quiet zone.
     * Uses EC level M for compact payloads (<= 500 chars) and EC level L for dense payloads
     * to keep modules large and reliably scannable on phone screens.
     */
    fun renderQrRaster(content: String, targetSizePx: Int = 960): QrRaster {
        require(content.isNotEmpty()) { "Пустые данные для QR-кода" }
        val ecLevel = if (content.length <= 1_150) ErrorCorrectionLevel.M else ErrorCorrectionLevel.L
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val qrCode = Encoder.encode(content, ecLevel, hints)
        val matrix = qrCode.matrix
            ?: throw IllegalStateException("ZXing не вернул матрицу QR-кода")

        val matrixW = matrix.width
        val matrixH = matrix.height
        val totalModulesW = matrixW + QUIET_ZONE_MODULES * 2
        val totalModulesH = matrixH + QUIET_ZONE_MODULES * 2
        val scale = (targetSizePx / maxOf(totalModulesW, totalModulesH)).coerceAtLeast(4)

        val outW = totalModulesW * scale
        val outH = totalModulesH * scale
        val pixels = IntArray(outW * outH) { WHITE_ARGB }

        for (my in 0 until matrixH) {
            for (mx in 0 until matrixW) {
                if (matrix.get(mx, my).toInt() != 0) {
                    val startX = (mx + QUIET_ZONE_MODULES) * scale
                    val startY = (my + QUIET_ZONE_MODULES) * scale
                    for (dy in 0 until scale) {
                        val rowOffset = (startY + dy) * outW + startX
                        for (dx in 0 until scale) {
                            pixels[rowOffset + dx] = BLACK_ARGB
                        }
                    }
                }
            }
        }

        return QrRaster(
            width = outW,
            height = outH,
            pixels = pixels,
            moduleCount = matrixW,
            scale = scale
        )
    }

    /** Generates an Android [Bitmap] containing the pixel-aligned QR code for [content]. */
    fun generateQrBitmap(content: String, sizePx: Int = 960): Bitmap {
        val raster = renderQrRaster(content = content, targetSizePx = sizePx)
        return Bitmap.createBitmap(raster.pixels, raster.width, raster.height, Bitmap.Config.ARGB_8888)
    }

    /**
     * Multi-pass pure-JVM pixel decoder that handles clean QR images, dark-mode screenshots,
     * and full-screen portrait phone screenshots where the QR sits inside a bottom sheet.
     */
    fun decodeQrFromPixels(pixels: IntArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val fullSource = RGBLuminanceSource(width, height, pixels)

        // Pass 1: Full image
        tryDecodeLuminance(fullSource)?.let { return it }

        // Pass 2: Cropped regions (especially effective for full phone screenshots of ShareDeckBottomSheet)
        val crops = buildCropRegions(width, height)
        for ((left, top, cropW, cropH) in crops) {
            if (cropW >= 120 && cropH >= 120 && left + cropW <= width && top + cropH <= height) {
                val cropped = fullSource.crop(left, top, cropW, cropH)
                tryDecodeLuminance(cropped)?.let { return it }
            }
        }

        return null
    }

    /** Decodes a QR payload from an Android [Bitmap], handling hardware bitmaps and high-resolution downscaling. */
    fun decodeQrFromBitmap(source: Bitmap): String? {
        // Ensure ARGB_8888 readable pixels even for hardware-backed bitmaps
        val softwareBitmap = if (source.config == Bitmap.Config.HARDWARE) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            source
        }

        val primary = scaleDownIfNeeded(softwareBitmap, MAX_DECODE_DIMENSION)
        decodeBitmapPixels(primary)?.let { return it }

        // Pass 3: Downscaled pass for high-res camera photos (reduces moire / screen pixel noise)
        val maxSide = maxOf(primary.width, primary.height)
        if (maxSide > DOWNSCALE_FALLBACK_DIMENSION) {
            val reduced = scaleDownIfNeeded(primary, DOWNSCALE_FALLBACK_DIMENSION)
            decodeBitmapPixels(reduced)?.let { return it }
        }
        return null
    }

    /**
     * Exports a crisp PNG of the QR bitmap to app cache and opens Android's share sheet via FileProvider.
     */
    fun shareQrBitmapAsPng(
        context: Context,
        bitmap: Bitmap,
        deckTitle: String,
        caption: String
    ) {
        val shareDir = File(context.cacheDir, "qr_share").apply { mkdirs() }
        val safeName = deckTitle.lowercase()
            .replace(Regex("[^a-zа-я0-9_-]+"), "_")
            .trim('_')
            .ifEmpty { "syntara_deck" }
        val outFile = File(shareDir, "qr_${safeName}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            fos.flush()
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Отправить QR-код"))
    }

    private fun decodeBitmapPixels(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        return decodeQrFromPixels(pixels, width, height)
    }

    private fun tryDecodeLuminance(source: LuminanceSource): String? {
        val baseHints = mapOf(
            DecodeHintType.TRY_HARDER to true,
            DecodeHintType.ALSO_INVERTED to true,
            DecodeHintType.CHARACTER_SET to "UTF-8",
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)
        )
        val pureHints = baseHints + (DecodeHintType.PURE_BARCODE to true)
        val qrReader = QRCodeReader()
        val multiReader = MultiFormatReader()

        val candidates = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(GlobalHistogramBinarizer(source)),
            BinaryBitmap(HybridBinarizer(source.invert())),
            BinaryBitmap(GlobalHistogramBinarizer(source.invert()))
        )

        for (hints in listOf(baseHints, pureHints)) {
            for (candidate in candidates) {
                try {
                    val res = qrReader.decode(candidate, hints)
                    if (!res.text.isNullOrBlank()) return res.text
                } catch (_: Throwable) {
                    // try next strategy
                } finally {
                    qrReader.reset()
                }
                try {
                    val res = multiReader.decode(candidate, hints)
                    if (!res.text.isNullOrBlank()) return res.text
                } catch (_: Throwable) {
                    // try next strategy
                } finally {
                    multiReader.reset()
                }
            }
        }
        return null
    }

    private fun buildCropRegions(width: Int, height: Int): List<IntArray> {
        val list = ArrayList<IntArray>()
        val minSide = minOf(width, height)
        // Center square (90% of shorter edge)
        val sq = (minSide * 0.92f).toInt()
        val leftSq = ((width - sq) / 2).coerceAtLeast(0)
        val topCenter = ((height - sq) / 2).coerceAtLeast(0)
        list.add(intArrayOf(leftSq, topCenter, sq, sq))

        if (height > (width * 1.15f).toInt()) {
            // Portrait phone screenshot: bottom sheet QR typically sits in the middle or lower-middle band
            val topUpperMid = (height * 0.18f).toInt().coerceAtMost(height - sq)
            val topLowerMid = (height * 0.36f).toInt().coerceAtMost(height - sq)
            list.add(intArrayOf(leftSq, topUpperMid.coerceAtLeast(0), sq, sq))
            list.add(intArrayOf(leftSq, topLowerMid.coerceAtLeast(0), sq, sq))
        }
        return list
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
