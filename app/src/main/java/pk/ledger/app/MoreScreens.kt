package pk.ledger.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.json.JSONObject

// ---------------- More tab: business overview + menu ----------------

@Composable
fun MoreTab(vm: AppViewModel) {
    var d by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(vm.tick, vm.bizId) { vm.load({ get("dashboard") }) { d = it } }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 8.dp, start = 12.dp)) { BusinessSwitcher(vm, MaterialTheme.colorScheme.onBackground) }
            Spacer(Modifier.height(8.dp))
            val x = d
            if (x != null) {
                InkBand {
                    Text("Today", color = Ledger.colors.onBandSoft, fontSize = 13.sp)
                    Row(Modifier.padding(top = 4.dp)) {
                        BandFigure("Money in", x.optDouble("today_in"), BandGain, Modifier.weight(1f))
                        BandFigure("Money out", x.optDouble("today_out"), BandLoss, Modifier.weight(1f), alignEnd = true)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Panel {
                    KeyValue("Cash in hand", x.optDouble("cash_in_hand"))
                    KeyValue("In bank", x.optDouble("bank_total"))
                    KeyValue("Customers will pay you", x.optDouble("to_get"), Ledger.colors.gain)
                    KeyValue("You will pay suppliers", x.optDouble("to_give"), Ledger.colors.loss)
                    KeyValue("Sales this month (${x.optInt("month_bills")} bills)", x.optDouble("month_sales"))
                    KeyValue("Stock value", x.optDouble("stock_value"))
                    KeyValue("Staff salary payable", x.optDouble("staff_payable"))
                    val low = x.optInt("low_stock")
                    if (low > 0) Text("$low ${if (low == 1) "item is" else "items are"} low on stock", color = Ledger.colors.loss, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 6.dp).clickable { vm.tab = Tab.Stock })
                }
                val due = x.optJSONArray("due_soon").mapObj { it.toParty() }
                if (due.isNotEmpty()) {
                    SectionTitle("Payments to collect this week")
                    for (p in due) { PartyRow(p) { vm.open(Route.PartyLedger(p.id)) }; Hairline(Modifier.padding(start = 70.dp)) }
                }
            }
            SectionTitle("Tools")
            MenuRow(LedgerIcons.People, "Staff", "Attendance, salary and advances") { vm.open(Route.StaffList) }
            MenuRow(LedgerIcons.Chart, "Reports", "Profit, expenses by category, daily cash") { vm.open(Route.Reports) }
            MenuRow(LedgerIcons.Store, "Businesses", "Run more than one shop from one account") { vm.open(Route.Businesses) }
            MenuRow(Icons.Default.Lock, "Settings and security", "App lock, password, backup") { vm.open(Route.Settings) }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------- Reports ----------------

@Composable
fun ReportsScreen(vm: AppViewModel) {
    var month by remember { mutableStateOf(thisMonth()) }
    var r by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(vm.tick, vm.bizId, month) { vm.load({ get("report", "from" to monthStart(month), "to" to monthEnd(month)) }) { r = it } }

    Column(Modifier.fillMaxSize()) {
        TopBar("Reports", vm.bizName, onBack = { vm.back() })
        MonthSwitcher(month) { month = it }
        val x = r ?: return@Column
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                InkBand {
                    Row {
                        BandFigure("Money in", x.optDouble("total_in"), BandGain, Modifier.weight(1f))
                        BandFigure("Money out", x.optDouble("total_out"), BandLoss, Modifier.weight(1f), alignEnd = true)
                    }
                    Spacer(Modifier.height(10.dp))
                    val net = x.optDouble("net")
                    Text((if (net >= 0) "Saved " else "Overspent ") + money(net), color = Color.White, fontWeight = FontWeight.SemiBold, style = Tabular)
                }
                DailyBars(x.optJSONArray("days").mapObj { Triple(it.str("date"), it.optDouble("in"), it.optDouble("out")) }, month)
                SectionTitle("Sales")
                Panel {
                    KeyValue("Sales (${x.optInt("bill_count")} bills)", x.optDouble("sales"))
                    KeyValue("Discounts given", x.optDouble("sales_discount"))
                    KeyValue("Gross profit on stock items", x.optDouble("gross_profit"), Ledger.colors.gain, bold = true)
                }
                SectionTitle("Khata")
                Panel {
                    KeyValue("Credit given this month", x.optDouble("khata_gave"), Ledger.colors.loss)
                    KeyValue("Received this month", x.optDouble("khata_got"), Ledger.colors.gain)
                    KeyValue("Customers owe you now", x.optDouble("khata_to_get"), bold = true)
                    KeyValue("You owe suppliers now", x.optDouble("khata_to_give"), bold = true)
                }
                CategoryBlock("Expenses by category", x.optJSONArray("expense_by_category").mapObj { it.str("category") to it.optDouble("total") }, Ledger.colors.loss)
                CategoryBlock("Income by category", x.optJSONArray("income_by_category").mapObj { it.str("category") to it.optDouble("total") }, Ledger.colors.gain)
            }
        }
    }
}

@Composable
private fun CategoryBlock(title: String, rows: List<Pair<String, Double>>, color: Color) {
    if (rows.isEmpty()) return
    SectionTitle(title)
    val max = rows.maxOf { it.second }.coerceAtLeast(1.0)
    Panel {
        for ((cat, v) in rows) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(cat, Modifier.weight(1f), fontSize = 14.sp)
                MoneyText(v, size = 14.sp)
            }
            Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Ledger.colors.rule)) {
                Box(Modifier.fillMaxWidth((v / max).toFloat()).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
            }
        }
    }
}

/** One thin green/red bar pair per day of the month. */
@Composable
private fun DailyBars(days: List<Triple<String, Double, Double>>, month: String) {
    if (days.isEmpty()) return
    val byDay = days.associateBy { it.first }
    val last = monthEnd(month).takeLast(2).toInt()
    val max = days.maxOf { maxOf(it.second, it.third) }.coerceAtLeast(1.0)
    SectionTitle("Day by day")
    Panel {
        Row(Modifier.fillMaxWidth().height(110.dp), verticalAlignment = Alignment.Bottom) {
            for (d in 1..last) {
                val t = byDay["%s-%02d".format(month, d)]
                Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.Bottom) {
                    val inH = ((t?.second ?: 0.0) / max).toFloat()
                    val outH = ((t?.third ?: 0.0) / max).toFloat()
                    Box(Modifier.weight(1f).fillMaxHeight(inH.coerceAtLeast(0.001f)).background(Ledger.colors.gain))
                    Box(Modifier.weight(1f).fillMaxHeight(outH.coerceAtLeast(0.001f)).background(Ledger.colors.loss))
                }
                Spacer(Modifier.width(1.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text("1", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("Green in, red out", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$last", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

// ---------------- Businesses ----------------

@Composable
fun BusinessesScreen(vm: AppViewModel) {
    var editing by remember { mutableStateOf<Business?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Business?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Businesses", "Each one has its own khata, cash, stock, bills and staff", onBack = { vm.back() }) {
            IconButton(onClick = { adding = true }) { Icon(Icons.Default.Add, "Add business") }
        }
        LazyColumn {
            items(vm.businesses, key = { it.id }) { b ->
                Row(Modifier.fillMaxWidth().clickable { vm.setBiz(b.id) }.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Initial(b.name)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(b.name, style = MaterialTheme.typography.titleMedium)
                        val sub = listOf(b.phone, b.address).filter { it.isNotBlank() }.joinToString(", ")
                        if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (b.id == vm.business?.id) Icon(Icons.Default.Check, "Current", tint = Ledger.colors.gain)
                    TextButton(onClick = { editing = b }) { Text("Edit") }
                }
                Hairline(Modifier.padding(start = 20.dp))
            }
        }
    }
    if (adding) BusinessSheet(vm, null, null) { adding = false }
    editing?.let { b -> BusinessSheet(vm, b, { confirm = b; editing = null }) { editing = null } }
    confirm?.let { b ->
        Confirm("Delete ${b.name}?", "Its records are hidden from the app. You need at least one business.", "Delete", { confirm = null }) { vm.deleteBusiness(b.id) }
    }
}

@Composable
private fun BusinessSheet(vm: AppViewModel, b: Business?, onDelete: (() -> Unit)?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(b?.name ?: "") }
    var phone by remember { mutableStateOf(b?.phone ?: "") }
    var address by remember { mutableStateOf(b?.address ?: "") }
    Sheet(if (b == null) "Add business" else "Edit business", onClose) {
        Field(name, { name = it }, "Business name")
        Field(phone, { phone = it }, "Phone (shown on bills)", keyboard = KeyboardType.Phone)
        Field(address, { address = it }, "Address (shown on bills)")
        SaveButton("Save", enabled = name.isNotBlank()) { vm.saveBusiness(b?.id ?: 0L, name.trim(), phone.trim(), address.trim(), onClose) }
        if (b != null && onDelete != null && vm.businesses.size > 1) {
            TextButton(onClick = onDelete, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Delete business", color = Ledger.colors.loss) }
        }
    }
}

// ---------------- Settings ----------------

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    var nameSheet by remember { mutableStateOf(false) }
    var passSheet by remember { mutableStateOf(false) }
    var pinStep by remember { mutableStateOf(0) } // 1 = enter new, 2 = confirm
    var firstPin by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }
    var confirmOut by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = { vm.back() })
        LazyColumn {
            item {
                Panel {
                    Text(vm.user.name, style = MaterialTheme.typography.titleLarge)
                    Text(vm.user.phone, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SectionTitle("Account")
                MenuRow(Icons.Default.Person, "Change name", "Shown in your account") { nameSheet = true }
                MenuRow(Icons.Default.Lock, "Change password", "Signs out your other phones") { passSheet = true }
                SectionTitle("Security")
                MenuRow(Icons.Default.Lock, if (vm.hasPin()) "Change app lock PIN" else "Turn on app lock",
                    "Ask for a 4-digit PIN when the app opens") { pinStep = 1; pinErr = null }
                if (vm.hasPin()) MenuRow(Icons.Default.Lock, "Turn off app lock", "Open without a PIN") { vm.setPin(null) }
                SectionTitle("Data")
                MenuRow(LedgerIcons.Backup, "Back up ${vm.bizName}", "Save all records as a file you can keep") {
                    vm.load({ get("export") }) { r ->
                        val f = writeCacheFile(ctx, "ledger-backup-" + todayStr() + ".json", r.getJSONObject("backup").toString(2))
                        shareFile(ctx, f, "application/json")
                    }
                }
                SectionTitle("Sign out")
                MenuRow(Icons.Default.ExitToApp, "Sign out", "On this phone") { confirmOut = true }
                MenuRow(Icons.Default.ExitToApp, "Sign out everywhere", "All phones using this account") { confirmAll = true }
                Text("Ledger ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp))
            }
        }
    }

    if (nameSheet) {
        var name by remember { mutableStateOf(vm.user.name) }
        Sheet("Change name", { nameSheet = false }) {
            Field(name, { name = it }, "Your name")
            SaveButton("Save", enabled = name.isNotBlank()) { vm.updateName(name.trim()); nameSheet = false }
        }
    }
    if (passSheet) {
        var old by remember { mutableStateOf("") }
        var new1 by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        Sheet("Change password", { passSheet = false }) {
            OutlinedTextField(old, { old = it }, label = { Text("Current password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
            OutlinedTextField(new1, { new1 = it }, label = { Text("New password (8 or more characters)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
            ErrorLine(err)
            SaveButton("Change password") {
                if (new1.length < 8) { err = "New password must be at least 8 characters."; return@SaveButton }
                vm.act("Password changed", { post("password_change", obj("old_password" to old, "new_password" to new1)) }) { passSheet = false }
            }
        }
    }
    if (pinStep > 0) {
        Dialog(onDismissRequest = { pinStep = 0 }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                PinPad(
                    if (pinStep == 1) "Choose a PIN" else "Enter it again",
                    if (pinStep == 1) "4 digits. You'll need it every time you open the app." else "To make sure it's right.",
                    pinErr,
                    onDone = { p ->
                        if (pinStep == 1) { firstPin = p; pinStep = 2; pinErr = null }
                        else if (p == firstPin) { vm.setPin(p); pinStep = 0 }
                        else { pinStep = 1; pinErr = "PINs didn't match. Choose again." }
                    }
                ) { TextButton(onClick = { pinStep = 0 }) { Text("Cancel") } }
            }
        }
    }
    if (confirmOut) Confirm("Sign out?", "Your records stay safe on the server.", "Sign out", { confirmOut = false }) { vm.logout() }
    if (confirmAll) Confirm("Sign out everywhere?", "Every phone using this account will need to sign in again.", "Sign out all", { confirmAll = false }) {
        vm.act(null, { post("logout_all") }) { vm.logout() }
    }
}
