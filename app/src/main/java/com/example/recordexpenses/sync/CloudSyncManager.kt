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

                // 识别本机已同步账本改名（基于稳定的本地 ledgerId -> lastSyncedName 映射）
                val localRenames = linkedMapOf<String, String>()
                val localRenameIds = linkedMapOf<String, Long>()
                for ((ledgerId, oldName) in before.openingLedgerNames) {
                    val currentName = before.ledgerNamesById[ledgerId] ?: continue
                    if (currentName == oldName) continue
                    check(oldName !in before.ledgerIdsByName) {
                        "检测到已同步账本「$oldName」被重命名为「$currentName」且存在同名新账本「$oldName」，存在身份歧义，已阻止同步以避免重复计入期初余额"
                    }
                    check(currentName !in remotePayload.openings) {
                        "本机已将账本「$oldName」重命名为「$currentName」，但云端已独立存在同名账本「$currentName」，请先手动处理后再同步"
                    }
                    localRenames[oldName] = currentName
                    localRenameIds[oldName] = ledgerId
                }

                // 识别云端已同步账本改名（避免恢复旧账本名或重复计入期初余额）
                val remoteRenames = linkedMapOf<String, String>()
                val localLedgerRenamesToCommit = linkedMapOf<Long, String>()
                val droppedLocalSynced = before.openingBases.keys.filter { oldName ->
                    oldName !in localRenames &&
                        oldName in localOpenings &&
                        oldName !in remotePayload.openings &&
                        bytes != null
                }
                val newRemoteOpenings = remotePayload.openings.keys - before.openingBases.keys - localOpenings.keys
                for (oldName in droppedLocalSynced) {
                    val expenseTargets = before.rows.keys
                        .asSequence()
                        .filter { it.startsWith("e:") && before.links[it]?.base != null }
                        .mapNotNull { uuid ->
                            val localRow = before.rows[uuid].orEmpty()
                            val remoteRow = remote[uuid].orEmpty()
                            if (localRow.isEmpty() || remoteRow.isEmpty()) return@mapNotNull null
                            val localLedger = org.json.JSONArray(localRow).optString(1, "")
                            val remoteLedger = org.json.JSONArray(remoteRow).optString(1, "")
                            if (localLedger == oldName && remoteLedger.isNotBlank() && remoteLedger != oldName) {
                                remoteLedger
                            } else {
                                null
                            }
                        }
                        .distinct()
                        .toList()
                    check(expenseTargets.size <= 1) {
                        "账本「$oldName」在云端对应多个目标账本，存在身份歧义，已阻止同步"
                    }
                    val targetName = when {
                        expenseTargets.size == 1 -> expenseTargets[0].takeIf { it in remotePayload.openings }
                        droppedLocalSynced.size == 1 && newRemoteOpenings.size == 1 -> {
                            val candidate = newRemoteOpenings.single()
                            val baseHash = before.openingBases[oldName]
                            val candidateHash = SyncMerge.hash(encodeOpening(remotePayload.openings.getValue(candidate)))
                            if (candidateHash == baseHash || remotePayload.openings[candidate] == localOpenings[oldName]) {
                                candidate
                            } else {
                                error("云端账本「$oldName」缺失且出现新账本「$candidate」，无法确认是否为同一账本，已阻止同步")
                            }
                        }
                        newRemoteOpenings.isNotEmpty() -> {
                            error("云端账本「$oldName」缺失且出现多个新账本，存在身份歧义，已阻止同步")
                        }
                        else -> null
                    }
                    if (targetName != null) {
                        check(targetName !in before.ledgerIdsByName) {
                            "云端已将账本「$oldName」重命名为「$targetName」，但本机已存在同名账本「$targetName」，请先手动处理后再同步"
                        }
                        val localId = before.ledgerIdsByName.getValue(oldName)
                        remoteRenames[oldName] = targetName
                        localLedgerRenamesToCommit[localId] = targetName
                    }
                }

                // 统一构建规范化后的期初余额三路合并视图
                val canonicalLocal = linkedMapOf<String, Opening>()
                val canonicalRemote = linkedMapOf<String, Opening>()
                val canonicalBases = linkedMapOf<String, String>()
                val mergedOpenings = linkedMapOf<String, Opening>()

                val handledOldNames = localRenames.keys + remoteRenames.keys
                val handledNewNames = localRenames.values + remoteRenames.values
                for ((oldName, newName) in localRenames) {
                    localOpenings[oldName]?.let { /* oldName already renamed locally */ }
                    localOpenings[newName]?.let { canonicalLocal[newName] = it }
                    remotePayload.openings[oldName]?.let { canonicalRemote[newName] = it }
                    before.openingBases[oldName]?.let { canonicalBases[newName] = it }
                }
                for ((oldName, targetName) in remoteRenames) {
                    localOpenings[oldName]?.let { canonicalLocal[targetName] = it }
                    remotePayload.openings[targetName]?.let { canonicalRemote[targetName] = it }
                    before.openingBases[oldName]?.let { canonicalBases[targetName] = it }
                }
                for (ledger in (localOpenings.keys + remotePayload.openings.keys).sorted()) {
                    if (ledger in handledOldNames || ledger in handledNewNames) continue
                    localOpenings[ledger]?.let { canonicalLocal[ledger] = it }
                    remotePayload.openings[ledger]?.let { canonicalRemote[ledger] = it }
                    before.openingBases[ledger]?.let { canonicalBases[ledger] = it }
                }

                for (ledger in (canonicalLocal.keys + canonicalRemote.keys).sorted()) {
                    val localOpening = canonicalLocal[ledger]
                    val remoteOpening = canonicalRemote[ledger]
                    val baseHash = canonicalBases[ledger]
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
                val acceptedOpenings = if (push) {
                    mergedOpenings
                } else {
                    // pull-only 时保留未推送的本机改名基线，避免恢复旧名或丢失待推送改名信息
                    remotePayload.openings.filterKeys { it !in localRenames }
                }
                val removedOpeningNames = buildSet {
                    addAll(remoteRenames.keys)
                    if (push) addAll(localRenames.keys)
                }
                val acceptedLedgerRenames = if (push) localRenameIds.values.toSet() else emptySet()
                archive.install(merged) {
                    book.commit(
                        before = before,
                        merged = merged,
                        accepted = if (push) merged else remote,
                        openings = mergedOpenings,
                        acceptedOpenings = acceptedOpenings,
                        renames = localLedgerRenamesToCommit,
                        removedOpeningNames = removedOpeningNames,
                        acceptedLedgerRenames = acceptedLedgerRenames
                    )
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
