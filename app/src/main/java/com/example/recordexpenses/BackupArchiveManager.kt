package com.example.recordexpenses

import android.content.Context
import android.net.Uri
import com.example.recordexpenses.database.DatabaseProvider
import com.example.recordexpenses.model.Expense
import com.example.recordexpenses.model.ExpenseImage
import com.example.recordexpenses.model.Journal
import com.example.recordexpenses.model.JournalImage
import com.example.recordexpenses.model.Ledger
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.URI
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.Callable
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 本地加密归档与旧版 ZIP 合并恢复；云端使用独立的同步协议。 */
class BackupArchiveManager private constructor(
    private val appContext: Context?,
    private val imagesDir: File,
    private val cacheDir: File,
    private val store: Store
) {

    data class BackupRestoreSummary(
        val expenseCount: Int,
        val journalCount: Int,
        val imageCount: Int,
        val skippedImageCount: Int = 0
    )

    internal interface Store {
        fun <T> runInTransaction(block: () -> T): T
        fun openings(): Map<String, Opening> = emptyMap()
        fun restoreOpenings(books: Map<String, Opening>) { error("此存储不支持资产恢复") }
        fun allExpenses(): List<Expense>
        fun allLedgers(): List<Ledger>
        fun createLedger(name: String): Long
        fun insertExpense(expense: Expense): Long
        fun allExpenseImages(): List<ExpenseImage>
        fun insertExpenseImages(images: List<ExpenseImage>)
        fun allJournals(): List<Journal>
        fun journalImagesByJournalIds(ids: List<Long>): List<JournalImage>
        fun insertJournal(journal: Journal): Long
        fun insertJournalImage(image: JournalImage)
        fun buildFullCsvString(expenses: List<Expense>): String
    }

    private class AndroidStore(appContext: Context) : Store {
        private val dataTransferManager = DataTransferManager(appContext)
        private val expenseRepository = ExpenseRepository(appContext)
        private val database = DatabaseProvider.getDatabase(appContext)

        override fun <T> runInTransaction(block: () -> T): T =
            database.runInTransaction(Callable { block() })

        private val dir = appContext.noBackupFilesDir
        override fun openings() = AssetBooks.load(database, dir)
        override fun restoreOpenings(books: Map<String, Opening>) =
            AssetBooks.restore(database, dir, books, ::createLedger)
        override fun allExpenses(): List<Expense> = database.expenseDao().allExpenses
        override fun allLedgers(): List<Ledger> = expenseRepository.allLedgers
        override fun createLedger(name: String): Long = expenseRepository.createLedger(name)
        override fun insertExpense(expense: Expense): Long = database.expenseDao().insertExpense(expense)
        override fun allExpenseImages(): List<ExpenseImage> = database.expenseImageDao().allImages
        override fun insertExpenseImages(images: List<ExpenseImage>) =
            database.expenseImageDao().insertExpenseImages(images)
        override fun allJournals(): List<Journal> = database.journalDao().allJournals
        override fun journalImagesByJournalIds(ids: List<Long>): List<JournalImage> =
            database.journalImageDao().getByJournalIds(ids)
        override fun insertJournal(journal: Journal): Long = database.journalDao().insertJournal(journal)
        override fun insertJournalImage(image: JournalImage) = database.journalImageDao().insertJournalImage(image)
        override fun buildFullCsvString(expenses: List<Expense>): String =
            dataTransferManager.buildFullCsvString(expenses)
    }

    constructor(context: Context) : this(
        appContext = context.applicationContext,
        imagesDir = File(context.applicationContext.filesDir, "images"),
        cacheDir = context.applicationContext.cacheDir,
        store = AndroidStore(context.applicationContext)
    )

    internal constructor(imagesDir: File, cacheDir: File, store: Store) : this(
        appContext = null,
        imagesDir = imagesDir,
        cacheDir = cacheDir,
        store = store
    )

    fun exportBackupZip(targetUri: Uri): BackupRestoreSummary {
        val context = checkNotNull(appContext) { "BackupArchiveManager requires Context for Uri export" }
        val password = ProfileStore(context).backupPassword
        require(password.isNotBlank()) { "请先设置备份口令" }
        // 先完成加密再打开目标文件，避免源图缺失或本机空间不足时截断已有备份。
        val temp = File.createTempFile("export-", ".rebk", cacheDir)
        try {
            val summary = writeVerified(temp, password)
            val output = context.contentResolver.openOutputStream(targetUri, "wt")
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
        var skipped = 0
        store.runInTransaction {
            val expenses = store.allExpenses()
            expenseCount = expenses.size
            val ledgers = store.allLedgers().associate { it.id to it.name }
            val receipts = store.allExpenseImages().groupBy { it.expenseId }
            val details = JSONArray()
            val sanitizedExpenses = ArrayList<Expense>(expenses.size)
            for (exp in expenses) {
                val files = receipts[exp.id].orEmpty().mapNotNull {
                    resolveExportableImageName(it.uri, imagesDir).also { name -> if (name == null) skipped++ }
                }
                names.addAll(files)
                val target = resolveTransferTargetName(exp, ledgers)
                val resolvedTime = resolveExpenseTimestamp(exp)
                sanitizedExpenses.add(sanitizeExpenseForCsv(exp, resolvedTime, target))
                details.put(JSONObject().apply {
                    put("target", target)
                    put("account", exp.accountName.orEmpty())
                    put("note", exp.note.orEmpty())
                    put("time", resolvedTime)
                    put("receipts", JSONArray(files))
                })
            }
            val journals = store.allJournals()
            journalCount = journals.size
            val images = journals.map { it.id }.chunked(900)
                .flatMap { store.journalImagesByJournalIds(it) }
            val validJournalImages = linkedMapOf<Long, MutableList<Pair<JournalImage, String>>>()
            for (img in images) {
                val fileName = resolveExportableImageName(img.uri, imagesDir)
                if (fileName == null) {
                    skipped++
                    continue
                }
                names.add(fileName)
                validJournalImages.getOrPut(img.journalId) { mutableListOf() }.add(img to fileName)
            }
            texts[ENTRY_EXPENSES_CSV] = store.buildFullCsvString(sanitizedExpenses).toByteArray()
            texts[ENTRY_JOURNALS_JSON] = buildJournalsJson(journals, validJournalImages).toByteArray()
            val openings = store.openings()
            if (openings.isNotEmpty()) texts[AssetBooks.ENTRY] = AssetBooks.encode(openings).toByteArray()
            texts[ENTRY_DETAILS] = details.toString().toByteArray()
        }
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
            imageCount = imageFiles.size,
            skippedImageCount = skipped
        )
    }

    private fun sanitizeExpenseForCsv(exp: Expense, resolvedTime: Long, resolvedTarget: String): Expense {
        val copy = Expense(
            exp.ledgerId,
            exp.category,
            exp.amount,
            exp.type,
            exp.date ?: Date(resolvedTime),
            exp.note,
            exp.accountName,
            exp.source,
            exp.status,
            exp.createdAt,
            exp.updatedAt
        )
        copy.id = exp.id
        copy.amountCents = exp.amountCents
        copy.tags = exp.tags
        copy.toLedgerId = if (exp.type == CsvExpenseParser.TYPE_TRANSFER && resolvedTarget.isNotEmpty()) {
            exp.toLedgerId
        } else {
            null
        }
        return copy
    }

    fun restoreBackupZip(sourceUri: Uri): BackupRestoreSummary {
        val context = checkNotNull(appContext) { "BackupArchiveManager requires Context for Uri restore" }
        val inputStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("无法读取备份文件")
        return inputStream.buffered().use { input ->
            input.mark(8)
            val header = ByteArray(8)
            java.io.DataInputStream(input).readFully(header)
            input.reset()
            if (header.contentEquals(BackupCipher.streamMagic)) {
                val password = ProfileStore(context).backupPassword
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
                mergeFromZipBytes(if (legacy) bytes else BackupCipher.decrypt(bytes, ProfileStore(context).backupPassword))
            }
        }
    }

    internal fun mergeFromZipBytes(zipBytes: ByteArray) = mergeStaged { stage ->
        ArchiveIO.unpack(zipBytes) { File(stage, it).outputStream() }
    }

    private fun mergeStaged(unpack: (File) -> Map<String, String>): BackupRestoreSummary {
        val stage = File(cacheDir, "restore-" + UUID.randomUUID())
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
                val safeName = ArchiveIO.imageName(name)
                val src = requireNotNull(available[safeName]) { "备份缺少引用的图片" }
                val dest = File(imagesDir, safeName)
                if (!validated.add(safeName)) return toFileUriString(dest)
                require(src.length() > 0) { "备份图片为空" }
                if (!dest.exists()) {
                    check(src.renameTo(dest)) { "无法恢复图片" }
                    added.add(dest)
                } else {
                    require(src.length() == dest.length() && digest(src).contentEquals(digest(dest))) {
                        "图片文件名冲突，恢复已取消"
                    }
                }
                return toFileUriString(dest)
            }
            var expenses = 0
            var journalCount = 0
            store.runInTransaction {
                expenses = mergeExpenses(records.drop(1), details, available.keys, ::imageUri)
                texts[AssetBooks.ENTRY]?.let { store.restoreOpenings(AssetBooks.decode(it)) }
                journalCount = mergeJournals(journals, available.keys, ::imageUri)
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

    private fun mergeExpenses(
        records: List<String>,
        details: JSONArray?,
        availableImages: Set<String>,
        imageUri: (String) -> String
    ): Int {
        val ledgers = store.allLedgers().associate { it.name to it.id }.toMutableMap()
        val ledgerNamesById = ledgers.entries.associate { (name, id) -> id to name }
        fun resolve(name: String) = ledgers.getOrPut(name) {
            require(name.isNotBlank()) { "账本名为空" }
            store.createLedger(name)
        }
        val images = store.allExpenseImages().groupBy { it.expenseId }
        // 消耗本地匹配次数，而非集合去重：同秒同金额的两笔合法消费都要保留。
        fun key(exp: Expense, files: List<String>, targetLedgerId: Long? = exp.toLedgerId): List<Any?> = listOf(
            resolveExpenseTimestamp(exp) / 1000, exp.type, exp.category, exp.amount, exp.note.orEmpty().trim(),
            exp.ledgerId, targetLedgerId, exp.tags.orEmpty().trim(),
            if (details != null) exp.accountName.orEmpty() else "",
            if (details != null) files else emptyList<String>()
        )
        val counts = store.allExpenses().groupingBy { exp ->
            val normalizedTargetId = if (exp.type == CsvExpenseParser.TYPE_TRANSFER &&
                resolveTransferTargetName(exp, ledgerNamesById).isEmpty()
            ) null else exp.toLedgerId
            val matchedFiles = images[exp.id].orEmpty().mapNotNull {
                matchedImageName(it.uri, availableImages)
            }
            key(exp, matchedFiles, normalizedTargetId)
        }.eachCount().toMutableMap()
        var inserted = 0
        records.forEachIndexed { index, line ->
            val row = requireNotNull(CsvExpenseParser.parse(line).row) { "备份账单第 ${index + 2} 行无效" }
            val meta = details?.getJSONObject(index)
            val date = if (meta == null) row.date else Date(meta.getLong("time"))
            val note = if (meta != null && meta.has("note")) meta.optString("note", "") else row.note
            val exp = Expense(row.category, row.amount, row.type, date, note)
            exp.ledgerId = resolve(row.ledgerName)
            exp.tags = row.tags
            exp.accountName = meta?.optString("account", "").orEmpty()
            if (row.type == CsvExpenseParser.TYPE_TRANSFER) {
                val target = if (meta != null) meta.optString("target", "").trim() else {
                    require(row.note.startsWith(CsvExpenseParser.TRANSFER_NOTE_PREFIX)) { "旧备份转账缺少目标" }
                    val text = row.note.removePrefix(CsvExpenseParser.TRANSFER_NOTE_PREFIX)
                    val name = ledgers.keys.filter { text == it || text.startsWith("$it ") }.singleOrNull()
                        ?: text.takeIf { it.isNotBlank() && ' ' !in it }
                        ?: error("旧备份的转账目标不明确，请先建立对应账本")
                    exp.note = text.removePrefix(name).trim()
                    name
                }
                if (target.isNotEmpty()) {
                    exp.toLedgerId = resolve(target)
                    require(exp.toLedgerId != exp.ledgerId) { "转入、转出账本不能相同" }
                } else {
                    exp.toLedgerId = null
                }
            }
            val names = meta?.optJSONArray("receipts")
            val files = List(names?.length() ?: 0) { names!!.getString(it) }
            val uris = files.map(imageUri)
            val fingerprint = key(exp, files)
            val remaining = counts[fingerprint] ?: 0
            if (remaining > 0) {
                counts[fingerprint] = remaining - 1
            } else {
                val id = store.insertExpense(exp)
                if (uris.isNotEmpty()) store.insertExpenseImages(
                    uris.mapIndexed { order, uri -> ExpenseImage(id, uri, order, "") }
                )
                inserted++
            }
        }
        return inserted
    }

    private fun buildJournalsJson(
        journals: List<Journal>,
        imagesByJournal: Map<Long, List<Pair<JournalImage, String>>>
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
            for ((img, fileName) in imagesByJournal[j.id].orEmpty()) {
                val rawUri = img.uri ?: continue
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

    private fun matchedImageName(uri: String?, availableImages: Set<String>): String? {
        val name = extractFileImageName(uri) ?: return null
        return if (resolveExportableImageName(uri, imagesDir) != null || name in availableImages) name else null
    }

    private fun mergeJournals(
        array: JSONArray,
        availableImages: Set<String>,
        imageUri: (String) -> String
    ): Int {
        val existing = store.allJournals()
        val images = existing.map { it.id }.chunked(900)
            .flatMap { store.journalImagesByJournalIds(it) }.groupBy { it.journalId }
        val counts = existing.groupingBy { j ->
            val matchedUris = images[j.id].orEmpty().mapNotNull { img ->
                matchedImageName(img.uri, availableImages)?.let { toFileUriString(File(imagesDir, it)) }
            }
            listOf(j.journalDate, j.kind, j.mood.orEmpty(), j.content.orEmpty(), matchedUris)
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
            val id = store.insertJournal(
                Journal(date, kind, mood, content, created, obj.optString("updatedAt"))
            )
            uris.forEachIndexed { k, uri ->
                val img = imgs.getJSONObject(k)
                store.insertJournalImage(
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

        private val CREATED_AT_PATTERNS = listOf(
            "yyyy-MM-dd HH:mm:ss" to false,
            "yyyy-MM-dd HH:mm" to false,
            "yyyy-MM-dd" to false,
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" to true,
            "yyyy-MM-dd'T'HH:mm:ss'Z'" to true,
            "yyyy-MM-dd'T'HH:mm:ss" to false
        )

        /** 确定性解析账单时间戳：优先 `exp.date`，为空时回退正数 `exp.createdAt`，否则 `0L`。 */
        internal fun resolveExpenseTimestamp(exp: Expense): Long {
            exp.date?.let { return it.time }
            val raw = exp.createdAt?.trim().orEmpty()
            if (raw.isEmpty()) return 0L
            raw.toLongOrNull()?.let { numeric ->
                return if (numeric > 0L) numeric else 0L
            }
            for ((pattern, utc) in CREATED_AT_PATTERNS) {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                    if (utc) timeZone = TimeZone.getTimeZone("UTC")
                }
                val pos = ParsePosition(0)
                val parsed = fmt.parse(raw, pos)
                if (parsed != null && pos.index == raw.length) {
                    return if (parsed.time > 0L) parsed.time else 0L
                }
            }
            return 0L
        }

        /** 解析转账目标账本名；目标缺失、无效或自转账时静默降级为空串。 */
        internal fun resolveTransferTargetName(exp: Expense, ledgers: Map<Long, String>): String {
            if (exp.type != CsvExpenseParser.TYPE_TRANSFER) return ""
            val targetId = exp.toLedgerId ?: return ""
            if (targetId == exp.ledgerId) return ""
            return ledgers[targetId].orEmpty()
        }

        /** 提取合法 `file://` 图片的文件名；非 `file://`、空值或非法文件名返回 null。 */
        internal fun extractFileImageName(uri: String?): String? {
            val raw = uri?.trim().orEmpty()
            if (raw.isEmpty()) return null
            val parsed = try {
                URI(raw)
            } catch (_: Exception) {
                return null
            }
            if (!"file".equals(parsed.scheme, ignoreCase = true)) return null
            val path = parsed.path?.trimEnd('/') ?: return null
            val segment = path.substringAfterLast('/')
            if (segment.isEmpty()) return null
            return try {
                ArchiveIO.imageName(segment)
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        /** 仅保留 `imagesDir` 内实际存在、非空且可读的本地图片文件名，避免缺失图或 `content://` 中断整库归档。 */
        internal fun resolveExportableImageName(uri: String?, imagesDir: File): String? {
            val name = extractFileImageName(uri) ?: return null
            val file = File(imagesDir, name)
            return if (file.isFile && file.length() > 0L && file.canRead()) name else null
        }

        internal fun toFileUriString(file: File): String = try {
            Uri.fromFile(file).toString()
        } catch (_: RuntimeException) {
            // 纯 JVM 单元测试环境中 android.net.Uri 为未实现桩，回退为等价的 file:/// URI。
            URI("file", "", file.toURI().path, null).toASCIIString()
        }
    }
}
