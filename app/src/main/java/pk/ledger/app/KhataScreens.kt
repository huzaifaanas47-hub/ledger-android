package pk.ledger.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---------------- Khata tab: customers and suppliers ----------------

@Composable
fun BusinessSwitcher(vm: AppViewModel, color: Color) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable { open = true }.padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(LedgerIcons.Store, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(vm.bizName, color = color, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, "Switch business", tint = color)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (b in vm.businesses) {
                DropdownMenuItem(
                    text = { Text(b.name, fontWeight = if (b.id == vm.business?.id) FontWeight.Bold else FontWeight.Normal) },
                    onClick = { open = false; vm.setBiz(b.id) }
                )
            }
            DropdownMenuItem(text = { Text("Add or edit businesses") }, onClick = { open = false; vm.open(Route.Businesses) })
        }
    }
}

@Composable
fun KhataTab(vm: AppViewModel) {
    var parties by remember { mutableStateOf<List<Party>?>(null) }
    var toGet by remember { mutableStateOf(0.0) }
    var toGive by remember { mutableStateOf(0.0) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(vm.tick, vm.bizId) {
        vm.load({ get("parties") }) { r ->
            parties = r.optJSONArray("parties").mapObj { it.toParty() }
            toGet = r.optDouble("to_get", 0.0); toGive = r.optDouble("to_give", 0.0)
        }
    }
    val all = parties ?: emptyList()
    val list = all.filter {
        (filter == "All" || (filter == "Customers" && it.type == "customer") || (filter == "Suppliers" && it.type == "supplier")) &&
            (query.isBlank() || it.name.contains(query, true) || it.phone.contains(query.filter { c -> c.isDigit() }.ifEmpty { "\u0000" }))
    }
    val dueCount = all.count { it.balance > 0 && it.dueDate.isNotBlank() && it.dueDate <= todayStr() }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.fillMaxWidth().background(Ledger.colors.band).statusBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 20.dp)) {
                    BusinessSwitcher(vm, Color.White)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.padding(horizontal = 8.dp)) {
                        BandFigure("You will get", toGet, BandGain, Modifier.weight(1f))
                        BandFigure("You will give", toGive, BandLoss, Modifier.weight(1f), alignEnd = true)
                    }
                    if (dueCount > 0) {
                        Spacer(Modifier.height(12.dp))
                        Text("$dueCount ${if (dueCount == 1) "payment is" else "payments are"} due to collect today",
                            color = Ledger.colors.onBandSoft, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, placeholder = { Text("Search name or number") },
                    leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)
                )
                Pills(listOf("All", "Customers", "Suppliers"), filter, { filter = it }, Modifier.padding(horizontal = 16.dp))
                Spacer(Modifier.height(8.dp))
            }
            if (parties != null && list.isEmpty()) {
                item {
                    if (all.isEmpty()) EmptyState("Start your khata", "Add a customer or supplier, then record what you gave and what you got.")
                    else EmptyState("No match", "Nobody matches \"$query\".")
                }
            }
            items(list, key = { it.id }) { p ->
                PartyRow(p) { vm.open(Route.PartyLedger(p.id)) }
                Hairline(Modifier.padding(start = 70.dp))
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add party") },
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
    if (adding) PartySheet(vm, null) { adding = false }
}

@Composable
fun PartyRow(p: Party, onClick: () -> Unit) {
    val settled = isZero(p.balance)
    val color = if (settled) MaterialTheme.colorScheme.onSurfaceVariant else if (p.balance > 0) Ledger.colors.gain else Ledger.colors.loss
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Initial(p.name, if (p.type == "supplier") MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            val sub = buildString {
                append(if (p.type == "supplier") "Supplier" else "Customer")
                if (p.lastDate.isNotBlank()) append(", last entry ").append(shortDate(p.lastDate))
            }
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            if (p.balance > 0 && p.dueDate.isNotBlank()) {
                val late = p.dueDate <= todayStr()
                Text("Collect by ${shortDate(p.dueDate)}", fontSize = 12.sp, color = if (late) Ledger.colors.loss else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (settled) Text("Settled", color = color, fontSize = 14.sp)
            else {
                MoneyText(p.balance, color = color, size = 16.sp, weight = FontWeight.Bold)
                Text(if (p.balance > 0) "you'll get" else "you'll give", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun PartySheet(vm: AppViewModel, party: Party?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(party?.name ?: "") }
    var phone by remember { mutableStateOf(party?.phone?.let { if (it.startsWith("92") && it.length == 12) "0" + it.drop(2) else it } ?: "") }
    var type by remember { mutableStateOf(party?.type ?: "customer") }
    var address by remember { mutableStateOf(party?.address ?: "") }
    var due by remember { mutableStateOf(party?.dueDate ?: "") }
    var opening by remember { mutableStateOf("") }
    var openingSide by remember { mutableStateOf("They owe me") }

    Sheet(if (party == null) "Add party" else "Edit party", onClose) {
        Pills(listOf("customer", "supplier"), type, { type = it }, label = { if (it == "customer") "Customer" else "Supplier" })
        Spacer(Modifier.height(14.dp))
        Field(name, { name = it }, "Name")
        Field(phone, { phone = it }, "Phone (optional)", keyboard = KeyboardType.Phone)
        Field(address, { address = it }, "Address (optional)")
        if (party == null) {
            AmountField(opening, { opening = it }, "Opening balance (optional)")
            if (opening.isNotBlank()) {
                Pills(listOf("They owe me", "I owe them"), openingSide, { openingSide = it })
                Spacer(Modifier.height(12.dp))
            }
        }
        DateField(due, { due = it }, "Collect payment by", optional = true)
        SaveButton("Save", enabled = name.isNotBlank()) {
            val ob = parseAmount(opening) ?: 0.0
            val body = obj("id" to party?.id, "name" to name.trim(), "phone" to phone.trim(), "type" to type, "address" to address.trim(),
                "due_date" to due, "opening" to (if (openingSide == "They owe me") ob else -ob))
            vm.act("Saved", { post(if (party == null) "party_add" else "party_update", body) }) { onClose() }
        }
    }
}

// ---------------- One party's register ----------------

@Composable
fun PartyLedgerScreen(vm: AppViewModel, id: Long) {
    val ctx = LocalContext.current
    var party by remember { mutableStateOf<Party?>(null) }
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var balance by remember { mutableStateOf(0.0) }
    var newKind by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var editParty by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(vm.tick, id) {
        vm.load({ get("entries", "party_id" to id) }) { r ->
            party = r.getJSONObject("party").let { o ->
                Party(o.getLong("id"), o.str("name"), o.str("phone"), o.str("type"), o.str("address"), o.str("due_date"), r.optDouble("balance"), "")
            }
            entries = r.optJSONArray("entries").mapObj { it.toEntry() }
            balance = r.optDouble("balance", 0.0)
        }
    }
    val p = party
    Column(Modifier.fillMaxSize()) {
        TopBar(p?.name ?: "", p?.phone, onBack = { vm.back() }) {
            if (p != null && p.phone.isNotBlank()) IconButton(onClick = { openDialer(ctx, p.phone) }) { Icon(Icons.Default.Call, "Call") }
            IconButton(onClick = { editParty = true }) { Icon(Icons.Default.Edit, "Edit party") }
            Box {
                TextButton(onClick = { menu = true }) { Text("More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Share as text") }, onClick = {
                        menu = false
                        if (p != null) shareText(ctx, statementText(vm.bizName, p, entries, balance))
                    })
                    DropdownMenuItem(text = { Text("Delete party", color = Ledger.colors.loss) }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        if (p == null) return@Column

        // Balance block
        val settled = isZero(balance)
        Panel {
            Text(if (settled) "All settled" else if (balance > 0) "${p.name} will pay you" else "You will pay ${p.name}",
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            MoneyText(balance, color = if (settled) MaterialTheme.colorScheme.onSurface else if (balance > 0) Ledger.colors.gain else Ledger.colors.loss,
                size = 32.sp, weight = FontWeight.Bold)
            if (balance > 0 && p.dueDate.isNotBlank()) {
                Text("Collect by ${prettyDate(p.dueDate)}", color = if (p.dueDate <= todayStr()) Ledger.colors.loss else MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (balance > 0 && p.phone.isNotBlank()) {
                    OutlinedButton(onClick = { openWhatsApp(ctx, p.phone, reminderText(vm.bizName, p, balance)) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(LedgerIcons.WhatsApp, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Remind")
                    }
                }
                OutlinedButton(onClick = { shareFile(ctx, statementPdf(ctx, vm.business, p, entries, balance)) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Icon(LedgerIcons.Pdf, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("PDF")
                }
                if (p.type == "customer") {
                    OutlinedButton(onClick = { vm.open(Route.NewBill(p.id)) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(LedgerIcons.Bill, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Bill")
                    }
                }
            }
        }

        // The register: ruled rows with a red margin line, gave and got in their own columns.
        Spacer(Modifier.height(14.dp))
        RegisterHeader()
        LazyColumn(Modifier.weight(1f)) {
            if (entries.isEmpty()) item { EmptyState("No entries yet", "Use the buttons below to record money you gave or got.") }
            items(entries, key = { it.id }) { e -> RegisterRow(e) { editing = e } }
        }
        MoneyButtons("You gave", "You got", { newKind = "gave" }, { newKind = "got" })
    }

    newKind?.let { k -> EntrySheet(vm, id, k, null) { newKind = null } }
    editing?.let { e -> EntrySheet(vm, id, e.kind, e) { editing = null } }
    if (editParty && p != null) PartySheet(vm, p) { editParty = false }
    if (confirmDelete && p != null) {
        Confirm("Delete ${p.name}?", "They will be removed from your khata.", "Delete", { confirmDelete = false }) {
            vm.act("Party deleted", { post("party_delete", obj("id" to p.id)) }) { vm.back() }
        }
    }
}

private val colGave = 96.dp
private val colGot = 96.dp

@Composable
private fun RegisterHeader() {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
        Text("Entry", Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("You gave", Modifier.width(colGave), fontSize = 12.sp, color = Ledger.colors.loss, textAlign = TextAlign.End)
        Text("You got", Modifier.width(colGot), fontSize = 12.sp, color = Ledger.colors.gain, textAlign = TextAlign.End)
    }
}

@Composable
private fun RegisterRow(e: Entry, onClick: () -> Unit) {
    val margin = Ledger.colors.margin
    val rule = Ledger.colors.rule
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).clickable(onClick = onClick)
            .drawBehind {
                drawLine(margin, Offset(10.dp.toPx(), 0f), Offset(10.dp.toPx(), size.height), strokeWidth = 1.5f)
                drawLine(rule, Offset(0f, size.height - 0.5f), Offset(size.width, size.height - 0.5f), strokeWidth = 1f)
            }
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(prettyDate(e.date), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (e.note.isNotBlank()) Text(e.note, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            Text("Bal. " + (if (e.running < 0) "-" else "") + money(e.running), fontSize = 11.sp, style = Tabular,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.width(colGave), contentAlignment = Alignment.CenterEnd) {
            if (e.kind == "gave") MoneyText(e.amount, color = Ledger.colors.loss)
        }
        Box(Modifier.width(colGot), contentAlignment = Alignment.CenterEnd) {
            if (e.kind == "got") MoneyText(e.amount, color = Ledger.colors.gain)
        }
    }
}

@Composable
fun EntrySheet(vm: AppViewModel, partyId: Long, kind0: String, entry: Entry?, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(kind0) }
    var amount by remember { mutableStateOf(entry?.let { qtyText(it.amount).replace(",", "") } ?: "") }
    var note by remember { mutableStateOf(entry?.note ?: "") }
    var date by remember { mutableStateOf(entry?.date ?: todayStr()) }
    var err by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val color = if (kind == "gave") Ledger.colors.loss else Ledger.colors.gain

    Sheet(if (entry == null) (if (kind == "gave") "You gave" else "You got") else "Edit entry", onClose) {
        if (entry != null && entry.billId > 0) {
            Text("This entry came from a bill. Open Bills to change or delete it.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            SaveButton("Open bill") { onClose(); vm.open(Route.BillDetail(entry.billId)) }
            return@Sheet
        }
        if (entry != null) {
            Pills(listOf("gave", "got"), kind, { kind = it }, label = { if (it == "gave") "You gave" else "You got" })
            Spacer(Modifier.height(12.dp))
        }
        AmountField(amount, { amount = it }, big = true)
        Field(note, { note = it }, "Note, e.g. items or bill number")
        DateField(date, { date = it })
        ErrorLine(err)
        SaveButton("Save", color = color) {
            val a = parseAmount(amount)
            if (a == null || a <= 0) { err = "Enter an amount more than zero."; return@SaveButton }
            val body = obj("id" to entry?.id, "party_id" to partyId, "kind" to kind, "amount" to a, "note" to note.trim(), "date" to date)
            vm.act("Saved", { post(if (entry == null) "entry_add" else "entry_update", body) }) { onClose() }
        }
        if (entry != null) {
            TextButton(onClick = { confirm = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Delete entry", color = Ledger.colors.loss) }
        }
    }
    if (confirm && entry != null) {
        Confirm("Delete this entry?", "${money(entry.amount)} on ${prettyDate(entry.date)} will be removed.", "Delete", { confirm = false }) {
            vm.act("Entry deleted", { post("entry_delete", obj("id" to entry.id)) }) { onClose() }
        }
    }
}

fun reminderText(biz: String, p: Party, bal: Double): String =
    "Assalam o Alaikum ${p.name}, this is a reminder from $biz. Your pending balance is ${money(bal)}" +
        (if (p.dueDate.isNotBlank()) ", due on ${prettyDate(p.dueDate)}" else "") + ". Please pay when you can. Thank you."

fun statementText(biz: String, p: Party, entries: List<Entry>, bal: Double): String {
    val sb = StringBuilder("$biz\nStatement for ${p.name}\n\n")
    for (e in entries.reversed()) {
        sb.append(prettyDate(e.date)).append("  ").append(if (e.kind == "gave") "Gave " else "Got ").append(money(e.amount))
        if (e.note.isNotBlank()) sb.append("  (").append(e.note).append(")")
        sb.append('\n')
    }
    sb.append('\n').append(when { isZero(bal) -> "All settled"; bal > 0 -> "Balance to pay: ${money(bal)}"; else -> "$biz owes: ${money(bal)}" })
    return sb.toString()
}
