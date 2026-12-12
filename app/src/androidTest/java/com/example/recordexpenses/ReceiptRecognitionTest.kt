package com.example.recordexpenses

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.recordexpenses.domain.ReceiptOcrPolicy
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReceiptRecognitionTest {
    @Test fun readsChineseReceiptImage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("receipt-test", ".png", context.cacheDir)
        try {
            val bitmap = Bitmap.createBitmap(1000, 650, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 58f }
            listOf("商户名称：幸福咖啡", "合计：25.00", "实付：18.50", "支付方式：支付宝")
                .forEachIndexed { i, line -> canvas.drawText(line, 80f, 130f + i * 120f, paint) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            val text = runBlocking { ReceiptRecognizer.read(context, Uri.fromFile(file)) }
            val draft = ReceiptOcrPolicy.parse(text, listOf("餐饮", "购物"))
            assertEquals(text, 18.50, draft.amount ?: 0.0, 0.001)
            assertEquals(text, "支付宝", draft.accountName)
            assertEquals(text, "餐饮", draft.category)
        } finally {
            file.delete()
        }
    }
}
