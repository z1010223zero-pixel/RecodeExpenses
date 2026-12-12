package com.example.recordexpenses

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReceiptRecognizer {
    suspend fun read(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val bitmap = decode(context, uri)
        try {
            val options = ChineseTextRecognizerOptions.Builder().build()
            TextRecognition.getClient(options).use { recognizer ->
                val text = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
                text.textBlocks.flatMap { it.lines }
                    .sortedBy { it.boundingBox?.top }
                    .joinToString("\n") { it.text }.trim()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun decode(context: Context, uri: Uri): Bitmap {
        val resolver = context.contentResolver
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (options.outWidth.toLong() / options.inSampleSize *
            (options.outHeight / options.inSampleSize) > 4_000_000L ||
            maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 4096) {
            options.inSampleSize *= 2
        }
        val exif = try {
            resolver.openInputStream(uri)?.use { ExifInterface(it) }
        } catch (_: java.io.IOException) {
            null
        }
        val bitmap = requireNotNull(resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        })
        if (exif == null || (exif.rotationDegrees == 0 && !exif.isFlipped)) return bitmap
        val matrix = Matrix().apply {
            if (exif.isFlipped) postScale(-1f, 1f)
            postRotate(exif.rotationDegrees.toFloat())
        }
        val corrected = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (corrected !== bitmap) bitmap.recycle()
        return corrected
    }
}
