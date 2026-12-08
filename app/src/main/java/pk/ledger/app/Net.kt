package pk.ledger.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

class ApiException(message: String, val code: Int = 0) : Exception(message)

/** Things kept on the phone: sign-in token, chosen business, app lock PIN. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("ledger_session", Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString("token", null)
        set(v) { prefs.edit().putString("token", v).apply() }

    var bizId: Long
        get() = prefs.getLong("biz", 0L)
        set(v) { prefs.edit().putLong("biz", v).apply() }

    var pinHash: String?
        get() = prefs.getString("pin", null)
        set(v) { prefs.edit().putString("pin", v).apply() }

    fun hashPin(pin: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(("ledger-pin:" + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun clear() {
        val pin = pinHash
        prefs.edit().clear().apply()
        pinHash = pin
    }
}

/** Thin JSON client for backend/api.php. */
class Api(private val session: Session) {

    suspend fun get(route: String, vararg params: Pair<String, Any?>): JSONObject = call(route, null, params)

    suspend fun post(route: String, body: JSONObject = JSONObject()): JSONObject = call(route, body, emptyArray())

    private suspend fun call(route: String, body: JSONObject?, params: Array<out Pair<String, Any?>>): JSONObject =
        withContext(Dispatchers.IO) {
            val qs = StringBuilder()
            for ((k, v) in params) if (v != null) qs.append('&').append(k).append('=').append(URLEncoder.encode(v.toString(), "UTF-8"))
            val conn = URL(BuildConfig.API_URL + "api.php?r=" + route + qs).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15000
                conn.readTimeout = 30000
                conn.requestMethod = if (body != null) "POST" else "GET"
                conn.setRequestProperty("Accept", "application/json")
                session.token?.let { conn.setRequestProperty("X-Token", it) }
                if (session.bizId > 0) conn.setRequestProperty("X-Biz", session.bizId.toString())
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val json = try { JSONObject(text) } catch (e: Exception) {
                    throw ApiException("The server sent an unexpected reply. Check the API address.", code)
                }
                if (code !in 200..299 || !json.optBoolean("ok", false)) {
                    throw ApiException(json.optString("error", "Something went wrong."), code)
                }
                json
            } catch (e: IOException) {
                throw ApiException("Cannot reach the server. Check your internet connection.")
            } finally {
                conn.disconnect()
            }
        }
}

fun obj(vararg pairs: Pair<String, Any?>): JSONObject {
    val o = JSONObject()
    for ((k, v) in pairs) o.put(k, v ?: JSONObject.NULL)
    return o
}

inline fun <T> JSONArray?.mapObj(f: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return (0 until length()).map { f(getJSONObject(it)) }
}

fun JSONObject.str(k: String): String = if (isNull(k)) "" else optString(k, "")
