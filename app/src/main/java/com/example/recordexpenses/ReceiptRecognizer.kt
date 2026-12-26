package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ReceiptRecognizer {
    suspend fun read(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val bitmap = PhotoDecoder.decode(context, uri)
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
}
