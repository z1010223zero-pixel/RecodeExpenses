package com.example.recordexpenses.sync

import com.example.recordexpenses.ArchiveIO
import com.example.recordexpenses.AssetBooks
import com.example.recordexpenses.Opening
import com.example.recordexpenses.BackupCipher
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal class SyncArchive(private val stage: File, private val images: File) {
    private fun files(rows: Map<String, String>): Set<String> {
        val names = linkedSetOf<String>()
        for ((key, value) in rows) {
            require(key.matches(ID)) { "云端记录 ID 无效" }
            if (value.isEmpty()) continue
            val data = JSONArray(value)
            require(data.length() == if (key.first() == 'e') 14 else 7)
            val list = data.getJSONArray(0)
            for (i in 0 until list.length()) names.add(ArchiveIO.imageName(list.getString(i)))
        }
        return names
    }

    data class Payload(val rows: Map<String, String>, val openings: Map<String, Opening> = emptyMap())

    fun unpack(remote: ByteArray, password: String): Map<String, String> = unpackPayload(remote, password).rows

    fun unpackPayload(remote: ByteArray, password: String): Payload {
        val bytes = BackupCipher.decrypt(remote, password)
        val manifest = ArchiveIO.unpack(bytes, sync = true) { File(stage, it).outputStream() }
        val json = JSONObject(manifest.getValue("sync.json"))
        require(json.getInt("version") == 1) { "请升级后再同步" }
        val entries = json.getJSONObject("rows")
        val rows = entries.keys().asSequence().associateWith { entries.getString(it) }
        val openingsObj = json.optJSONObject("openings")
        val openings = if (openingsObj != null && openingsObj.length() > 0) {
            AssetBooks.decode(openingsObj.toString())
        } else {
            emptyMap()
        }
        for (name in files(rows)) {
            val source = File(stage, name)
            val destination = File(images, name)
            require(source.isFile && source.length() > 0) { "云端图片缺失" }
            if (destination.exists() && !(destination.isFile && destination.length() == 0L)) {
                require(digest(source).contentEquals(digest(destination))) { "同名图片内容冲突" }
            }
        }
        return Payload(rows, openings)
    }

    fun pack(rows: Map<String, String>, password: String, openings: Map<String, Opening> = emptyMap()): ByteArray {
        val root = JSONObject().put("version", 1).put("rows", JSONObject(rows))
        if (openings.isNotEmpty()) {
            root.put("openings", JSONObject(AssetBooks.encode(openings)))
        }
        val json = root.toString().toByteArray()
        val names = files(rows)
        require(json.size <= ArchiveIO.MAX_TEXT && names.size < 4096) { "同步内容过多" }
        var remaining = ArchiveIO.MAX_TOTAL - json.size
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("sync.json"))
            zip.write(json)
            zip.closeEntry()
            for (name in names) {
                val file = File(images, name).takeIf { it.isFile && it.length() > 0 } ?: File(stage, name)
                require(file.length() > 0) { "本机图片缺失，未上传" }
                zip.putNextEntry(ZipEntry("images/$name"))
                remaining -= file.inputStream().use { ArchiveIO.copy(it, zip, remaining) }
                zip.closeEntry()
                require(output.size() <= ArchiveIO.MAX_ZIP) { "同步包超过 32 MiB" }
            }
        }
        return BackupCipher.encrypt(output.toByteArray(), password)
    }

    fun install(rows: Map<String, String>, commit: () -> Unit) {
        val added = mutableListOf<File>()
        try {
            check(images.isDirectory || images.mkdirs())
            for (name in files(rows)) {
                val dest = File(images, name)
                if (!dest.exists() || dest.isFile && dest.length() == 0L) {
                    val src = File(stage, name)
                    check(src.isFile && src.renameTo(dest)) { "图片写入失败" }
                    added.add(dest)
                }
            }
            commit()
        } catch (error: Exception) {
            added.forEach { it.delete() }
            throw error
        }
    }

    private fun digest(file: File): ByteArray {
        val hash = MessageDigest.getInstance("SHA-256")
        file.forEachBlock { bytes, count -> hash.update(bytes, 0, count) }
        return hash.digest()
    }

    private companion object {
        val ID = Regex("[ej]:[a-f0-9-]{36}")
    }
}
