package com.example.recordexpenses

import com.example.recordexpenses.database.AppDatabase
import java.io.File
import java.net.URI
import org.json.JSONObject

/** Recheck references under the Room writer lock, only after the original deletion commits. */
internal class ImageReclaimer(private val db: AppDatabase, filesDir: File) {
    private val directory = File(filesDir, "images")

    fun afterCommit(candidates: List<String?>) {
        if (candidates.isEmpty() || db.inTransaction()) return
        try {
            db.runInTransaction {
                reclaim(directory, candidates, db.expenseImageDao().allImages.map { it.uri },
                    db.journalImageDao().allImages.map { it.uri },
                    db.deletedTransactionDao().listAll().map { it.snapshotJson })
            }
        } catch (error: Exception) {
            android.util.Log.w("ImageReclaimer", "Skipped cleanup: ${error.javaClass.simpleName}")
        }
    }

    companion object {
        fun reclaim(dir: File, candidates: List<String?>, receipts: List<String?>,
                    journals: List<String?>, snapshots: List<String?>) {
            if (!dir.isDirectory || dir.canonicalFile != dir.absoluteFile) return
            val pending = mutableSetOf<String>()
            for (uri in candidates) {
                val name = BackupArchiveManager.extractFileImageName(uri) ?: continue
                val candidate = try {
                    File(URI(uri!!.trim()))
                } catch (_: IllegalArgumentException) {
                    continue
                }
                if (candidate == File(dir, name).absoluteFile) pending.add(name)
            }
            fun retain(uri: String?) {
                BackupArchiveManager.extractFileImageName(uri)?.let { pending.remove(it) }
            }
            receipts.forEach(::retain)
            journals.forEach(::retain)
            // A malformed living snapshot may still own a file. Fail closed before unlinking.
            for (raw in snapshots) {
                val snapshot = JSONObject(raw ?: return)
                if (!snapshot.has("receiptUris")) continue
                val images = snapshot.getJSONArray("receiptUris")
                for (i in 0 until images.length()) retain(images.getString(i))
            }
            for (name in pending) {
                val file = File(dir, name)
                if (file.isFile && file.canonicalFile == file.absoluteFile) file.delete()
            }
        }
    }
}
