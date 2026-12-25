package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import org.json.JSONArray
import org.json.JSONObject
import com.example.recordexpenses.model.ExpenseImage
import java.util.Date
import java.util.UUID
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 本地加密归档与旧版 ZIP 合并恢复；云端使用独立的同步协议。 */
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
        val password = ProfileStore(appContext).backupPassword
        require(password.isNotBlank()) { "请先设置备份口令" }
        // 先完成加密再打开目标文件，避免源图缺失或本机空间不足时截断已有备份。
        val temp = File.createTempFile("export-", ".rebk", appContext.cacheDir)
        try {
            val summary = writeVerified(temp, password)
            val output = appContext.contentResolver.openOutputStream(targetUri, "wt")
                ?: error("无法打开备份输出流")
            output.use { out -> temp.inputStream().use { it.copyTo(out) } }
            return summary
        } finally {
            temp.delete()
        }
    }

    internal fun writeVerified(temp: File, password: String): BackupRestoreSummary {
        val expected = mutableMapOf<String, ByteArray>()
        val summary = temp.outputStream().buffered().use {
            writeZip(BackupCipher.encryptingStream(it, password), ArchiveIO.MAX_LOCAL, expected)
        }
        verifyExport(temp, password, expected, summary)
        return summary
    }

    internal fun buildBackupZipBytes(): Pair<ByteArray, BackupRestoreSummary> {
        val out = ByteArrayOutputStream()
        val summary = writeZip(out, ArchiveIO.MAX_TOTAL)
        require(out.size() <= ArchiveIO.MAX_ZIP)
        return out.toByteArray() to summary
    }

    // Read the authenticated archive through the restore parser without merging into the live database.
    private fun verifyExport(file: File, password: String, expected: Map<String, ByteArray>, summary: BackupRestoreSummary) {
        var images = 0
        val texts = file.inputStream().buffered().use { input ->
            BackupCipher.decryptingStream(input, password).use { plain ->
                ArchiveIO.unpackStream(plain) {
                    images++
                    object : OutputStream() {
                        override fun write(b: Int) = Unit
                        override fun write(b: ByteArray, off: Int, len: Int) = Unit
                    }
                }
            }
        }
        check(images == summary.imageCount && texts.keys == expected.keys)
        texts.forEach { (name, text) ->
            val digest = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
            check(digest.contentEquals(expected.getValue(name))) { "备份内容校验失败" }
        }
        val rows = CsvExpenseParser.splitCsvRecords(texts.getValue(ENTRY_EXPENSES_CSV).removePrefix("\uFEFF"))
        check(rows.size == summary.expenseCount + 1 && rows.drop(1).all { CsvExpenseParser.parse(it).row != null }) {
            "备份账单无法完整读取"
        }
        check(JSONArray(texts.getValue(ENTRY_DETAILS)).length() == summary.expenseCount)
        check(JSONArray(texts.getValue(ENTRY_JOURNALS_JSON)).length() == summary.journalCount)
        texts[AssetBooks.ENTRY]?.let { AssetBooks.decode(it) }
    }

    private fun writeZip(output: OutputStream, maxTotal: Int,
                         expected: MutableMap<String, ByteArray>? = null): BackupRestoreSummary {
        val texts = linkedMapOf<String, ByteArray>()
        val names = linkedSetOf<String>()
        var expenseCount = 0
        var journalCount = 0
        database.runInTransaction {
            val expenses = database.expenseDao().allExpenses
            expenseCount = expenses.size
            val ledgers = expenseRepository.allLedgers.associate { it.id to it.name }
            val receipts = database.expenseImageDao().allImages.groupBy { it.expenseId }
            val details = JSONArray()
            for (exp in expenses) {
                val files = receipts[exp.id].orEmpty().map { localName(it.uri) }
                names.addAll(files)
                val target = if (exp.type == CsvExpenseParser.TYPE_TRANSFER) {
                    requireNotNull(ledgers[exp.toLedgerId]) { "转账目标账本不存在" }
                } else ""
                details.put(JSONObject().apply {
                    put("target", target)
                    put("account", exp.accountName.orEmpty())
                    put("note", exp.note.orEmpty())
                    put("time", requireNotNull(exp.date).time)
                    put("receipts", JSONArray(files))
                })
            }
            val journals = database.journalDao().allJournals
            journalCount = journals.size
            val images = journals.map { it.id }.chunked(900)
                .flatMap { database.journalImageDao().getByJournalIds(it) }
            images.forEach { names.add(localName(it.uri)) }
            texts[ENTRY_EXPENSES_CSV] = dataTransferManager.buildFullCsvString(expenses).toByteArray()
            texts[ENTRY_JOURNALS_JSON] = buildJournalsJson(journals, images.groupBy { it.journalId }).toByteArray()
            val openings = AssetBooks.load(database, appContext.noBackupFilesDir)
            if (openings.isNotEmpty()) texts[AssetBooks.ENTRY] = AssetBooks.encode(openings).toByteArray()
            texts[ENTRY_DETAILS] = details.toString().toByteArray()
        }
        val imagesDir = File(appContext.filesDir, "images")
        val imageFiles = names.map { File(imagesDir, it) }
        require(imageFiles.all { it.isFile && it.length() > 0 }) { "图片缺失，未生成不完整备份" }
        require(names.size + texts.size <= 4096 && texts.values.all { it.size <= ArchiveIO.MAX_TEXT }
            && texts.values.sumOf { it.size } + imageFiles.sumOf { it.length() } <= maxTotal) {
            "备份内容超过限制，请分批导出 CSV"
        }
        var remaining = maxTotal - texts.values.sumOf { it.size }
        ZipOutputStream(output).use { zos ->
            for ((name, data) in texts) {
                expected?.put(name, java.security.MessageDigest.getInstance("SHA-256").digest(data))
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
            for (imgFile in imageFiles) {
                zos.putNextEntry(ZipEntry("images/${imgFile.name}"))
                remaining -= FileInputStream(imgFile).use { fis -> ArchiveIO.copy(fis, zos, remaining) }
                zos.closeEntry()
            }
            zos.flush()
        }
        return BackupRestoreSummary(
            expenseCount = expenseCount,
            journalCount = journalCount,
            imageCount = imageFiles.size
        )
    }

    private fun localName(uri: String): String {
        val parsed = Uri.parse(uri)
        require(parsed.scheme == "file") { "图片还未保存到本地" }
        return ArchiveIO.imageName(requireNotNull(parsed.lastPathSegment))
    }

    fun restoreBackupZip(sourceUri: Uri): BackupRestoreSummary {
        val inputStream = appContext.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("无法读取备份文件")
        return inputStream.buffered().use { input ->
            input.mark(8)
            val header = ByteArray(8)
            java.io.DataInputStream(input).readFully(header)
            input.reset()
            if (header.contentEquals(BackupCipher.streamMagic)) {
                val password = ProfileStore(appContext).backupPassword
                mergeStaged { stage ->
                    try {
                        BackupCipher.decryptingStream(input, password).use { plain ->
                            ArchiveIO.unpackStream(plain) { File(stage, it).outputStream() }
                        }
                    } catch (e: IOException) {
                        throw IllegalArgumentException("恢复失败，请检查口令、文件完整性和可用空间", e)
                    }
                }
            } else {
                val bytes = ArchiveIO.read(input, BackupCipher.MAX_BYTES)
                val legacy = header[0] == 80.toByte() && header[1] == 75.toByte()
                mergeFromZipBytes(if (legacy) bytes else BackupCipher.decrypt(bytes, ProfileStore(appContext).backupPassword))
            }
        }
    }

    internal fun mergeFromZipBytes(zipBytes: ByteArray) = mergeStaged { stage ->
        ArchiveIO.unpack(zipBytes) { File(stage, it).outputStream() }
    }

    private fun mergeStaged(unpack: (File) -> Map<String, String>): BackupRestoreSummary {
        val imagesDir = File(appContext.filesDir, "images")
        val stage = File(appContext.cacheDir, "restore-" + UUID.randomUUID())
        check(stage.mkdir())
        val added = mutableListOf<File>()
        try {
            val texts = unpack(stage)
            val records = CsvExpenseParser.splitCsvRecords(texts.getValue(ENTRY_EXPENSES_CSV).removePrefix("\uFEFF"))
            require(records.firstOrNull() == "日期,分类,类型,金额,备注,账本,标签") { "备份账单表头无效" }
            val details = texts[ENTRY_DETAILS]?.let { JSONArray(it) }
            require(details == null || details.length() == records.size - 1) { "账单与票据索引不一致" }
            val journals = JSONArray(texts.getValue(ENTRY_JOURNALS_JSON))
            check(imagesDir.isDirectory || imagesDir.mkdirs())
            val available = stage.listFiles().orEmpty().associateBy { it.name }
            val validated = mutableSetOf<String>()
            fun imageUri(name: String): String {
                val src = requireNotNull(available[ArchiveIO.imageName(name)]) { "备份缺少引用的图片" }
                val dest = File(imagesDir, name)
                if (!validated.add(name)) return Uri.fromFile(dest).toString()
                require(src.length() > 0) { "备份图片为空" }
                if (!dest.exists()) {
                    check(src.renameTo(dest)) { "无法恢复图片" }
                    added.add(dest)
                } else {
                    require(src.length() == dest.length() && digest(src).contentEquals(digest(dest))) {
                        "图片文件名冲突，恢复已取消"
                    }
                }
                return Uri.fromFile(dest).toString()
            }
            var expenses = 0
            var journalCount = 0
            database.runInTransaction {
                expenses = mergeExpenses(records.drop(1), details, ::imageUri)
                texts[AssetBooks.ENTRY]?.let {
                    AssetBooks.restore(database, appContext.noBackupFilesDir, AssetBooks.decode(it)) { name ->
                        expenseRepository.createLedger(name)
                    }
                }
                journalCount = mergeJournals(journals, ::imageUri)
            }
            return BackupRestoreSummary(expenses, journalCount, added.size)
        } catch (error: Exception) {
            added.forEach { it.delete() }
            throw error
        } finally {
            stage.deleteRecursively()
        }
    }

    private fun digest(file: File): ByteArray {
        val hash = java.security.MessageDigest.getInstance("SHA-256")
        file.forEachBlock { bytes, count -> hash.update(bytes, 0, count) }
        return hash.digest()
    }

    private fun mergeExpenses(records: List<String>, details: JSONArray?, imageUri: (String) -> String): Int {
        val ledgers = expenseRepository.allLedgers.associate { it.name to it.id }.toMutableMap()
        fun resolve(name: String) = ledgers.getOrPut(name) {
            require(name.isNotBlank()) { "账本名为空" }
            expenseRepository.createLedger(name)
        }
        val images = database.expenseImageDao().allImages.groupBy { it.expenseId }
        // 消耗本地匹配次数，而非集合去重：同秒同金额的两笔合法消费都要保留。
        fun key(exp: Expense, files: List<String>): List<Any?> = listOf(
            exp.date.time / 1000, exp.type, exp.category, exp.amount, exp.note.orEmpty().trim(),
            exp.ledgerId, exp.toLedgerId, exp.tags.orEmpty().trim(),
            if (details != null) exp.accountName.orEmpty() else "",
            if (details != null) files else emptyList<String>()
        )
        val counts = database.expenseDao().allExpenses.groupingBy { exp ->
            key(exp, images[exp.id].orEmpty().map { Uri.parse(it.uri).lastPathSegment.orEmpty() })
        }.eachCount().toMutableMap()
        var inserted = 0
        records.forEachIndexed { index, line ->
            val row = requireNotNull(CsvExpenseParser.parse(line).row) { "备份账单第 ${index + 2} 行无效" }
            val meta = details?.getJSONObject(index)
            val date = if (meta == null) row.date else Date(meta.getLong("time"))
            val exp = Expense(row.category, row.amount, row.type, date, meta?.getString("note") ?: row.note)
            exp.ledgerId = resolve(row.ledgerName)
            exp.tags = row.tags
            exp.accountName = meta?.getString("account").orEmpty()
            if (row.type == CsvExpenseParser.TYPE_TRANSFER) {
                val target = if (meta != null) meta.getString("target") else {
                    require(row.note.startsWith(CsvExpenseParser.TRANSFER_NOTE_PREFIX)) { "旧备份转账缺少目标" }
                    val text = row.note.removePrefix(CsvExpenseParser.TRANSFER_NOTE_PREFIX)
                    val name = ledgers.keys.filter { text == it || text.startsWith("$it ") }.singleOrNull()
                        ?: text.takeIf { it.isNotBlank() && ' ' !in it }
                        ?: error("旧备份的转账目标不明确，请先建立对应账本")
                    exp.note = text.removePrefix(name).trim()
                    name
                }
                exp.toLedgerId = resolve(target)
                require(exp.toLedgerId != exp.ledgerId) { "转入、转出账本不能相同" }
            }
            val names = meta?.getJSONArray("receipts")
            val files = List(names?.length() ?: 0) { names!!.getString(it) }
            val uris = files.map(imageUri)
            val fingerprint = key(exp, files)
            val remaining = counts[fingerprint] ?: 0
            if (remaining > 0) {
                counts[fingerprint] = remaining - 1
            } else {
                val id = database.expenseDao().insertExpense(exp)
                if (uris.isNotEmpty()) database.expenseImageDao().insertExpenseImages(
                    uris.mapIndexed { order, uri -> ExpenseImage(id, uri, order, "") }
                )
                inserted++
            }
        }
        return inserted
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

    private fun mergeJournals(array: JSONArray, imageUri: (String) -> String): Int {
        val existing = database.journalDao().allJournals
        val images = existing.map { it.id }.chunked(900)
            .flatMap { database.journalImageDao().getByJournalIds(it) }.groupBy { it.journalId }
        val counts = existing.groupingBy { j ->
            listOf(j.journalDate, j.kind, j.mood.orEmpty(), j.content.orEmpty(),
                images[j.id].orEmpty().map { it.uri })
        }.eachCount().toMutableMap()
        var merged = 0
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val date = obj.getString("journalDate")
            val kind = obj.getString("kind")
            val mood = obj.optString("mood")
            val content = obj.getString("content")
            val created = obj.optString("createdAt")
            require(date.isNotBlank() && kind.isNotBlank()) { "手帐记录无效" }
            val imgs = obj.getJSONArray("images")
            val uris = List(imgs.length()) { imageUri(imgs.getJSONObject(it).getString("fileName")) }
            val key = listOf(date, kind, mood, content, uris)
            val remaining = counts[key] ?: 0
            if (remaining > 0) {
                counts[key] = remaining - 1
                continue
            }
            val id = database.journalDao().insertJournal(
                Journal(date, kind, mood, content, created, obj.optString("updatedAt"))
            )
            uris.forEachIndexed { k, uri ->
                val img = imgs.getJSONObject(k)
                database.journalImageDao().insertJournalImage(
                    JournalImage(id, uri, img.optInt("sortOrder", k), img.optString("createdAt", created))
                )
            }
            merged++
        }
        return merged
    }

    companion object {
        private const val ENTRY_DETAILS = "expenses-v2.json"
        private const val ENTRY_EXPENSES_CSV = "expenses.csv"
        private const val ENTRY_JOURNALS_JSON = "journals.json"
    }
}
