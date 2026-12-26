package com.example.recordexpenses.sync

import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

internal object DriveSnapshots {
    fun request() = AuthorizationRequest.builder().setRequestedScopes(
        listOf(Scope("https://www.googleapis.com/auth/drive.file"))).build()

    private const val API = "https://www.googleapis.com/drive/v3/files"
    private const val FIELDS = "id,name,shared,ownedByMe,trashed,sha256Checksum,parents"
    private const val FOLDER = "记账助手 · 每日加密备份"

    private fun send(token: String, url: String, body: JSONObject? = null, file: File? = null): JSONObject {
        val conn = URL(url).openConnection() as HttpsURLConnection
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 45000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Authorization", "Bearer " + token)
            if (body != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                if (file == null) {
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                } else {
                    val boundary = java.util.UUID.randomUUID().toString()
                    val prefix = ("--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n" +
                        body + "\r\n--" + boundary + "\r\nContent-Type: application/octet-stream\r\n\r\n").toByteArray()
                    val suffix = ("\r\n--" + boundary + "--\r\n").toByteArray()
                    conn.setRequestProperty("Content-Type", "multipart/related; boundary=" + boundary)
                    conn.setFixedLengthStreamingMode(prefix.size + file.length() + suffix.size)
                    conn.outputStream.buffered().use { out ->
                        out.write(prefix)
                        file.inputStream().use { it.copyTo(out) }
                        out.write(suffix)
                    }
                }
            }
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("Drive HTTP " + status)
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally { conn.disconnect() }
    }

    private fun privateItem(item: JSONObject): String {
        require(!item.getBoolean("shared") && item.getBoolean("ownedByMe") && !item.getBoolean("trashed"))
        return item.getString("id")
    }

    fun upload(ctx: Context, file: File) {
        val auth = Tasks.await(Identity.getAuthorizationClient(ctx).authorize(request()), 40, TimeUnit.SECONDS)
        val token = requireNotNull(auth.accessToken)
        val prefs = DailyBackup.prefs(ctx)
        val folder = prefs.getString("folder", null) ?: run {
            val body = JSONObject().put("name", FOLDER).put("mimeType", "application/vnd.google-apps.folder")
            val id = privateItem(send(token, API + "?fields=" + FIELDS, body))
            check(prefs.edit().putString("folder", id).commit())
            id
        }
        check(privateItem(send(token, API + "/" + folder + "?fields=" + FIELDS)) == folder)
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buf = ByteArray(65536)
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                hash.update(buf, 0, n)
            }
        }
        val digest = hash.digest().joinToString("") { "%02x".format(it) }
        val meta = JSONObject().put("name", file.name).put("parents", JSONArray().put(folder))
        val response = send(token, "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=" + FIELDS, meta, file)
        val id = privateItem(response)
        val remote = send(token, API + "/" + id + "?fields=" + FIELDS)
        check(privateItem(remote) == id && remote.getJSONArray("parents").getString(0) == folder &&
            remote.getString("sha256Checksum") == digest && remote.getString("name") == file.name)
    }
}
