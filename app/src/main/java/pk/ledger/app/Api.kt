package pk.ledger.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ApiException(message: String, val code: Int = 0) : Exception(message)

data class Party(val id: Long, val name: String, val phone: String, val type: String, val balance: Double)
data class Entry(val id: Long, val kind: String, val amount: Double, val note: String, val date: String)

/** Keeps the sign-in token and the user's names on the phone. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("ledger_session", Context.MODE_PRIVATE)

    var token: String?
        get() = prefs.getString("token", null)
        set(value) { prefs.edit().putString("token", value).apply() }

    var business: String
        get() = prefs.getString("business", "") ?: ""
        set(value) { prefs.edit().putString("business", value).apply() }

    fun clear() { prefs.edit().clear().apply() }
}

class Api(private val session: Session) {

    private suspend fun call(route: String, body: JSONObject? = null, query: String = ""): JSONObject =
        withContext(Dispatchers.IO) {
            val conn = URL(BuildConfig.API_URL + "api.php?r=" + route + query).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 15000
                conn.readTimeout = 20000
                conn.requestMethod = if (body != null) "POST" else "GET"
                conn.setRequestProperty("Accept", "application/json")
                session.token?.let { conn.setRequestProperty("X-Token", it) }
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val json = try {
                    JSONObject(text)
                } catch (e: Exception) {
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

    private fun saveUser(r: JSONObject) {
        session.token = r.getString("token")
        session.business = r.getJSONObject("user").optString("business", "")
    }

    suspend fun login(phone: String, password: String) {
        saveUser(call("login", JSONObject().put("phone", phone).put("password", password)))
    }

    suspend fun register(name: String, business: String, phone: String, password: String) {
        val body = JSONObject().put("name", name).put("business", business).put("phone", phone).put("password", password)
        saveUser(call("register", body))
    }

    suspend fun logout() { call("logout", JSONObject()) }

    suspend fun parties(): List<Party> {
        val arr = call("parties").getJSONArray("parties")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Party(o.getLong("id"), o.getString("name"), o.optString("phone", ""), o.optString("type", "customer"), o.getDouble("balance"))
        }
    }

    suspend fun addParty(name: String, phone: String, type: String) {
        call("party_add", JSONObject().put("name", name).put("phone", phone).put("type", type))
    }

    suspend fun deleteParty(id: Long) { call("party_delete", JSONObject().put("id", id)) }

    suspend fun entries(partyId: Long): Pair<List<Entry>, Double> {
        val r = call("entries", null, "&party_id=$partyId")
        val arr = r.getJSONArray("entries")
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Entry(o.getLong("id"), o.getString("kind"), o.getDouble("amount"), o.optString("note", ""), o.getString("date"))
        }
        return Pair(list, r.getDouble("balance"))
    }

    suspend fun addEntry(partyId: Long, kind: String, amount: Double, note: String, date: String) {
        val body = JSONObject().put("party_id", partyId).put("kind", kind).put("amount", amount).put("note", note).put("date", date)
        call("entry_add", body)
    }

    suspend fun deleteEntry(id: Long) { call("entry_delete", JSONObject().put("id", id)) }
}
