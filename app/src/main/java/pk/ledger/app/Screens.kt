package pk.ledger.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- helpers ----------

fun money(v: Double): String {
    val a = Math.abs(v)
    val s = if (a % 1.0 == 0.0) String.format(Locale.US, "%,.0f", a) else String.format(Locale.US, "%,.2f", a)
    return "Rs $s"
}

fun todayString(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

/** 0300 1234567 becomes 923001234567 for WhatsApp links. */
fun waNumber(phone: String): String {
    val d = phone.filter { it.isDigit() }
    return if (d.startsWith("0")) "92" + d.drop(1) else d
}

fun statementText(p: Party, entries: List<Entry>, bal: Double, business: String): String {
    val who = if (business.isNotBlank()) business else "Ledger"
    val sb = StringBuilder()
    sb.append(who).append("\nStatement for ").append(p.name).append("\n\n")
    for (e in entries.reversed()) {
        sb.append(e.date).append("  ").append(if (e.kind == "gave") "Gave " else "Got ").append(money(e.amount))
        if (e.note.isNotBlank()) sb.append("  (").append(e.note).append(")")
        sb.append("\n")
    }
    sb.append("\n")
    when {
        Math.abs(bal) < 0.005 -> sb.append("All settled")
        bal > 0 -> sb.append("Balance due to ").append(who).append(": ").append(money(bal))
        else -> sb.append(who).append(" owes: ").append(money(bal))
    }
    return sb.toString()
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    ctx.startActivity(Intent.createChooser(i, "Share statement"))
}

fun openDialer(ctx: Context, phone: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
}

fun sendReminder(ctx: Context, p: Party, bal: Double, business: String) {
    val who = if (business.isNotBlank()) business else "us"
    val msg = "Assalam o Alaikum ${p.name}, this is a reminder from $who. " +
        "Your pending balance is ${money(bal)}. Please pay when you can. Thank you."
    val url = "https://wa.me/" + waNumber(p.phone) + "?text=" + Uri.encode(msg)
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

// ---------- sign in / sign up ----------

@Composable
fun AuthScreen(vm: AppViewModel) {
    var register by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var business by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("Ledger", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text("Your digital khata", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(28.dp))

        if (register) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Your name") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = business, onValueChange = { business = it }, label = { Text("Business name (optional)") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
        }
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(value = pass, onValueChange = { pass = it },
            label = { Text(if (register) "Password (8+ characters)" else "Password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                if (register) vm.register(name.trim(), business.trim(), phone.trim(), pass)
                else vm.login(phone.trim(), pass)
            },
            enabled = !vm.loading,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text(if (register) "Create account" else "Sign in", fontWeight = FontWeight.Bold) }
        TextButton(onClick = { register = !register }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(if (register) "I already have an account" else "New here? Create an account")
        }
    }
}

// ---------- home: list of parties ----------

@Composable
fun SummaryCard(toGet: Double, toGive: Double) {
    Card(
        Modifier.fillMaxWidth().padding(16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(Modifier.padding(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text("You will get", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(toGet), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Gain)
            }
            Column(Modifier.weight(1f)) {
                Text("You will give", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(toGive), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Loss)
            }
        }
    }
}

@Composable
fun PartyRow(p: Party, onClick: () -> Unit) {
    val settled = Math.abs(p.balance) < 0.005
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) { Text(p.name.take(1).uppercase(), fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, fontWeight = FontWeight.Medium, maxLines = 1)
            if (p.phone.isNotBlank()) {
                Text(p.phone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                if (settled) "Settled" else money(p.balance),
                fontWeight = FontWeight.Bold,
                color = if (settled) MaterialTheme.colorScheme.onSurfaceVariant else if (p.balance > 0) Gain else Loss
            )
            if (!settled) {
                Text(
                    if (p.balance > 0) "You will get" else "You will give",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AddPartyDialog(busy: Boolean, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("customer") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add party") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = type == "customer", onClick = { type = "customer" })
                    Text("Customer")
                    Spacer(Modifier.width(12.dp))
                    RadioButton(selected = type == "supplier", onClick = { type = "supplier" })
                    Text("Supplier")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), phone.trim(), type) }, enabled = name.isNotBlank() && !busy) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val list = vm.parties.filter { it.name.contains(query, ignoreCase = true) || it.phone.contains(query) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.business.isNotBlank()) vm.business else "Ledger", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { vm.loadParties() }) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Log out") }, onClick = { menu = false; vm.logout() })
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add party") }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            SummaryCard(vm.toGet, vm.toGive)
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search name or number") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (list.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (vm.parties.isEmpty()) "No parties yet.\nTap \"Add party\" to start your khata." else "No match found.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                    items(list, key = { p -> p.id }) { p -> PartyRow(p) { vm.openParty(p) } }
                }
            }
        }
    }

    if (showAdd) {
        AddPartyDialog(
            busy = vm.loading,
            onDismiss = { showAdd = false },
            onSave = { n, ph, t -> vm.addParty(n, ph, t) { showAdd = false } }
        )
    }
}

// ---------- one party: entries ----------

@Composable
fun EntryDialog(kind: String, busy: Boolean, onDismiss: () -> Unit, onSave: (Double, String, String) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kind == "gave") "You gave" else "You got") },
        text = {
            Column {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { v -> amount = v.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount (Rs)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, singleLine = true)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Date (YYYY-MM-DD)") }, singleLine = true)
                val err = error
                if (err != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(err, color = Loss, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val a = amount.toDoubleOrNull()
                    if (a == null || a <= 0.0) {
                        error = "Enter a valid amount."
                    } else if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) {
                        error = "Date must look like 2026-12-31."
                    } else {
                        onSave(a, note.trim(), date)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartyScreen(vm: AppViewModel) {
    val party = vm.selected ?: return
    val ctx = LocalContext.current
    var entryKind by remember { mutableStateOf<String?>(null) }
    var toDelete by remember { mutableStateOf<Entry?>(null) }
    var confirmParty by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val bal = vm.entriesBalance
    val settled = Math.abs(bal) < 0.005

    BackHandler { vm.closeParty() }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.closeParty() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(party.name, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (party.phone.isNotBlank()) Text(party.phone, fontSize = 12.sp)
                    }
                },
                actions = {
                    if (party.phone.isNotBlank()) {
                        IconButton(onClick = { openDialer(ctx, party.phone) }) { Icon(Icons.Default.Phone, contentDescription = "Call") }
                    }
                    IconButton(onClick = { shareText(ctx, statementText(party, vm.entries, bal, vm.business)) }) {
                        Icon(Icons.Default.Share, contentDescription = "Share statement")
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Menu") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Delete party") }, onClick = { menu = false; confirmParty = true })
                        }
                    }
                }
            )
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { entryKind = "gave" },
                    colors = ButtonDefaults.buttonColors(containerColor = Loss, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("You gave", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = { entryKind = "got" },
                    colors = ButtonDefaults.buttonColors(containerColor = Gain, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(52.dp)
                ) { Text("You got", fontWeight = FontWeight.Bold) }
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Card(
                Modifier.fillMaxWidth().padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(
                        if (settled) "All settled" else if (bal > 0) "You will get" else "You will give",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        money(bal), fontSize = 28.sp, fontWeight = FontWeight.Bold,
                        color = if (settled) MaterialTheme.colorScheme.onSurface else if (bal > 0) Gain else Loss
                    )
                    if (bal > 0 && party.phone.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { sendReminder(ctx, party, bal, vm.business) }) { Text("Send WhatsApp reminder") }
                    }
                }
            }

            if (vm.entries.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No entries yet.\nUse the buttons below to add one.", textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 8.dp)) {
                    items(vm.entries, key = { e -> e.id }) { e ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.date, fontWeight = FontWeight.Medium)
                                if (e.note.isNotBlank()) {
                                    Text(e.note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(e.amount), fontWeight = FontWeight.Bold, color = if (e.kind == "gave") Loss else Gain)
                                Text(if (e.kind == "gave") "You gave" else "You got", fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { toDelete = e }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    val kind = entryKind
    if (kind != null) {
        EntryDialog(
            kind = kind,
            busy = vm.loading,
            onDismiss = { entryKind = null },
            onSave = { amount, note, date -> vm.addEntry(kind, amount, note, date) { entryKind = null } }
        )
    }

    val del = toDelete
    if (del != null) {
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this entry?") },
            text = { Text("${money(del.amount)} on ${del.date} will be removed.") },
            confirmButton = { TextButton(onClick = { vm.deleteEntry(del); toDelete = null }) { Text("Delete", color = Loss) } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } }
        )
    }

    if (confirmParty) {
        AlertDialog(
            onDismissRequest = { confirmParty = false },
            title = { Text("Delete ${party.name}?") },
            text = { Text("This party will be removed from your list.") },
            confirmButton = { TextButton(onClick = { confirmParty = false; vm.deleteParty() }) { Text("Delete", color = Loss) } },
            dismissButton = { TextButton(onClick = { confirmParty = false }) { Text("Cancel") } }
        )
    }
}
