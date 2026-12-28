package com.example.recordexpenses.sync

import android.content.Context
import com.example.recordexpenses.BackupCipher
import com.example.recordexpenses.database.DatabaseProvider
import java.io.File
import java.util.UUID
import com.example.recordexpenses.Opening
import com.example.recordexpenses.ProfileStore
import com.example.recordexpenses.widget.QuickRecordWidgetProvider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun syncScope(config: ProfileStore.CloudSyncConfig, legacy: Boolean = false,
                       username: String = config.username): String {
    // S3 access keys rotate independently of the object; WebDAV users can have distinct roots.
    val account = if (!legacy && config.protocol == ProfileStore.CLOUD_PROTOCOL_S3) null else username
    return SyncMerge.hash(org.json.JSONArray(listOf(config.protocol, config.endpoint.trimEnd('/'),
        account, config.bucket, config.remotePath.trimStart('/'))).toString())
}

/** 串行执行手动和后台同步；网络传输不持有 Room 事务。 */
class CloudSyncManager(context: Context) {

    companion object {
        internal val syncLock = Any()

        internal fun encodeOpening(opening: Opening): String {
            val sortedCents = org.json.JSONObject()
            opening.cents.keys.sorted().forEach { acct ->
                sortedCents.put(acct, opening.cents.getValue(acct))
            }
            return org.json.JSONObject()
                .put("default", opening.fallback)
                .put("cents", sortedCents)
                .toString()
        }

        internal fun decodeOpening(json: String): Opening {
            val obj = org.json.JSONObject(json)
            val centsObj = obj.getJSONObject("cents")
            val cents = centsObj.keys().asSequence().associateWith { centsObj.getLong(it) }
            return Opening(obj.getString("default"), cents)
        }

        internal fun reconcile(
            book: SyncBook,
            scope: String,
            password: String,
            bytes: ByteArray?,
            push: Boolean,
            stageRoot: File,
            decision: ConflictDecision? = null,
            upload: (ByteArray) -> Unit
        ): SyncOutcome {
            require(bytes != null || push) { "未找到加密同步文件，请先在主设备上传" }
            val stage = File(stageRoot, "sync-" + UUID.randomUUID())
            check(stage.mkdir())
            try {
                val archive = SyncArchive(stage, book.directory)
                val remotePayload = if (bytes == null) SyncArchive.Payload(emptyMap()) else archive.unpackPayload(bytes, password)
                val remote = remotePayload.rows
                val before = book.prepare(remote)
                val localOpenings = before.openings
                val merged = mutableMapOf<String, String>()
                val conflicts = mutableListOf<String>()
                val conflictLocal = before.rows.toMutableMap()
                val conflictRemote = remote.toMutableMap()
                for (key in before.rows.keys + remote.keys) {
                    val row = SyncMerge.choose(before.links[key]?.base, before.rows[key], remote[key])
                    if (row == null) conflicts.add(key) else merged[key] = row
                }
                val mergedOpenings = linkedMapOf<String, Opening>()
                for (ledger in (localOpenings.keys + remotePayload.openings.keys).sorted()) {
                    val localOpening = localOpenings[ledger]
                    val remoteOpening = remotePayload.openings[ledger]
                    val baseHash = before.openingBases[ledger]
                    val localEncoded = localOpening?.let(::encodeOpening)
                    val remoteEncoded = remoteOpening?.let(::encodeOpening)
                    val chosenEncoded = when {
                        localOpening == null -> requireNotNull(remoteEncoded)
                        remoteOpening == null -> requireNotNull(localEncoded)
                        localOpening == remoteOpening -> requireNotNull(localEncoded)
                        baseHash != null && SyncMerge.hash(requireNotNull(localEncoded)) == baseHash ->
                            requireNotNull(remoteEncoded)
                        baseHash != null && SyncMerge.hash(requireNotNull(remoteEncoded)) == baseHash ->
                            requireNotNull(localEncoded)
                        else -> null
                    }
                    if (chosenEncoded != null) {
                        mergedOpenings[ledger] = decodeOpening(chosenEncoded)
                    } else {
                        val key = "o:$ledger"
                        conflicts.add(key)
                        conflictLocal[key] = requireNotNull(localEncoded)
                        conflictRemote[key] = requireNotNull(remoteEncoded)
                    }
                }
                val resolved = ConflictResolver.resolve(scope, conflicts, conflictLocal, conflictRemote,
                    if (push) decision else null)
                for ((key, value) in resolved) {
                    if (key.startsWith("o:")) {
                        mergedOpenings[key.removePrefix("o:")] = decodeOpening(value)
                    } else {
                        merged[key] = value
                    }
                }
                if (push && (bytes == null || merged != remote || mergedOpenings != remotePayload.openings)) {
                    upload(archive.pack(merged, password, mergedOpenings))
                }
                val acceptedOpenings = if (push) mergedOpenings else remotePayload.openings
                archive.install(merged) {
                    book.commit(before, merged, if (push) merged else remote, mergedOpenings, acceptedOpenings)
                }
                val changed = merged.keys.filter { before.rows[it] != merged[it] }
                val expenses = changed.count { it.startsWith("e:") }
                val journals = changed.size - expenses
                val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                val action = if (push) "加密同步完成" else "拉取完成"
                return SyncOutcome(expenses, journals,
                    if (push) merged.count { it.key.startsWith("e:") && it.value.isNotEmpty() } else 0,
                    if (push) merged.count { it.key.startsWith("j:") && it.value.isNotEmpty() } else 0,
                    now, "$action：本地变动 $expenses 笔账单、$journals 条手帐（含删除）")
            } finally {
                stage.deleteRecursively()
            }
        }
    }

    data class SyncOutcome(
        val mergedExpenses: Int,
        val mergedJournals: Int,
        val uploadedExpenses: Int,
        val uploadedJournals: Int,
        val timestamp: String,
        val message: String
    )

    private val appContext = context.applicationContext
    private val profileStore = ProfileStore(appContext)
    fun syncBidirectional(decision: ConflictDecision? = null) = sync(true, decision)
    fun pullAndMergeFromCloud() = sync(false, null)

    private fun sync(push: Boolean, decision: ConflictDecision?): SyncOutcome = synchronized(syncLock) {
        val config = profileStore.cloudSyncConfig
        require(config.isConfigured) { "请先配置云端连接" }
        val password = profileStore.backupPassword
        require(password.isNotBlank()) { "请先设置备份与同步口令" }
        val scope = syncScope(config)
        val remote = CloudStorageClient.downloadArchiveIfExists(config)
        val book = SyncBook(DatabaseProvider.getDatabase(appContext), File(appContext.filesDir, "images"),
            scope, syncScope(config, legacy = true).takeIf { it != scope }, appContext.noBackupFilesDir)
        val result = reconcile(book, scope, password, remote?.bytes, push, decision) { bytes ->
            CloudStorageClient.uploadArchive(config, bytes, remote)
        }
        profileStore.recordCloudSyncStatus(result.timestamp, result.message)
        QuickRecordWidgetProvider.updateAllWidgets(appContext)
        result
    }

    internal fun reconcile(
        book: SyncBook, scope: String, password: String, bytes: ByteArray?, push: Boolean,
        decision: ConflictDecision? = null, upload: (ByteArray) -> Unit
    ): SyncOutcome = Companion.reconcile(book, scope, password, bytes, push, appContext.cacheDir, decision, upload)

}
