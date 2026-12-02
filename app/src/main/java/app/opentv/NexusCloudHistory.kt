package app.opentv

import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

/** Account-owned resume points. Local history still works during a network outage. */
internal class NexusCloudHistory(private val projectUrl: String, private val key: String) {
    data class Position(val millis: Long, val updatedAt: Long)
    private val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()

    fun load(session: NexusAuth.Session, channelId: String, callback: (Result<Position?>) -> Unit): Call {
        val url = "${projectUrl.trimEnd('/')}/rest/v1/nexus_resume_positions".toHttpUrl().newBuilder()
            .addQueryParameter("select", "position_ms,updated_at")
            .addQueryParameter("user_id", "eq.${session.userId}")
            .addQueryParameter("channel_id", "eq.$channelId").addQueryParameter("limit", "1").build()
        val call = client.newCall(Request.Builder().url(url).header("apikey", key)
            .header("Authorization", "Bearer ${session.accessToken}").build())
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { callback(Result.failure(e)) }
            override fun onResponse(call: Call, response: Response) {
                callback(response.use { runCatching {
                    check(it.isSuccessful) { "Não foi possível carregar o progresso." }
                    val row = JSONArray(it.body?.string().orEmpty()).optJSONObject(0)
                    row?.let { Position(it.getLong("position_ms"), Instant.parse(it.getString("updated_at")).toEpochMilli()) }
                } })
            }
        })
        return call
    }

    fun save(session: NexusAuth.Session, channelId: String, position: Position) {
        val body = JSONObject().put("p_channel_id", channelId).put("p_position_ms", position.millis)
            .put("p_updated_at", Instant.ofEpochMilli(position.updatedAt).toString())
        client.newCall(Request.Builder().url("${projectUrl.trimEnd('/')}/rest/v1/rpc/save_nexus_resume")
            .header("apikey", key).header("Authorization", "Bearer ${session.accessToken}")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build())
            .enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = Unit
                override fun onResponse(call: Call, response: Response) { response.close() }
            })
    }
}
