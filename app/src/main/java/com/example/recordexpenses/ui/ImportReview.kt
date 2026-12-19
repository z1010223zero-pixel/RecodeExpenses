package com.example.recordexpenses.ui

import com.example.recordexpenses.CsvRetryEngine.FailedRow
import org.json.JSONArray

internal data class ImportReview(
    val message: String,
    val rows: List<FailedRow> = emptyList(),
    val errors: List<String> = emptyList(),
    val ledgerId: Long = 0,
    val retried: Boolean = false,
    val selectedLineNo: Int = 0,
    val editedLine: String = "",
    val feedback: String? = null,
    val submitting: Boolean = false
) {
    fun select(row: FailedRow) = copy(selectedLineNo = row.lineNo, editedLine = row.rawLine, feedback = null)

    fun snapshot(): String {
        // Leave headroom for other Android saved state; never persist a partial retry queue.
        if (submitting) return INTERRUPTED
        if (rows.size > 250 || editedLine.length > LIMIT ||
            rows.sumOf { it.rawLine.length.toLong() } + errors.sumOf { it.length.toLong() } > LIMIT) return LARGE
        val lines = JSONArray()
        for (row in rows) lines.put(JSONArray().put(row.lineNo).put(row.rawLine))
        val value = JSONArray().put(message).put(lines).put(JSONArray(errors)).put(ledgerId)
            .put(retried).put(selectedLineNo).put(editedLine).put(feedback.orEmpty()).toString()
        return if (value.length <= LIMIT) value else LARGE
    }

    companion object {
        private const val LIMIT = 24000
        private const val LARGE = "too-large"
        private const val INTERRUPTED = "in-progress"

        fun restore(value: String?): ImportReview? {
            if (value == null) return null
            if (value == LARGE) return ImportReview("失败报告过大，无法在进程重建后恢复。请核对已导入记录，勿重复导入整份文件。")
            if (value == INTERRUPTED) return ImportReview("上次导入被中断，请核对已写入的记录后再重试。")
            return try {
                val data = JSONArray(value)
                val lines = data.getJSONArray(1)
                val errors = data.getJSONArray(2)
                val rows = List(lines.length()) {
                    val row = lines.getJSONArray(it)
                    FailedRow(row.getInt(0), row.getString(1))
                }
                require(rows.map { it.lineNo }.distinct().size == rows.size && rows.size == errors.length())
                val selected = data.getInt(5)
                require(selected == 0 || rows.any { it.lineNo == selected })
                ImportReview(data.getString(0), rows, List(errors.length()) { errors.getString(it) },
                    data.getLong(3), data.getBoolean(4), selected, data.getString(6), data.getString(7).ifEmpty { null })
            } catch (_: Exception) {
                ImportReview("无法恢复重试列表，请核对已导入的记录。")
            }
        }
    }
}
