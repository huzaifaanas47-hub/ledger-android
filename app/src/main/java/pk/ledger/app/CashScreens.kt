package pk.ledger.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun CashTab(vm: AppViewModel) {
    var month by remember { mutableStateOf(thisMonth()) }
    var filter by remember { mutableStateOf("All") }
    var items by remember { mutableStateOf<List<CashItem>?>(null) }
    var totalIn by remember { mutableStateOf(0.0) }
    var totalOut by remember { mutableStateOf(0.0) }
    var cashInHand by remember { mutableStateOf(0.0) }
    var bankTotal by remember { mutableStateOf(0.0) }
    var accounts by remember { mutableStateOf<List<BankAccount>>(emptyList()) }
    var newKind by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<CashItem?>(null) }

    LaunchedEffect(vm.tick, vm.bizId, month, filter) {
        val mode = when (filter) { "Cash" -> "cash"; "Bank" -> "bank"; else -> null }
        vm.load({ get("cash_list", "from" to monthStart(month), "to" to monthEnd(month), "mode" to mode) }) { r ->
            items = r.optJSONArray("items").mapObj { it.toCash() }
            totalIn = r.optDouble("total_in", 0.0); totalOut = r.optDouble("total_out", 0.0)
            cashInHand = r.optDouble("cash_in_hand", 0.0); bankTotal = r.optDouble("bank_total", 0.0)
            accounts = r.optJSONArray("accounts").mapObj { BankAccount(it.str("account"), it.optDouble("balance", 0.0)) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                    Text("Cash book", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(12.dp))
                    InkBand {
                        Row {
                            BandFigure("Cash in hand", cashInHand, if (cashInHand < 0) BandLoss else androidx.compose.ui.graphics.Color.White, Modifier.weight(1f))
                            BandFigure("In bank", bankTotal, if (bankTotal < 0) BandLoss else androidx.compose.ui.graphics.Color.White, Modifier.weight(1f), alignEnd = true)
                        }
                        if (accounts.size > 1) {
                            Spacer(Modifier.height(10.dp))
                            for (a in accounts) {
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                                    Text(a.account, color = Ledger.colors.onBandSoft, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    Text(money(a.balance), color = Ledger.colors.onBandSoft, fontSize = 13.sp, style = Tabular)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    MonthSwitcher(month) { month = it }
                    Row(Modifier.padding(horizontal = 20.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Money in", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalIn, color = Ledger.colors.gain, size = 17.sp, weight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Money out", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalOut, color = Ledger.colors.loss, size = 17.sp, weight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text("Net", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            MoneyText(totalIn - totalOut, size = 17.sp, weight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Pills(listOf("All", "Cash", "Bank"), filter, { filter = it }, Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(6.dp))
                }
            }
            val list = items ?: emptyList()
            if (items != null && list.isEmpty()) item { EmptyState("Nothing in ${monthLabel(month)}", "Record sales, expenses and bank deposits with the buttons below.") }
            var lastDate = ""
            for (c in list) {
                if (c.date != lastDate) {
                    val d = c.date
                    lastDate = d
                    item(key = "d$d") {
                        Text(prettyDate(d), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp))
                    }
                }
                item(key = c.id) { CashRow(c) { editing = c }; Hairline(Modifier.padding(start = 20.dp)) }
            }
        }
        MoneyButtons("Money out", "Money in", { newKind = "out" }, { newKind = "in" })
    }
    newKind?.let { k -> CashSheet(vm, k, null) { newKind = null } }
    editing?.let { c -> CashSheet(vm, c.kind, c) { editing = null } }
}

@Composable
private fun CashRow(c: CashItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(c.category, style = MaterialTheme.typography.titleMedium)
            val sub = listOf(if (c.mode == "bank") (c.account.ifBlank { "Bank" }) else "Cash", c.note).filter { it.isNotBlank() }.joinToString(", ")
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        MoneyText(if (c.kind == "in") c.amount else -c.amount, color = if (c.kind == "in") Ledger.colors.gain else Ledger.colors.loss, size = 16.sp, weight = FontWeight.Bold)
    }
}

@Composable
fun CashSheet(vm: AppViewModel, kind: String, item: CashItem?, onClose: () -> Unit) {
    var amount by remember { mutableStateOf(item?.let { qtyText(it.amount).replace(",", "") } ?: "") }
    var category by remember { mutableStateOf(item?.category ?: (if (kind == "in") "Sales" else "Purchase")) }
    var mode by remember { mutableStateOf(item?.mode ?: "cash") }
    var account by remember { mutableStateOf(item?.account ?: "") }
    var note by remember { mutableStateOf(item?.note ?: "") }
    var date by remember { mutableStateOf(item?.date ?: todayStr()) }
    var cats by remember { mutableStateOf<List<String>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(kind) { vm.load({ get("cash_categories") }) { r -> val a = r.optJSONArray(kind); cats = (0 until (a?.length() ?: 0)).map { a!!.getString(it) } } }

    Sheet(if (item != null) "Edit entry" else if (kind == "in") "Money in" else "Money out", onClose) {
        if (item != null && item.billId > 0) {
            Text("This came from a bill. Open the bill to change or delete it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            SaveButton("Open bill") { onClose(); vm.open(Route.BillDetail(item.billId)) }
            return@Sheet
        }
        AmountField(amount, { amount = it }, big = true)
        Text("Category", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Pills((listOf(category) + cats).distinct(), category, { category = it })
        Spacer(Modifier.height(10.dp))
        Field(category, { category = it }, "Or type a category")
        Pills(listOf("cash", "bank"), mode, { mode = it }, label = { if (it == "cash") "Cash" else "Bank / online" })
        Spacer(Modifier.height(10.dp))
        if (mode == "bank") Field(account, { account = it }, "Account, e.g. Meezan, JazzCash")
        Field(note, { note = it }, "Note (optional)")
        DateField(date, { date = it })
        ErrorLine(err)
        SaveButton("Save", color = if (kind == "in") Ledger.colors.gain else Ledger.colors.loss) {
            val a = parseAmount(amount)
            if (a == null || a <= 0) { err = "Enter an amount more than zero."; return@SaveButton }
            val body = obj("id" to item?.id, "kind" to kind, "amount" to a, "category" to category.trim(), "mode" to mode,
                "account" to account.trim(), "note" to note.trim(), "date" to date)
            vm.act("Saved", { post(if (item == null) "cash_add" else "cash_update", body) }) { onClose() }
        }
        if (item != null) TextButton(onClick = { confirm = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Delete entry", color = Ledger.colors.loss) }
    }
    if (confirm && item != null) {
        Confirm("Delete this entry?", "${money(item.amount)} ${item.category} will be removed.", "Delete", { confirm = false }) {
            vm.act("Entry deleted", { post("cash_delete", obj("id" to item.id)) }) { onClose() }
        }
    }
}
