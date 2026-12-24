package com.cookora.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shrinks and re-encodes a photo. Re-encoding also drops EXIF data such as the GPS position. */
internal suspend fun File.toImageDto(maxSide: Int = 1280): ImageDto = withContext(Dispatchers.IO) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val largest = maxOf(bounds.outWidth, bounds.outHeight)
    if (largest <= 0) throw IOException("Not an image: $name")

    val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((largest / maxSide).coerceAtLeast(1)) }
    val decoded = BitmapFactory.decodeFile(path, options) ?: throw IOException("Cannot decode $name")
    val scale = (maxSide.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postRotate(ExifInterface(path).rotationDegrees.toFloat())
    }
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    val bytes = ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    ImageDto(Base64.encodeToString(bytes, Base64.NO_WRAP))
}
