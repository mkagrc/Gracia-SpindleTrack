package com.example.spindletrack_android.ui.owner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.spindletrack_android.data.owner.OwnerProfileRules
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class PickedProfileImage(
    val name: String,
    val mimeType: String?,
    val size: Long,
    val bytes: ByteArray?
)

data class EncodedProfileImage(
    val bytes: ByteArray,
    val mimeType: String
)

class ProfileImageException(message: String) : Exception(message)

object ProfileImageStore {

    fun readPickedImage(context: Context, uri: Uri, maxBytes: Int): PickedProfileImage? {
        val resolver = context.contentResolver
        var queryName: String? = null
        var querySize: Long? = null
        runCatching {
            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        queryName = cursor.getString(nameIndex)
                    }
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        val value = cursor.getLong(sizeIndex)
                        if (value >= 0) querySize = value
                    }
                }
            }
        }
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
        val name = queryName?.takeIf { it.isNotBlank() } ?: fallbackName(mimeType, uri)
        val knownSize = querySize
        if (knownSize != null && knownSize > maxBytes) {
            return PickedProfileImage(name, mimeType, knownSize, null)
        }
        val bytes = runCatching {
            resolver.openInputStream(uri)?.use { input -> readLimited(input, maxBytes + 1) }
        }.getOrNull() ?: return null
        return PickedProfileImage(name, mimeType, bytes.size.toLong(), bytes)
    }

    fun downloadBytes(url: String, maxBytes: Int = 10 * 1024 * 1024): ByteArray {
        val connection = (URL(url).openConnection() as? HttpURLConnection)
            ?: throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        return try {
            if (connection.responseCode !in 200..299) {
                throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
            }
            connection.inputStream.use { input -> readLimited(input, maxBytes) }
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (total < limit) {
            val remaining = limit - total
            val read = input.read(buffer, 0, min(buffer.size, remaining))
            if (read < 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun fallbackName(mimeType: String?, uri: Uri): String {
        when (mimeType?.lowercase()) {
            "image/jpeg" -> return "shop-image.jpg"
            "image/png" -> return "shop-image.png"
            "image/webp" -> return "shop-image.webp"
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "shop-image"
    }
}

object ProfileImageProcessor {

    private const val MAX_DECODE_DIMENSION = 2048

    fun decodeBitmap(bytes: ByteArray): Bitmap {
        if (bytes.isEmpty()) throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                decodeWithImageDecoder(bytes)
            } else {
                decodeWithBitmapFactory(bytes)
            }
        } catch (error: ProfileImageException) {
            throw error
        } catch (_: Throwable) {
            throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
        }
    }

    fun cropToEncodedImage(
        bytes: ByteArray,
        zoom: Float,
        rotation: Int,
        offsetX: Float,
        offsetY: Float,
        viewport: Float
    ): EncodedProfileImage {
        if (viewport <= 0f) throw ProfileImageException(OwnerProfileRules.IMAGE_CROP_ERROR)
        val source = decodeBitmap(bytes)
        try {
            val pixelCrop = OwnerProfileRules.computePixelCrop(
                imageWidth = source.width,
                imageHeight = source.height,
                rotation = rotation,
                zoom = zoom,
                offsetX = offsetX,
                offsetY = offsetY,
                viewport = viewport
            )
            if (pixelCrop.width <= 0.0 || pixelCrop.height <= 0.0) {
                throw ProfileImageException(OwnerProfileRules.IMAGE_CROP_ERROR)
            }
            val outputSize = OwnerProfileRules.CROP_OUTPUT_SIZE
            val output = Bitmap.createBitmap(
                outputSize,
                outputSize,
                Bitmap.Config.ARGB_8888
            )
            try {
                val canvas = Canvas(output)
                canvas.drawColor(Color.WHITE)
                val rad = Math.toRadians(rotation.toDouble())
                val cosValue = Math.cos(rad)
                val sinValue = Math.sin(rad)
                val scale = outputSize.toDouble() / pixelCrop.width
                val centerX = pixelCrop.x + pixelCrop.width / 2.0 - source.width / 2.0
                val centerY = pixelCrop.y + pixelCrop.height / 2.0 - source.height / 2.0
                val rotatedCenterX = centerX * cosValue - centerY * sinValue
                val rotatedCenterY = centerX * sinValue + centerY * cosValue
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.save()
                canvas.translate(outputSize / 2f, outputSize / 2f)
                canvas.scale(scale.toFloat(), scale.toFloat())
                canvas.rotate(rotation.toFloat())
                canvas.translate(-rotatedCenterX.toFloat(), -rotatedCenterY.toFloat())
                canvas.drawBitmap(source, -(source.width / 2f), -(source.height / 2f), paint)
                canvas.restore()

                val encoded = encodePreferred(output)
                if (encoded.bytes.size > OwnerProfileRules.MAX_IMAGE_BYTES) {
                    val fallback = encodeBitmap(output, Bitmap.CompressFormat.JPEG, 80)
                        ?.let { EncodedProfileImage(it, "image/jpeg") }
                        ?: encoded
                    if (fallback.bytes.size > OwnerProfileRules.MAX_IMAGE_BYTES) {
                        throw ProfileImageException(OwnerProfileRules.IMAGE_CROP_TOO_LARGE_MESSAGE)
                    }
                    return fallback
                }
                return encoded
            } finally {
                output.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    private fun encodePreferred(bitmap: Bitmap): EncodedProfileImage {
        val webp = encodeBitmap(bitmap, webpFormat(), 90)?.let {
            EncodedProfileImage(it, "image/webp")
        }
        if (webp != null) return webp
        val jpeg = encodeBitmap(bitmap, Bitmap.CompressFormat.JPEG, 90)?.let {
            EncodedProfileImage(it, "image/jpeg")
        }
        return jpeg ?: throw ProfileImageException(OwnerProfileRules.IMAGE_CROP_ERROR)
    }

    @Suppress("DEPRECATION")
    private fun webpFormat(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }

    private fun encodeBitmap(
        bitmap: Bitmap,
        format: Bitmap.CompressFormat,
        quality: Int
    ): ByteArray? {
        val output = ByteArrayOutputStream()
        val compressed = bitmap.compress(format, quality, output)
        if (!compressed) return null
        return output.toByteArray().takeIf { it.isNotEmpty() }
    }

    private fun decodeWithImageDecoder(bytes: ByteArray): Bitmap {
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val maxDimension = max(width, height)
            if (maxDimension > MAX_DECODE_DIMENSION) {
                val scale = MAX_DECODE_DIMENSION.toFloat() / maxDimension
                decoder.setTargetSize(
                    max(1, (width * scale).roundToInt()),
                    max(1, (height * scale).roundToInt())
                )
            }
        }
        if (bitmap.width <= 0 || bitmap.height <= 0) {
            throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
        }
        return bitmap
    }

    private fun decodeWithBitmapFactory(bytes: ByteArray): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
        }
        var sampleSize = 1
        while (max(bounds.outWidth, bounds.outHeight) / sampleSize > MAX_DECODE_DIMENSION) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw ProfileImageException(OwnerProfileRules.IMAGE_LOAD_ERROR)
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return applyExifOrientation(bitmap, orientation)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }
}
