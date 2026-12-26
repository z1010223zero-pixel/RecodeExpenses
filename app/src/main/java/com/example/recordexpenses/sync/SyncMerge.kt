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

data class ConflictItem(val key: String, val local: String, val remote: String)

class SyncConflict(val token: String, val items: List<ConflictItem>) :
    IllegalStateException("有 ${items.size} 条记录在两端均被更改，暂未应用")

enum class VersionChoice { LOCAL, CLOUD }

data class ConflictDecision(val token: String, val choices: Map<String, VersionChoice>)

internal object ConflictResolver {
    fun resolve(scope: String, keys: List<String>, local: Map<String, String>, remote: Map<String, String>,
                decision: ConflictDecision?): Map<String, String> {
        if (keys.isEmpty()) {
            check(decision == null) { "冲突已变化，请重新同步" }
            return emptyMap()
        }
        val token = SyncMerge.hash(scope + keys.sorted().joinToString("|") {
            it + ":" + SyncMerge.hash(local.getValue(it)) + ":" + SyncMerge.hash(remote.getValue(it))
        })
        if (decision == null || token != decision.token || decision.choices.keys != keys.toSet()) {
            throw SyncConflict(token, keys.map {
                ConflictItem(it, label(it, local.getValue(it)), label(it, remote.getValue(it)))
            })
        }
        return keys.associateWith {
            if (decision.choices.getValue(it) == VersionChoice.LOCAL) local.getValue(it) else remote.getValue(it)
        }
    }

    private fun label(key: String, row: String): String {
        if (row.isEmpty()) return "已删除"
        if (key.startsWith("o:")) {
            val ledger = key.removePrefix("o:")
            val obj = org.json.JSONObject(row)
            val cents = obj.getJSONObject("cents")
            val accounts = cents.keys().asSequence().sorted().map { acct ->
                val yuan = java.math.BigDecimal.valueOf(cents.getLong(acct), 2).toPlainString()
                "$acct ¥$yuan"
            }.joinToString(" / ")
            return "期初余额 · $ledger · $accounts"
        }
        val data = org.json.JSONArray(row)
        val photos = data.getJSONArray(0)
        val summary = if (key.startsWith("e:")) {
            val date = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                .format(java.util.Date(data.getLong(5)))
            val amount = java.math.BigDecimal.valueOf(data.getLong(3), 2).toPlainString()
            val type = when (data.getInt(4)) { 0 -> "支出"; 1 -> "收入"; else -> "转账" }
            "$date · ${data.getString(1)} · ${data.getString(2)} · $type $amount"
        } else "手帐 · ${data.getString(1)}"
        val indices = if (key.startsWith("e:")) 6..13 else 2..6
        val detail = indices.map { data.optString(it, "") }.filter { it.isNotBlank() }
        return (listOf(summary) + detail + List(photos.length()) { photos.getString(it) }).joinToString(" · ")
    }
}
