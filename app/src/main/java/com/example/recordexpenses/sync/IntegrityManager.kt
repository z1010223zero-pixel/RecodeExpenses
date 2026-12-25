package com.example.recordexpenses.sync

import android.content.Context
import android.net.Uri
import com.example.recordexpenses.BackupArchiveManager
import com.example.recordexpenses.LocalImageStore
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.database.DatabaseProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable
import org.json.JSONArray
import org.json.JSONObject

internal data class BrokenImage(val kind: Char, val owner: Long, val id: Long, val uri: String?, val label: String) {
    val name = BackupArchiveManager.extractFileImageName(uri)
    fun broken(dir: File) = BackupArchiveManager.resolveExportableImageName(uri, dir) == null

    fun remoteName(state: String, rows: Map<String, String>): String {
        val file = checkNotNull(name) { "外部引用无法匹配，请重新选图" }
        val json = JSONObject(state)
        val key = json.keys().asSequence().singleOrNull {
            it.startsWith("$kind:") && json.getJSONArray(it).getLong(0) == owner
        }
        val row = key?.let { rows[it] }
        check(!row.isNullOrEmpty()) { "云端未找到对应记录" }
        val names = JSONArray(row).getJSONArray(0)
        check((0 until names.length()).any { names.getString(it) == file }) { "对应记录未包含此图片" }
        return file
    }
}

internal data class IntegrityReport(val issues: List<BrokenImage>, val count: Int,
    val target: String?, val source: String?, val s3: Boolean, val status: String)

internal class IntegrityManager(private val context: Context) {
    private val db = DatabaseProvider.getDatabase(context)
    private val profile = ProfileStore(context)
    private val dir = File(context.filesDir, "images")
    private val checkpoints = db.syncCheckpointDao()

    private fun existing(cfg: ProfileStore.CloudSyncConfig) =
        listOf(syncScope(cfg), syncScope(cfg, true)).distinct().firstOrNull { checkpoints.read(it) != null }

    fun scan(): IntegrityReport = db.runInTransaction(Callable {
        val cfg = profile.cloudSyncConfig
        val target = if (cfg.isConfigured) syncScope(cfg) else null
        val source = target?.let { existing(cfg) }
        val issues = mutableListOf<BrokenImage>()
        val bills = db.expenseDao().allExpenses.associateBy { it.id }
        val journals = db.journalDao().allJournals.associateBy { it.id }
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val receipts = db.expenseImageDao().allImages
        val pictures = db.journalImageDao().allImages
        for (img in receipts) {
            val bill = bills[img.expenseId] ?: continue
            val item = BrokenImage('e', bill.id, img.id, img.uri,
                "账单 ${bill.date?.let(date::format).orEmpty()} ${bill.category} #${bill.id}")
            if (item.broken(dir)) issues.add(item)
        }
        for (img in pictures) {
            val j = journals[img.journalId] ?: continue
            val item = BrokenImage('j', j.id, img.id, img.uri, "手帐 ${j.journalDate} #${j.id}")
            if (item.broken(dir)) issues.add(item)
        }
        val status = when {
            target == null -> "未配置云同步"
            source == null -> "无本地基线。首次同步空库可直接进行。"
            source != target -> "旧版同步基线，下次同步自动迁移"
            else -> "已有同步基线"
        }
        IntegrityReport(issues, receipts.size + pictures.size, target, source,
            cfg.protocol == ProfileStore.CLOUD_PROTOCOL_S3, status)
    })

    private fun remote(target: String?, action: (ProfileStore.CloudSyncConfig, File, Map<String, String>) -> Unit) {
        val cfg = profile.cloudSyncConfig
        check(cfg.isConfigured && target == syncScope(cfg)) { "云端配置已变更，请重新检查" }
        val password = profile.backupPassword
        require(password.isNotBlank()) { "请设置同步口令" }
        val data = checkNotNull(CloudStorageClient.downloadArchiveIfExists(cfg)) { "未找到同步文件" }
        val stage = File(context.cacheDir, "repair-" + UUID.randomUUID())
        check(stage.mkdir())
        try {
            // Validate in isolation; never install unrelated files or import remote records here.
            val rows = SyncArchive(stage, File(stage, "unused")).unpack(data.bytes, password)
            check(syncScope(profile.cloudSyncConfig) == target) { "云端已切换，请重试" }
            action(cfg, stage, rows)
        } finally {
            stage.deleteRecursively()
        }
    }

    fun bind(target: String?, source: String?, oldKey: String) = synchronized(CloudSyncManager.syncLock) {
        remote(target) { cfg, _, rows ->
            val origin = if (oldKey.isBlank()) source else syncScope(cfg, true, oldKey.trim())
            val scope = syncScope(cfg)
            SyncBook(db, dir, scope, syncScope(cfg, true).takeIf { it != scope }).bind(origin, rows)
        }
    }

    private fun change(item: BrokenImage, replacement: String?) {
        check(item.broken(dir)) { "图片已恢复，请重新检查" }
        val changed = with(item) {
            if (kind == 'e') {
                val dao = db.expenseImageDao()
                if (replacement == null) dao.removeBroken(id, owner, uri)
                else dao.replaceBroken(id, owner, uri, replacement)
            } else {
                val dao = db.journalImageDao()
                if (replacement == null) dao.removeBroken(id, owner, uri)
                else dao.replaceBroken(id, owner, uri, replacement)
            }
        }
        check(changed == 1) { "附件已变更，请重新检查" }
    }

    fun edit(item: BrokenImage, selected: Uri?) = synchronized(CloudSyncManager.syncLock) {
        if (selected == null) return@synchronized change(item, null)
        require(selected.scheme == "content") { "请从系统相册选择图片" }
        val uri = checkNotNull(LocalImageStore.persist(context, selected)) { "图片保存失败" }
        val file = File(checkNotNull(Uri.parse(uri).path))
        try {
            check(file.length() > 0) { "选中的图片为空" }
            change(item, uri)
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun recover(target: String?, item: BrokenImage) = synchronized(CloudSyncManager.syncLock) {
        remote(target) { cfg, stage, rows ->
            db.runInTransaction {
                val source = checkNotNull(existing(cfg)) { "请先确认同步基线" }
                val name = item.remoteName(checkNotNull(checkpoints.read(source)), rows)
                val file = File(dir, name)
                check(!file.exists() || file.isFile && file.length() == 0L) { "本地文件非空，未覆盖" }
                check(dir.isDirectory || dir.mkdirs())
                change(item, Uri.fromFile(file).toString())
                check(File(stage, name).renameTo(file)) { "图片恢复失败" }
            }
        }
    }
}
