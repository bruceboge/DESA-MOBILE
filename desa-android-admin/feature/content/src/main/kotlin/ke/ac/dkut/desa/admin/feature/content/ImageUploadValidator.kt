package ke.ac.dkut.desa.admin.feature.content

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream

data class PreparedImageUpload(
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
)

sealed class ImageValidationResult {
    data class Valid(val prepared: PreparedImageUpload) : ImageValidationResult()
    data class Invalid(val reason: String) : ImageValidationResult()
}

object ImageUploadValidator {
    const val MAX_UPLOAD_BYTES: Long = 4_718_592L // 4.5 MB matching server limit

    val ALLOWED_MIME_TYPES: Set<String> = setOf(
        "image/webp",
        "image/jpeg",
        "image/png"
    )

    fun validateMetadata(mimeType: String?, sizeBytes: Long): String? {
        if (mimeType == null || mimeType.lowercase() !in ALLOWED_MIME_TYPES) {
            return "Only WebP, JPEG, and PNG images are accepted."
        }
        if (sizeBytes <= 0L) {
            return "Selected image file is empty."
        }
        if (sizeBytes > MAX_UPLOAD_BYTES) {
            return "Image must be 4.5 MB or smaller."
        }
        return null
    }

    fun hasValidMagicHeader(bytes: ByteArray, mimeType: String): Boolean {
        return when (mimeType.lowercase()) {
            "image/jpeg" -> bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()

            "image/png" -> bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()

            "image/webp" -> bytes.size >= 12 &&
                String(bytes, 0, 4) == "RIFF" &&
                String(bytes, 8, 4) == "WEBP"

            else -> false
        }
    }

    fun readAndCompressIfNeeded(context: Context, uri: Uri): ImageValidationResult {
        val resolver = context.contentResolver
        val rawMime = resolver.getType(uri)?.lowercase()
        val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "desa-upload.jpg"

        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return ImageValidationResult.Invalid("Could not read selected image.")

        val metaError = validateMetadata(rawMime, bytes.size.toLong())
        if (metaError != null && bytes.size <= 25 * 1024 * 1024 && rawMime in ALLOWED_MIME_TYPES) {
            // Attempt memory-aware downscale/WebP compression if raw camera photo > 4.5 MB
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 1920, 1920)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                ?: return ImageValidationResult.Invalid("Unsupported or corrupted image data.")

            val out = ByteArrayOutputStream()
            @Suppress("DEPRECATION")
            bitmap.compress(Bitmap.CompressFormat.WEBP, 84, out)
            val compressed = out.toByteArray()
            val w = bitmap.width
            val h = bitmap.height
            bitmap.recycle()

            if (compressed.size.toLong() > MAX_UPLOAD_BYTES) {
                return ImageValidationResult.Invalid("Compressed image still exceeds 4.5 MB limit.")
            }
            return ImageValidationResult.Valid(
                PreparedImageUpload(
                    bytes = compressed,
                    mimeType = "image/webp",
                    fileName = fileName.substringBeforeLast('.') + ".webp",
                    width = w,
                    height = h,
                    sizeBytes = compressed.size.toLong()
                )
            )
        } else if (metaError != null) {
            return ImageValidationResult.Invalid(metaError)
        }

        val resolvedMime = rawMime!!
        if (!hasValidMagicHeader(bytes, resolvedMime)) {
            return ImageValidationResult.Invalid("Image bytes do not match declared format ($resolvedMime).")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        return ImageValidationResult.Valid(
            PreparedImageUpload(
                bytes = bytes,
                mimeType = resolvedMime,
                fileName = fileName,
                width = bounds.outWidth,
                height = bounds.outHeight,
                sizeBytes = bytes.size.toLong()
            )
        )
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while (halfH / inSampleSize >= reqH && halfW / inSampleSize >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
