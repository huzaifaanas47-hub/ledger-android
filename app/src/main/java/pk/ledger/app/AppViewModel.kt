package pk.ledger.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val session = Session(app)
    private val api = Api(session)

    var loggedIn by mutableStateOf(session.token != null)
        private set
    var business by mutableStateOf(session.business)
        private set
    var parties by mutableStateOf<List<Party>>(emptyList())
        private set
    var selected by mutableStateOf<Party?>(null)
        private set
    var entries by mutableStateOf<List<Entry>>(emptyList())
        private set
    var entriesBalance by mutableStateOf(0.0)
        private set
    var loading by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    val toGet: Double get() = parties.filter { it.balance > 0 }.sumOf { it.balance }
    val toGive: Double get() = parties.filter { it.balance < 0 }.sumOf { -it.balance }

    private fun launchApi(onSuccess: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            loading = true
            try {
                block()
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                if (e.code == 401) forget()
                message = e.message
            } catch (e: Exception) {
                message = "Unexpected error: " + (e.message ?: "unknown")
            } finally {
                loading = false
            }
        }
    }

    private suspend fun refreshParties() { parties = api.parties() }

    private suspend fun refreshEntries(partyId: Long) {
        val (list, balance) = api.entries(partyId)
        entries = list
        entriesBalance = balance
    }

    private fun afterAuth() {
        business = session.business
        loggedIn = true
    }

    private fun forget() {
        session.clear()
        loggedIn = false
        parties = emptyList()
        entries = emptyList()
        selected = null
        business = ""
    }

    fun login(phone: String, password: String) =
        launchApi({ afterAuth() }) { api.login(phone, password) }

    fun register(name: String, business: String, phone: String, password: String) =
        launchApi({ afterAuth() }) { api.register(name, business, phone, password) }

    fun logout() {
        viewModelScope.launch {
            try { api.logout() } catch (e: Exception) { /* signing out locally anyway */ }
            forget()
        }
    }

    fun loadParties() = launchApi { refreshParties() }

    fun openParty(p: Party) {
        selected = p
        entries = emptyList()
        entriesBalance = p.balance
        launchApi { refreshEntries(p.id) }
    }

    fun closeParty() {
        selected = null
        loadParties()
    }

    fun addParty(name: String, phone: String, type: String, onDone: () -> Unit) =
        launchApi(onDone) {
            api.addParty(name, phone, type)
            refreshParties()
        }

    fun deleteParty() {
        val p = selected ?: return
        launchApi({ selected = null }) {
            api.deleteParty(p.id)
            refreshParties()
        }
    }

    fun addEntry(kind: String, amount: Double, note: String, date: String, onDone: () -> Unit) {
        val p = selected ?: return
        launchApi(onDone) {
            api.addEntry(p.id, kind, amount, note, date)
            refreshEntries(p.id)
            refreshParties()
        }
    }

    fun deleteEntry(entry: Entry) {
        val p = selected ?: return
        launchApi {
            api.deleteEntry(entry.id)
            refreshEntries(p.id)
            refreshParties()
        }
    }
}
