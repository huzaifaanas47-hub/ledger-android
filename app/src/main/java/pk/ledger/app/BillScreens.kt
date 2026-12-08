package pk.ledger.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BillsTab(vm: AppViewModel) {
    var month by remember { mutableStateOf(thisMonth()) }
    var bills by remember { mutableStateOf<List<Bill>?>(null) }
    var sales by remember { mutableStateOf(0.0) }
    var due by remember { mutableStateOf(0.0) }

    LaunchedEffect(vm.tick, vm.bizId, month) {
        vm.load({ get("bills", "from" to monthStart(month), "to" to monthEnd(month)) }) { r ->
            bills = r.optJSONArray("bills").mapObj { it.toBill() }
            sales = r.optDouble("total_sales", 0.0); due = r.optDouble("total_due", 0.0)
        }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                    Text("Bills", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(12.dp))
                    InkBand {
                        Row {
                            BandFigure("Sales this month", sales, Color.White, Modifier.weight(1f))
                            BandFigure("Still to collect", due, if (due > 0) BandLoss else Color.White, Modifier.weight(1f), alignEnd = true)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    MonthSwitcher(month) { month = it }
                }
            }
            val list = bills ?: emptyList()
            if (bills != null && list.isEmpty()) item { EmptyState("No bills in ${monthLabel(month)}", "Make a bill, share it as a PDF on WhatsApp. Stock and khata update by themselves.") }
            items(list, key = { it.id }) { b ->
                Row(Modifier.fillMaxWidth().clickable { vm.open(Route.BillDetail(b.id)) }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("#${b.no}  ${b.customer.ifBlank { "Walk-in customer" }}", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Text(prettyDate(b.date), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        MoneyText(b.total, size = 16.sp, weight = FontWeight.Bold)
                        if (b.due > 0) Text("${money(b.due)} due", fontSize = 12.sp, color = Ledger.colors.loss) else Text("Paid", fontSize = 12.sp, color = Ledger.colors.gain)
                    }
                }
                Hairline(Modifier.padding(start = 20.dp))
            }
        }
        ExtendedFloatingActionButton(
            onClick = { vm.open(Route.NewBill()) }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("New bill") },
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
}

@Composable
fun NewBillScreen(vm: AppViewModel, partyId0: Long) {
    var parties by remember { mutableStateOf<List<Party>>(emptyList()) }
    var items by remember { mutableStateOf<List<Item>>(emptyList()) }
    var partyId by remember { mutableStateOf(partyId0) }
    var walkIn by remember { mutableStateOf("") }
    val lines = remember { mutableStateListOf<BillLine>() }
    var discount by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("") }
    var paidMode by remember { mutableStateOf("cash") }
    var date by remember { mutableStateOf(todayStr()) }
    var note by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var pickParty by remember { mutableStateOf(false) }
    var editLine by remember { mutableStateOf<Int?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(vm.bizId) {
        vm.load({ get("parties") }) { r -> parties = r.optJSONArray("parties").mapObj { it.toParty() }.filter { it.type == "customer" } }
        vm.load({ get("items") }) { r -> items = r.optJSONArray("items").mapObj { it.toItem() } }
    }
    val party = parties.firstOrNull { it.id == partyId }
    val subtotal = lines.sumOf { it.amount }
    val disc = parseAmount(discount) ?: 0.0
    val total = (subtotal - disc).coerceAtLeast(0.0)

    Column(Modifier.fillMaxSize()) {
        TopBar("New bill", onBack = { vm.back() })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Panel {
                    Text("Customer", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(party?.name ?: "Walk-in customer", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickParty = true }) { Text("Change") }
                    }
                    if (party == null) Field(walkIn, { walkIn = it }, "Name (optional)")
                    else Text("Unpaid amount goes on ${party.name}'s khata.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    DateField(date, { date = it }, "Bill date")
                }
                SectionTitle("Items") { TextButton(onClick = { picking = true }) { Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Text(" Add item") } }
            }
            if (lines.isEmpty()) item { EmptyState("No items on this bill", "Tap Add item to pick from stock or type your own.") }
            itemsIndexed(lines) { i, l ->
                Row(Modifier.fillMaxWidth().clickable { editLine = i }.padding(start = 20.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(l.name, fontWeight = FontWeight.Medium)
                        Text("${qtyText(l.qty)} × ${money(l.price)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Tabular)
                    }
                    MoneyText(l.amount)
                    IconButton(onClick = { lines.removeAt(i) }) { Icon(Icons.Default.Close, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Hairline(Modifier.padding(start = 20.dp))
            }
            item {
                Spacer(Modifier.height(12.dp))
                Panel {
                    KeyValue("Subtotal", subtotal)
                    AmountField(discount, { discount = it }, "Discount")
                    KeyValue("Total", total, bold = true)
                    Spacer(Modifier.height(8.dp))
                    if (party != null) {
                        AmountField(paid, { paid = it }, "Paid now")
                        Row {
                            TextButton(onClick = { paid = qtyText(total).replace(",", "") }) { Text("Paid in full") }
                            TextButton(onClick = { paid = "" }) { Text("On credit") }
                        }
                    } else {
                        Text("Walk-in bills are paid in full.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                    }
                    Pills(listOf("cash", "bank"), paidMode, { paidMode = it }, label = { if (it == "cash") "Paid in cash" else "Paid to bank" })
                    Spacer(Modifier.height(10.dp))
                    Field(note, { note = it }, "Note on bill (optional)")
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    ErrorLine(err)
                    SaveButton("Save bill  ${money(total)}", enabled = lines.isNotEmpty() && vm.busy == 0) {
                        val p = if (party != null) (parseAmount(paid) ?: 0.0) else total
                        if (disc > subtotal) { err = "Discount is more than the bill."; return@SaveButton }
                        if (p > total + 0.001) { err = "Paid amount is more than the total."; return@SaveButton }
                        val arr = org.json.JSONArray()
                        for (l in lines) arr.put(obj("item_id" to (if (l.itemId > 0) l.itemId else null), "name" to l.name, "qty" to l.qty, "price" to l.price))
                        val body = obj("party_id" to (party?.id ?: 0L), "customer_name" to walkIn.trim(), "date" to date, "lines" to arr,
                            "discount" to disc, "paid" to p, "paid_mode" to paidMode, "note" to note.trim())
                        vm.act("Bill saved", { post("bill_add", body) }) { r -> vm.replaceTop(Route.BillDetail(r.optLong("id"))) }
                    }
                }
            }
        }
    }

    if (pickParty) {
        Sheet("Bill to", { pickParty = false }) {
            Row(Modifier.fillMaxWidth().clickable { partyId = 0; pickParty = false }.padding(vertical = 12.dp)) { Text("Walk-in customer", style = MaterialTheme.typography.titleMedium) }
            Hairline()
            for (p in parties) {
                Row(Modifier.fillMaxWidth().clickable { partyId = p.id; pickParty = false }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (!isZero(p.balance)) MoneyText(p.balance, color = if (p.balance > 0) Ledger.colors.gain else Ledger.colors.loss, size = 13.sp)
                }
                Hairline()
            }
            if (parties.isEmpty()) Text("Add customers in Khata to bill them on credit.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (picking) ItemPicker(items, { picking = false }) { lines.add(it); picking = false }
    editLine?.let { i -> if (i < lines.size) LineSheet(lines[i], { editLine = null }) { lines[i] = it; editLine = null } }
}

@Composable
private fun ItemPicker(items: List<Item>, onClose: () -> Unit, onPick: (BillLine) -> Unit) {
    var query by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf(false) }
    if (custom) { LineSheet(BillLine(0, "", 1.0, 0.0), onClose, onPick); return }
    Sheet("Add item", onClose) {
        Field(query, { query = it }, "Search items")
        OutlinedButton(onClick = { custom = true }, modifier = Modifier.fillMaxWidth()) { Text("Type an item not in stock") }
        Spacer(Modifier.height(8.dp))
        for (it in items.filter { query.isBlank() || it.name.contains(query, true) }.take(60)) {
            Row(Modifier.fillMaxWidth().clickable { onPick(BillLine(it.id, it.name, 1.0, it.salePrice)) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(it.name, style = MaterialTheme.typography.titleMedium)
                    Text("${qtyText(it.qty)} ${it.unit} in stock", fontSize = 12.sp, color = if (it.qty <= 0) Ledger.colors.loss else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                MoneyText(it.salePrice)
            }
            Hairline()
        }
    }
}

@Composable
private fun LineSheet(line: BillLine, onClose: () -> Unit, onSave: (BillLine) -> Unit) {
    var name by remember { mutableStateOf(line.name) }
    var qty by remember { mutableStateOf(qtyText(line.qty)) }
    var price by remember { mutableStateOf(if (line.price > 0) qtyText(line.price).replace(",", "") else "") }
    Sheet(if (line.name.isBlank()) "New line" else line.name, onClose) {
        if (line.itemId == 0L) Field(name, { name = it }, "Item or service")
        Row {
            Field(qty, { qty = it.filter { c -> c.isDigit() || c == '.' } }, "Quantity", Modifier.weight(1f), KeyboardType.Decimal)
            Spacer(Modifier.width(10.dp))
            AmountField(price, { price = it }, "Rate", Modifier.weight(1f))
        }
        val q = parseAmount(qty) ?: 0.0
        val pr = parseAmount(price) ?: 0.0
        KeyValue("Amount", q * pr, bold = true)
        SaveButton("Done", enabled = name.isNotBlank() && q > 0) { onSave(BillLine(line.itemId, name.trim(), q, pr)) }
    }
}

@Composable
fun BillScreen(vm: AppViewModel, id: Long) {
    val ctx = LocalContext.current
    var bill by remember { mutableStateOf<Bill?>(null) }
    var lines by remember { mutableStateOf<List<BillLine>>(emptyList()) }
    var biz by remember { mutableStateOf<Business?>(null) }
    var confirm by remember { mutableStateOf(false) }

    LaunchedEffect(vm.tick, id) {
        vm.load({ get("bill_get", "id" to id) }) { r ->
            bill = r.getJSONObject("bill").toBill()
            lines = r.optJSONArray("lines").mapObj { it.toLine() }
            biz = r.optJSONObject("business")?.let { Business(vm.bizId, it.str("name"), it.str("phone"), it.str("address")) }
        }
    }
    val b = bill
    Column(Modifier.fillMaxSize()) {
        TopBar(if (b != null) "Bill #${b.no}" else "Bill", b?.let { prettyDate(it.date) }, onBack = { vm.back() }) {
            TextButton(onClick = { confirm = true }) { Text("Delete", color = Ledger.colors.loss) }
        }
        if (b == null) return@Column
        LazyColumn(Modifier.weight(1f)) {
            item {
                Panel {
                    Text(b.customer.ifBlank { "Walk-in customer" }, style = MaterialTheme.typography.titleLarge)
                    if (b.phone.isNotBlank()) Text(b.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    for (l in lines) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(l.name, fontWeight = FontWeight.Medium)
                                Text("${qtyText(l.qty)} × ${money(l.price)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, style = Tabular)
                            }
                            MoneyText(l.amount)
                        }
                        Hairline()
                    }
                    Spacer(Modifier.height(8.dp))
                    KeyValue("Subtotal", b.subtotal)
                    if (b.discount > 0) KeyValue("Discount", -b.discount)
                    KeyValue("Total", b.total, bold = true)
                    KeyValue("Paid", b.paid, Ledger.colors.gain)
                    if (b.due > 0) KeyValue("Balance due", b.due, Ledger.colors.loss, bold = true)
                    if (b.note.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(b.note, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (b.partyId > 0) {
                    TextButton(onClick = { vm.open(Route.PartyLedger(b.partyId)) }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Open ${b.customer}'s khata") }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp)) {
            Box(Modifier.weight(1f)) {
                SaveButton("Share PDF") { shareFile(ctx, billPdf(ctx, biz ?: vm.business, b, lines)) }
            }
            if (b.phone.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    SaveButton("WhatsApp", color = Ledger.colors.gain) {
                        openWhatsApp(ctx, b.phone, "Assalam o Alaikum ${b.customer}, your bill #${b.no} from ${vm.bizName} is ${money(b.total)}" +
                            (if (b.due > 0) ". Balance due: ${money(b.due)}." else ". Paid in full. Thank you!"))
                    }
                }
            }
        }
    }
    if (confirm && b != null) {
        Confirm("Delete bill #${b.no}?", "Stock goes back, and its khata and cash entries are removed.", "Delete bill", { confirm = false }) {
            vm.act("Bill deleted", { post("bill_delete", obj("id" to b.id)) }) { vm.back() }
        }
    }
}
