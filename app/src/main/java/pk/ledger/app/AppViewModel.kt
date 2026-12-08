package pk.ledger.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class Tab { Khata, Cash, Bills, Stock, More }

/** Screens that open on top of the tabs. */
sealed class Route {
    data class PartyLedger(val id: Long) : Route()
    data class ItemDetail(val id: Long) : Route()
    data class BillDetail(val id: Long) : Route()
    data class NewBill(val partyId: Long = 0) : Route()
    data class StaffDetail(val id: Long) : Route()
    object StaffList : Route()
    object Reports : Route()
    object Businesses : Route()
    object Settings : Route()
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val session = Session(app)
    val api = Api(session)

    var loggedIn by mutableStateOf(session.token != null)
        private set
    var user by mutableStateOf(User("", ""))
        private set
    var businesses by mutableStateOf<List<Business>>(emptyList())
        private set
    var bizId by mutableStateOf(session.bizId)
        private set

    var tab by mutableStateOf(Tab.Khata)
    val stack = mutableStateListOf<Route>()

    /** Bumped after every change so open screens reload. */
    var tick by mutableIntStateOf(0)
        private set
    var busy by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)

    var locked by mutableStateOf(session.pinHash != null)
    private var leftAt = 0L

    val business: Business? get() = businesses.firstOrNull { it.id == bizId } ?: businesses.firstOrNull()
    val bizName: String get() = business?.name ?: "Ledger"

    init { if (loggedIn) refreshMe() }

    // ---------- navigation ----------
    fun open(r: Route) { stack.add(r) }
    fun back(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.size - 1)
        return true
    }
    fun replaceTop(r: Route) { if (stack.isNotEmpty()) stack[stack.size - 1] = r else stack.add(r) }
    fun bump() { tick++ }

    // ---------- running API calls ----------
    /** Loads data for a screen. Errors show as a dialog. */
    fun <T> load(block: suspend Api.() -> T, onOk: (T) -> Unit) {
        viewModelScope.launch {
            busy++
            try { onOk(api.block()) }
            catch (e: CancellationException) { throw e }
            catch (e: ApiException) { handle(e) }
            catch (e: Exception) { message = "Unexpected error: " + (e.message ?: "unknown") }
            finally { busy-- }
        }
    }

    /** Saves something, then refreshes every open screen. */
    fun act(done: String? = null, block: suspend Api.() -> JSONObject, onOk: (JSONObject) -> Unit = {}) {
        load(block) { r ->
            onOk(r)
            if (done != null) toast = done
            bump()
        }
    }

    private fun handle(e: ApiException) {
        if (e.code == 401) forget()
        message = e.message
    }

    // ---------- account ----------
    private fun takeAccount(r: JSONObject) {
        r.optJSONObject("user")?.let { user = User(it.str("name"), it.str("phone")) }
        businesses = r.optJSONArray("businesses").mapObj { it.toBusiness() }
        if (businesses.none { it.id == bizId }) setBiz(businesses.firstOrNull()?.id ?: 0)
    }

    fun refreshMe() = load({ get("me") }) { takeAccount(it) }

    fun login(phone: String, password: String) = load({ post("login", obj("phone" to phone, "password" to password)) }) { signedIn(it) }

    fun register(name: String, business: String, phone: String, password: String) =
        load({ post("register", obj("name" to name, "business" to business, "phone" to phone, "password" to password)) }) { signedIn(it) }

    private fun signedIn(r: JSONObject) {
        session.token = r.getString("token")
        session.bizId = 0
        bizId = 0
        takeAccount(r)
        tab = Tab.Khata
        stack.clear()
        locked = false
        loggedIn = true
    }

    fun setBiz(id: Long) {
        session.bizId = id
        bizId = id
        stack.clear()
        bump()
    }

    fun saveBusiness(id: Long, name: String, phone: String, address: String, onDone: () -> Unit) {
        val body = obj("id" to id, "name" to name, "phone" to phone, "address" to address)
        act("Saved", { post(if (id == 0L) "biz_add" else "biz_update", body) }) { r ->
            takeAccount(r)
            if (id == 0L) setBiz(r.optLong("id"))
            onDone()
        }
    }

    fun deleteBusiness(id: Long) = act("Business deleted", { post("biz_delete", obj("id" to id)) }) { takeAccount(it) }

    fun updateName(name: String) = act("Name updated", { post("profile_update", obj("name" to name)) }) { takeAccount(it) }

    fun logout() {
        viewModelScope.launch {
            try { api.post("logout") } catch (e: Exception) { /* sign out locally anyway */ }
            forget()
        }
    }

    private fun forget() {
        session.clear()
        loggedIn = false
        businesses = emptyList()
        bizId = 0
        stack.clear()
        tab = Tab.Khata
    }

    // ---------- app lock ----------
    fun setPin(pin: String?) {
        session.pinHash = pin?.let { session.hashPin(it) }
        toast = if (pin == null) "App lock removed" else "App lock is on"
    }
    fun hasPin() = session.pinHash != null
    fun unlock(pin: String): Boolean {
        val ok = session.pinHash == session.hashPin(pin)
        if (ok) locked = false
        return ok
    }
    fun onBackground() { leftAt = System.currentTimeMillis() }
    fun onForeground() {
        // Lock again after a minute away (short trips to WhatsApp don't re-lock).
        if (hasPin() && leftAt > 0 && System.currentTimeMillis() - leftAt > 60_000) locked = true
    }
}
