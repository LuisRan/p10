package mx.p10

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

class HttpFailure(val status: Int) : Exception("HTTP $status")

data class Selection(val version: Long, val exhibit: Exhibit?)

class ExchangeApi(endpoint: String, private val token: String) {
    private val base = endpoint.trimEnd('/')

    init {
        val uri = URI(base)
        require(uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null)
        require(uri.scheme == "https" || (uri.scheme == "http" && uri.host in setOf("10.0.2.2", "127.0.0.1", "localhost")))
    }

    fun exhibit(id: String): Exhibit {
        require(ContentContract.validId(id))
        return request("/v1/exhibits/$id").toExhibit()
    }

    fun selection(): Selection = request("/v1/selection").toSelection()

    fun publish(id: String): Selection {
        val version = selection().version
        val body = JSONObject().put("id", id).put("version", version).put("key", UUID.randomUUID().toString())
        val response = try {
            request("/v1/selection", body)
        } catch (_: IOException) {
            request("/v1/selection", body)
        }
        return response.toSelection()
    }

    private fun request(path: String, body: JSONObject? = null): JSONObject {
        val connection = URI(base + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 4000
            connection.readTimeout = 4000
            connection.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                connection.requestMethod = "PUT"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = connection.responseCode
            if (status !in 200..299) throw HttpFailure(status)
            return connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONObject.toSelection() = Selection(getLong("version"), optJSONObject("exhibit")?.toExhibit())

    private fun JSONObject.toExhibit() = Exhibit(getString("id"), getString("title"), getString("description"), getString("color"))
}
