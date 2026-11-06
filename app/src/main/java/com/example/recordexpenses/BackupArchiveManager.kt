package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 整包 ZIP 备份与恢复管理器（阶段八）：
 * 将全量账单 CSV（`expenses.csv`）、手帐与灵感 JSON（`journals.json`）以及应用私有图片目录（`images` 目录）
 * 一键打包导出为单个 `.zip` 归档，并支持跨设备完整恢复（自动重映射本地图片 `file://` 路径）。
 */
class BackupArchiveManager(private val context: Context) {

    data class BackupRestoreSummary(
        val expenseCount: Int,
        val journalCount: Int,
        val imageCount: Int
    )

    private val appContext = context.applicationContext
    private val dataTransferManager = DataTransferManager(appContext)
    private val database = DatabaseProvider.getDatabase(appContext)

    fun exportBackupZip(targetUri: Uri): BackupRestoreSummary {
        val outputStream = appContext.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("无法打开备份输出流")

        val csvContent = dataTransferManager.buildFullCsvString()
        val expenseCount = maxOf(csvContent.lines().filter { it.isNotBlank() }.size - 1, 0)
        val journals = database.journalDao().allJournals
        val journalIds = journals.map { it.id }
        val imagesByJournal = if (journalIds.isEmpty()) {
            emptyMap()
        } else {
            database.journalImageDao().getByJournalIds(journalIds).groupBy { it.journalId }
        }

        val journalsJson = buildJournalsJson(journals, imagesByJournal)
        val imagesDir = File(appContext.filesDir, "images")
        val imageFiles = imagesDir.listFiles()?.filter { it.isFile } ?: emptyList()

        ZipOutputStream(outputStream.buffered()).use { zos ->
            zos.putNextEntry(ZipEntry(ENTRY_EXPENSES_CSV))
            zos.write(csvContent.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry(ENTRY_JOURNALS_JSON))
            zos.write(journalsJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for (imgFile in imageFiles) {
                zos.putNextEntry(ZipEntry("images/${imgFile.name}"))
                FileInputStream(imgFile).use { fis -> fis.copyTo(zos) }
                zos.closeEntry()
            }
            zos.flush()
        }
        return BackupRestoreSummary(
            expenseCount = expenseCount,
            journalCount = journals.size,
            imageCount = imageFiles.size
        )
    }

    fun restoreBackupZip(sourceUri: Uri): BackupRestoreSummary {
        val inputStream = appContext.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("无法读取备份文件")

        val imagesDir = File(appContext.filesDir, "images")
        if (!imagesDir.exists()) {
            imagesDir.mkdirs()
        }

        var csvBytes: ByteArray? = null
        var journalsJsonText: String? = null
        var restoredImages = 0

        ZipInputStream(inputStream.buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    when {
                        name == ENTRY_EXPENSES_CSV -> {
                            csvBytes = readEntryBytes(zis)
                        }
                        name == ENTRY_JOURNALS_JSON -> {
                            journalsJsonText = String(readEntryBytes(zis), Charsets.UTF_8)
                        }
                        name.startsWith("images/") -> {
                            val fileName = File(name).name
                            if (fileName.isNotEmpty()) {
                                val dest = File(imagesDir, fileName)
                                FileOutputStream(dest).use { fos -> zis.copyTo(fos) }
                                restoredImages++
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val importedExpenses = csvBytes?.let { dataTransferManager.importFromCsvBytes(it) } ?: 0
        val importedJournals = journalsJsonText?.let { restoreJournalsFromJson(it, imagesDir) } ?: 0

        return BackupRestoreSummary(
            expenseCount = importedExpenses,
            journalCount = importedJournals,
            imageCount = restoredImages
        )
    }

    private fun buildJournalsJson(
        journals: List<Journal>,
        imagesByJournal: Map<Long, List<JournalImage>>
    ): String {
        val array = JSONArray()
        for (j in journals) {
            val obj = JSONObject()
            obj.put("journalDate", j.journalDate ?: "")
            obj.put("kind", j.kind ?: Journal.KIND_DIARY)
            obj.put("mood", j.mood ?: "")
            obj.put("content", j.content ?: "")
            obj.put("createdAt", j.createdAt ?: "")
            obj.put("updatedAt", j.updatedAt ?: "")
            val imgs = JSONArray()
            for (img in imagesByJournal[j.id].orEmpty()) {
                val rawUri = img.uri ?: continue
                val fileName = if (rawUri.startsWith("file:")) {
                    Uri.parse(rawUri).lastPathSegment ?: ""
                } else {
                    ""
                }
                val imgObj = JSONObject()
                imgObj.put("uri", rawUri)
                imgObj.put("fileName", fileName)
                imgObj.put("sortOrder", img.sortOrder)
                imgObj.put("createdAt", img.createdAt ?: "")
                imgs.put(imgObj)
            }
            obj.put("images", imgs)
            array.put(obj)
        }
        return array.toString()
    }

    private fun restoreJournalsFromJson(jsonText: String, imagesDir: File): Int {
        val array = JSONArray(jsonText)
        var restored = 0
        database.runInTransaction {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val date = obj.optString("journalDate", "")
                val kind = obj.optString("kind", Journal.KIND_DIARY)
                val mood = obj.optString("mood", "")
                val content = obj.optString("content", "")
                val createdAt = obj.optString("createdAt", "")
                val updatedAt = obj.optString("updatedAt", "")
                if (date.isEmpty()) continue

                val journalId = database.journalDao().insertJournal(
                    Journal(date, kind, mood, content, createdAt, updatedAt)
                )
                val imgs = obj.optJSONArray("images")
                if (imgs != null) {
                    for (k in 0 until imgs.length()) {
                        val imgObj = imgs.optJSONObject(k) ?: continue
                        val fileName = imgObj.optString("fileName", "")
                        val resolvedUri = if (fileName.isNotEmpty()) {
                            val localFile = File(imagesDir, fileName)
                            if (localFile.exists()) Uri.fromFile(localFile).toString()
                            else imgObj.optString("uri", "")
                        } else {
                            imgObj.optString("uri", "")
                        }
                        if (resolvedUri.isNotEmpty()) {
                            database.journalImageDao().insertJournalImage(
                                JournalImage(
                                    journalId,
                                    resolvedUri,
                                    imgObj.optInt("sortOrder", k),
                                    imgObj.optString("createdAt", createdAt)
                                )
                            )
                        }
                    }
                }
                restored++
            }
        }
        return restored
    }

    private fun readEntryBytes(zis: ZipInputStream): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(4096)
        var n: Int
        while (zis.read(chunk).also { n = it } != -1) {
            buffer.write(chunk, 0, n)
        }
        return buffer.toByteArray()
    }

    companion object {
        private const val ENTRY_EXPENSES_CSV = "expenses.csv"
        private const val ENTRY_JOURNALS_JSON = "journals.json"
    }
}
