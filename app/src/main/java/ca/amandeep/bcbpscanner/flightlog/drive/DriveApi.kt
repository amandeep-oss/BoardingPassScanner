package ca.amandeep.bcbpscanner.flightlog.drive

import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.UUID

internal class DriveError(val status: Int) : IOException("Drive HTTP $status")

internal class DriveApi(private val token: String) : DriveFiles {
    private val fields = "id,name,createdTime"

    private fun JSONObject.file() = RemoteFile(getString("id"), getString("name"), Instant.parse(getString("createdTime")))

    override fun list(): List<RemoteFile> = buildList {
        var page = ""
        do {
            val url = "drive/v3/files?spaces=appDataFolder&pageSize=100&fields=nextPageToken,files($fields)" +
                if (page.isEmpty()) "" else "&pageToken=" + Uri.encode(page)
            val result = JSONObject(request(url).decodeToString())
            val files = result.getJSONArray("files")
            repeat(files.length()) { add(files.getJSONObject(it).file()) }
            page = result.optString("nextPageToken")
        } while (page.isNotEmpty())
    }

    override fun create(name: String, bytes: ByteArray): RemoteFile {
        val boundary = UUID.randomUUID().toString()
        val metadata = JSONObject().put("name", name).put("parents", org.json.JSONArray().put("appDataFolder"))
        val header = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$metadata\r\n" +
            "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
        val response = request("upload/drive/v3/files?uploadType=multipart&fields=$fields", "POST") { connection ->
            connection.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            val start = header.encodeToByteArray()
            val end = "\r\n--$boundary--\r\n".encodeToByteArray()
            connection.setFixedLengthStreamingMode(start.size + bytes.size + end.size)
            connection.doOutput = true
            connection.outputStream.use {
                it.write(start)
                it.write(bytes)
                it.write(end)
            }
        }
        return JSONObject(response.decodeToString()).file()
    }

    override fun download(id: String) = request("drive/v3/files/${Uri.encode(id)}?alt=media")

    override fun delete(id: String) {
        request("drive/v3/files/${Uri.encode(id)}", "DELETE")
    }

    private fun request(
        path: String,
        method: String = "GET",
        send: (HttpURLConnection) -> Unit = {},
    ): ByteArray {
        val connection = URL("https://www.googleapis.com/$path").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.setRequestProperty("Authorization", "Bearer $token")
            send(connection)
            val code = connection.responseCode
            if (code !in 200..299) throw DriveError(code)
            if (code == 204) return byteArrayOf()
            return connection.inputStream.use { input ->
                val buffer = ByteArray(16384)
                val result = ByteArrayOutputStream()
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    require(result.size() + n <= 8 * 1024 * 1024 + 28)
                    result.write(buffer, 0, n)
                }
                result.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }
}
