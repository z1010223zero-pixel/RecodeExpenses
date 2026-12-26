package com.example.recordexpenses

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface

internal object PhotoDecoder {
    // Linear part of each EXIF transform. createBitmap translates the result into its bounds.
    fun transform(orientation: Int): FloatArray {
        val values = when (orientation) {
            2 -> floatArrayOf(-1f, 0f, 0f, 1f)
            3 -> floatArrayOf(-1f, 0f, 0f, -1f)
            4 -> floatArrayOf(1f, 0f, 0f, -1f)
            5 -> floatArrayOf(0f, 1f, 1f, 0f)
            6 -> floatArrayOf(0f, -1f, 1f, 0f)
            7 -> floatArrayOf(0f, -1f, -1f, 0f)
            8 -> floatArrayOf(0f, 1f, -1f, 0f)
            else -> floatArrayOf(1f, 0f, 0f, 1f)
        }
        return floatArrayOf(values[0], values[1], 0f, values[2], values[3], 0f, 0f, 0f, 1f)
    }

    fun sample(width: Int, height: Int, orientation: Int, targetWidth: Int, targetHeight: Int): Int {
        require(width > 0 && height > 0)
        val w = if (orientation in 5..8) height else width
        val h = if (orientation in 5..8) width else height
        var factor = 1
        if (targetWidth > 0 && targetHeight > 0) {
            while (w / factor / 2 >= targetWidth && h / factor / 2 >= targetHeight) factor *= 2
        }
        while ((1L + (w - 1) / factor) * (1L + (h - 1) / factor) > 4_000_000L ||
            (maxOf(w, h) - 1) / factor >= 4096) factor *= 2
        return factor
    }

    fun decode(context: Context, uri: Uri, targetWidth: Int = 0, targetHeight: Int = 0): Bitmap {
        val resolver = context.contentResolver
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
            } ?: 1
        } catch (_: java.io.IOException) {
            1
        }
        options.inJustDecodeBounds = false
        options.inSampleSize = sample(options.outWidth, options.outHeight, orientation, targetWidth, targetHeight)
        val bitmap = requireNotNull(resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        })
        if (orientation !in 2..8) return bitmap
        val matrix = Matrix().apply { setValues(transform(orientation)) }
        val corrected = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (corrected !== bitmap) bitmap.recycle()
        return corrected
    }
}
