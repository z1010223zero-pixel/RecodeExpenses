package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.domain.CloudSyncPolicy
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 整包 ZIP 备份、恢复与多端增量合并管理器（阶段八 & 阶段九）：
 * 将全量账单 CSV（`expenses.csv`）、手帐与灵感 JSON（`journals.json`）以及应用私有图片目录（`images` 目录）
 * 打包为 `.zip` 归档，支持本地文件恢复与云端多设备双向去重合并（Merge Sync）。
 */
class BackupArchiveManager(private val context: Context) {

    data class BackupRestoreSummary(
        val expenseCount: Int,
        val journalCount: Int,
        val imageCount: Int
    )

    private val appContext = context.applicationContext
    private val dataTransferManager = DataTransferManager(appContext)
    private val expenseRepository = ExpenseRepository(appContext)
    private val database = DatabaseProvider.getDatabase(appContext)

    fun exportBackupZip(targetUri: Uri): BackupRestoreSummary {
        val outputStream = appContext.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("无法打开备份输出流")
        val (zipBytes, summary) = buildBackupZipBytes()
        outputStream.use { out ->
            out.write(zipBytes)
            out.flush()
        }
        return summary
    }

    /** 构建内存 ZIP 字节数组（供云同步上传与本地导出共用）。 */
    fun buildBackupZipBytes(): Pair<ByteArray, BackupRestoreSummary> {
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

        val byteOut = ByteArrayOutputStream()
        ZipOutputStream(byteOut).use { zos ->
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
        val summary = BackupRestoreSummary(
            expenseCount = expenseCount,
            journalCount = journals.size,
            imageCount = imageFiles.size
        )
        return byteOut.toByteArray() to summary
    }

    fun restoreBackupZip(sourceUri: Uri): BackupRestoreSummary {
        val inputStream = appContext.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("无法读取备份文件")
        val bytes = inputStream.use { it.readBytes() }
        return mergeFromZipBytes(bytes)
    }

    /**
     * 从 ZIP 字节数组执行智能双向去重合并（多设备云同步核心）：
     * - 仅入库本地尚不存在的账单（按日期+类型+分类+分值金额+备注+账本名计算唯一指纹）
     * - 仅入库本地尚不存在的灵感或更新/合并同日日记
     * - 增量补齐 `images/` 缺失图片文件
     */
    fun mergeFromZipBytes(zipBytes: ByteArray): BackupRestoreSummary {
        val imagesDir = File(appContext.filesDir, "images")
        if (!imagesDir.exists()) {
            imagesDir.mkdirs()
        }

        var csvBytes: ByteArray? = null
        var journalsJsonText: String? = null
        var restoredImages = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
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
                                if (!dest.exists() || dest.length() == 0L) {
                                    FileOutputStream(dest).use { fos -> zis.copyTo(fos) }
                                    restoredImages++
                                }
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val mergedExpenses = csvBytes?.let { mergeExpensesFromCsvBytes(it) } ?: 0
        val mergedJournals = journalsJsonText?.let { mergeJournalsFromJson(it, imagesDir) } ?: 0

        return BackupRestoreSummary(
            expenseCount = mergedExpenses,
            journalCount = mergedJournals,
            imageCount = restoredImages
        )
    }

    private fun mergeExpensesFromCsvBytes(bytes: ByteArray): Int {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val ledgersById = expenseRepository.allLedgers.associateBy({ it.id }, { it.name })
        val existingFingerprints = HashSet<String>()
        for (existing in database.expenseDao().allExpenses) {
            val d = existing.date ?: continue
            val ledgerName = ledgersById[existing.ledgerId] ?: ""
            existingFingerprints.add(
                CloudSyncPolicy.expenseFingerprint(
                    dateFormat.format(d),
                    existing.type,
                    existing.category,
                    existing.amount,
                    existing.note,
                    ledgerName
                )
            )
        }

        val content = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val records = CsvExpenseParser.splitCsvRecords(content)
        if (records.size <= 1) return 0

        val fallbackLedgerId = expenseRepository.resolveWriteLedgerId()
        val toInsert = ArrayList<Expense>()

        for (i in 1 until records.size) {
            val outcome = CsvExpenseParser.parse(records[i])
            if (!outcome.success || outcome.row == null) continue
            val row = outcome.row
            val dateStr = row.date?.let { dateFormat.format(it) } ?: continue
            val ledgerName = row.ledgerName?.trim().takeUnless { it.isNullOrEmpty() }
                ?: (ledgersById[fallbackLedgerId] ?: "")
            val cleanNote = if (row.type == CsvExpenseParser.TYPE_TRANSFER &&
                row.note != null && row.note.startsWith(CsvExpenseParser.TRANSFER_NOTE_PREFIX)
            ) {
                val rest = row.note.substring(CsvExpenseParser.TRANSFER_NOTE_PREFIX.length).trim()
                val spaceIdx = rest.indexOf(' ')
                if (spaceIdx > 0) rest.substring(spaceIdx + 1).trim() else ""
            } else {
                row.note?.trim().orEmpty()
            }
            val category = if (row.type == CsvExpenseParser.TYPE_TRANSFER) "转账" else row.category
            val fp = CloudSyncPolicy.expenseFingerprint(
                dateStr,
                row.type,
                category,
                row.amount,
                cleanNote,
                ledgerName
            )
            if (!existingFingerprints.add(fp)) {
                continue
            }
            val targetLedgerId = resolveOrCreateLedgerId(ledgerName, fallbackLedgerId)
            val exp = Expense(
                category,
                row.amount,
                row.type,
                row.date,
                cleanNote
            )
            exp.ledgerId = targetLedgerId
            if (!row.tags.isNullOrEmpty()) {
                exp.tags = row.tags
            }
            toInsert.add(exp)
        }

        if (toInsert.isNotEmpty()) {
            database.runInTransaction {
                for (exp in toInsert) {
                    database.expenseDao().insertExpense(exp)
                }
            }
        }
        return toInsert.size
    }

    private fun resolveOrCreateLedgerId(name: String, fallbackId: Long): Long {
        if (name.isBlank()) return fallbackId
        val existing = expenseRepository.allLedgers.firstOrNull { it.name == name.trim() }
        if (existing != null) return existing.id
        return try {
            expenseRepository.createLedger(name.trim())
        } catch (_: Exception) {
            fallbackId
        }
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

    private fun mergeJournalsFromJson(jsonText: String, imagesDir: File): Int {
        val existingFingerprints = database.journalDao().allJournals
            .map { CloudSyncPolicy.journalFingerprint(it.journalDate, it.kind, it.content) }
            .toMutableSet()

        val array = JSONArray(jsonText)
        var mergedCount = 0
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

                val fp = CloudSyncPolicy.journalFingerprint(date, kind, content)
                if (!existingFingerprints.add(fp)) {
                    continue
                }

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
                mergedCount++
            }
        }
        return mergedCount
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
