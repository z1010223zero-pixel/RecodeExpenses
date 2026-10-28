package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * 选图持久化：相册选择器返回的 content:// 只带临时读授权，进程或手机重启后失效，
 * 直接入库会导致票据/手帐图片打不开。选中时拷贝进应用私有目录，落库存本地 file:// uri。
 */
object LocalImageStore {

    /** 把图片拷贝进应用私有目录，返回可直接持久化的本地 uri 字符串；失败返回 null。 */
    @JvmStatic
    fun persist(context: Context, source: Uri): String? {
        if ("file".equals(source.scheme, ignoreCase = true)) {
            // 已经是本地文件（重导场景），原样返回
            return source.toString()
        }
        return try {
            val dir = File(context.filesDir, "images")
            if (!dir.exists() && !dir.mkdirs()) {
                return null
            }
            val fileName = "img_${System.currentTimeMillis()}_${(0 until 10000).random()}.${extensionOf(context, source)}"
            val target = File(dir, fileName)
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            Uri.fromFile(target).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun extensionOf(context: Context, uri: Uri): String {
        return try {
            when (context.contentResolver.getType(uri)) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                else -> "jpg"
            }
        } catch (_: Exception) {
            "jpg"
        }
    }
}
