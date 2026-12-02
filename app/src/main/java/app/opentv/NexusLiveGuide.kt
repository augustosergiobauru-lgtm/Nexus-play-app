package app.opentv

import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Server verifies the subscription and installation before consulting the provider. */
internal class NexusLiveGuide(private val projectUrl: String, private val key: String) {
    data class Programme(val start: Long, val end: Long, val title: String, val archive: Boolean)
    private val client = OkHttpClient.Builder().callTimeout(24, TimeUnit.SECONDS).build()

    private fun request(session: NexusAuth.Session, channelId: String, deviceId: String,
                        body: JSONObject, callback: (Result<JSONObject>) -> Unit): Call {
        val payload = body.put("channel_id", channelId).put("device_identifier", deviceId)
        val call = client.newCall(Request.Builder().url("${projectUrl.trimEnd('/')}/functions/v1/nexus-live-guide")
            .header("apikey", key).header("Authorization", "Bearer ${session.accessToken}")
            .post(payload.toString().toRequestBody("application/json".toMediaType())).build())
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { callback(Result.failure(e)) }
            override fun onResponse(call: Call, response: Response) {
                callback(response.use { runCatching {
                    check(it.isSuccessful) { "Programação indisponível (HTTP ${it.code})." }
                    JSONObject(it.body?.string().orEmpty())
                } })
            }
        })
        return call
    }

    fun guide(session: NexusAuth.Session, channelId: String, deviceId: String,
              callback: (Result<List<Programme>>) -> Unit): Call = request(session, channelId, deviceId,
        JSONObject().put("action", "guide")) { result ->
        callback(result.map { data ->
            val entries = data.optJSONArray("programmes") ?: JSONArray()
            (0 until entries.length()).map { index ->
                entries.getJSONObject(index).let { Programme(it.getLong("start"), it.getLong("end"), it.getString("title"), it.optBoolean("archive")) }
            }
        })
    }

    fun replay(session: NexusAuth.Session, channelId: String, deviceId: String, programme: Programme,
               callback: (Result<String>) -> Unit): Call = request(session, channelId, deviceId,
        JSONObject().put("action", "replay").put("start", programme.start)
            .put("duration", ((programme.end - programme.start + 59) / 60).toInt())) { result ->
        callback(result.map { it.getString("url") })
    }
}
