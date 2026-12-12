package com.example.recordexpenses.sync

import com.example.recordexpenses.domain.CloudSyncPolicy

/** null 表示尚未同步；空串表示明确删除，不能把文件丢失当作删除。 */
internal object SyncMerge {
    fun hash(value: String): String =
        if (value.isEmpty()) "" else CloudSyncPolicy.sha256Hex(value.toByteArray())

    fun choose(base: String?, local: String?, remote: String?): String? {
        if (remote == null) {
            check(base == null) { "云端记录缺失，请核对同步路径或恢复云端备份" }
            return local
        }
        if (local == null || local == remote || hash(local) == base) return remote
        if (hash(remote) == base) return local
        return null
    }
}

class SyncConflict(val token: String, val count: Int, val preview: String) :
    IllegalStateException("有 ${count} 条记录在两端均被更改，暂未应用")

data class ConflictDecision(val token: String, val keepLocal: Boolean)
