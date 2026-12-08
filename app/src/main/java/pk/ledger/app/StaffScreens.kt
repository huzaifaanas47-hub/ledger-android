package pk.ledger.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.util.Calendar

private val attNames = mapOf("P" to "Present", "A" to "Absent", "H" to "Half day", "L" to "Leave")

@Composable
private fun attColor(s: String): Color = when (s) {
    "P" -> Ledger.colors.gain
    "A" -> Ledger.colors.loss
    "H" -> Color(0xFFE0A100)
    "L" -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun StaffListScreen(vm: AppViewModel) {
    var staff by remember { mutableStateOf<List<Staff>?>(null) }
    var total by remember { mutableStateOf(0.0) }
    var adding by remember { mutableStateOf(false) }
    val today = todayStr()

    LaunchedEffect(vm.tick, vm.bizId) {
        vm.load({ get("staff", "month" to thisMonth()) }) { r ->
            staff = r.optJSONArray("staff").mapObj { it.toStaff() }
            total = r.optDouble("total_payable", 0.0)
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar("Staff", monthLabel(thisMonth()), onBack = { vm.back() })
            InkBand { BandFigure("Salary payable this month", total, Color.White) }
            SectionTitle("Today's attendance")
            LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                val list = staff ?: emptyList()
                if (staff != null && list.isEmpty()) item { EmptyState("No staff yet", "Add your workers to mark attendance and keep track of salary and advances.") }
                items(list, key = { it.id }) { s ->
                    Column(Modifier.fillMaxWidth().clickable { vm.open(Route.StaffDetail(s.id)) }.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Initial(s.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium)
                                Text("${money(s.salary)} ${if (s.salaryType == "daily") "a day" else "a month"}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                MoneyText(s.summary?.payable ?: 0.0, weight = FontWeight.Bold)
                                Text("payable", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 54.dp)) {
                            for (code in listOf("P", "A", "H", "L")) {
                                val on = s.today == code
                                val c = attColor(code)
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(if (on) c else Color.Transparent)
                                        .border(1.dp, c, RoundedCornerShape(50))
                                        .clickable { vm.act(null, { post("attendance_set", obj("staff_id" to s.id, "date" to today, "status" to if (on) "" else code)) }) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) { Text(attNames[code]!!, fontSize = 12.sp, color = if (on) Color.White else c, fontWeight = FontWeight.Medium) }
                            }
                        }
                    }
                    Hairline(Modifier.padding(start = 20.dp))
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add staff") },
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
    if (adding) StaffSheet(vm, null) { adding = false }
}

@Composable
fun StaffSheet(vm: AppViewModel, s: Staff?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(s?.name ?: "") }
    var phone by remember { mutableStateOf(s?.phone ?: "") }
    var salary by remember { mutableStateOf(s?.let { qtyText(it.salary).replace(",", "") } ?: "") }
    var type by remember { mutableStateOf(s?.salaryType ?: "monthly") }
    var joined by remember { mutableStateOf(s?.joined ?: "") }
    var confirm by remember { mutableStateOf(false) }
    Sheet(if (s == null) "Add staff" else "Edit staff", onClose) {
        Field(name, { name = it }, "Name")
        Field(phone, { phone = it }, "Phone (optional)", keyboard = KeyboardType.Phone)
        Pills(listOf("monthly", "daily"), type, { type = it }, label = { if (it == "monthly") "Monthly salary" else "Daily wage" })
        Spacer(Modifier.height(10.dp))
        AmountField(salary, { salary = it }, if (type == "monthly") "Salary per month" else "Wage per day")
        DateField(joined, { joined = it }, "Joining date", optional = true)
        SaveButton("Save", enabled = name.isNotBlank()) {
            val body = obj("id" to s?.id, "name" to name.trim(), "phone" to phone.trim(), "salary" to (parseAmount(salary) ?: 0.0), "salary_type" to type, "joined" to joined)
            vm.act("Saved", { post(if (s == null) "staff_add" else "staff_update", body) }) { onClose() }
        }
        if (s != null) TextButton(onClick = { confirm = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Remove staff member", color = Ledger.colors.loss) }
    }
    if (confirm && s != null) {
        Confirm("Remove ${s.name}?", "Their attendance and payment history stays in your backup.", "Remove", { confirm = false }) {
            vm.act("Removed", { post("staff_delete", obj("id" to s.id)) }) { onClose(); vm.back() }
        }
    }
}

@Composable
fun StaffScreen(vm: AppViewModel, id: Long) {
    var month by remember { mutableStateOf(thisMonth()) }
    var staff by remember { mutableStateOf<Staff?>(null) }
    var att by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var pays by remember { mutableStateOf<List<StaffPay>>(emptyList()) }
    var sum by remember { mutableStateOf<StaffSummary?>(null) }
    var edit by remember { mutableStateOf(false) }
    var payKind by remember { mutableStateOf<String?>(null) }
    var delPay by remember { mutableStateOf<StaffPay?>(null) }

    LaunchedEffect(vm.tick, id, month) {
        vm.load({ get("staff_month", "staff_id" to id, "month" to month) }) { r ->
            staff = r.getJSONObject("staff").toStaff()
            val a: JSONObject = r.optJSONObject("attendance") ?: JSONObject()
            att = a.keys().asSequence().associateWith { a.getString(it) }
            pays = r.optJSONArray("payments").mapObj { it.toPay() }
            sum = r.optJSONObject("summary")?.toSummary()
        }
    }
    val s = staff
    Column(Modifier.fillMaxSize()) {
        TopBar(s?.name ?: "", s?.let { "${money(it.salary)} ${if (it.salaryType == "daily") "a day" else "a month"}" }, onBack = { vm.back() }) {
            IconButton(onClick = { edit = true }) { Icon(Icons.Default.Edit, "Edit staff") }
        }
        if (s == null) return@Column
        LazyColumn(Modifier.weight(1f)) {
            item {
                MonthSwitcher(month) { month = it }
                AttendanceCalendar(month, att) { date, cur ->
                    val next = when (cur) { "" -> "P"; "P" -> "A"; "A" -> "H"; "H" -> "L"; else -> "" }
                    vm.act(null, { post("attendance_set", obj("staff_id" to id, "date" to date, "status" to next)) })
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for ((code, label) in attNames) Text("$label ${when (code) { "P" -> sum?.present; "A" -> sum?.absent; "H" -> sum?.half; else -> sum?.leave } ?: 0}",
                        fontSize = 12.sp, color = attColor(code), fontWeight = FontWeight.Medium)
                }
                Text("Tap a day to mark it. Each tap moves to the next: present, absent, half day, leave, blank.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                sum?.let { m ->
                    Panel {
                        KeyValue("Earned this month", m.earned)
                        if (m.bonus > 0) KeyValue("Bonus", m.bonus)
                        KeyValue("Salary paid", -m.paid)
                        KeyValue("Advance taken", -m.advance)
                        Hairline(Modifier.padding(vertical = 4.dp))
                        KeyValue(if (m.payable >= 0) "Still to pay" else "Paid extra", m.payable, if (m.payable >= 0) Ledger.colors.loss else Ledger.colors.gain, bold = true)
                    }
                }
                SectionTitle("Payments in ${monthLabel(month)}")
            }
            if (pays.isEmpty()) item { EmptyState("No payments", "Salary, advances and bonuses you pay show here and in the cash book.") }
            items(pays, key = { it.id }) { p ->
                Row(Modifier.fillMaxWidth().clickable { delPay = p }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.kind.replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.Medium)
                        Text(listOf(prettyDate(p.date), p.note).filter { it.isNotBlank() }.joinToString(", "), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    MoneyText(p.amount, color = Ledger.colors.loss)
                }
                Hairline(Modifier.padding(start = 20.dp))
            }
        }
        MoneyButtons("Give advance", "Pay salary", { payKind = "advance" }, { payKind = "salary" })
    }
    if (edit && s != null) StaffSheet(vm, s) { edit = false }
    payKind?.let { k -> if (s != null) PaySheet(vm, s, k, sum?.payable ?: 0.0) { payKind = null } }
    delPay?.let { p ->
        Confirm("Delete this payment?", "${money(p.amount)} on ${prettyDate(p.date)} will be removed from staff and cash book.", "Delete", { delPay = null }) {
            vm.act("Payment deleted", { post("staff_pay_delete", obj("id" to p.id)) })
        }
    }
}

@Composable
private fun AttendanceCalendar(month: String, att: Map<String, String>, onTap: (String, String) -> Unit) {
    val cal = Calendar.getInstance()
    val parts = month.split("-")
    cal.set(parts[0].toInt(), parts[1].toInt() - 1, 1)
    val firstDow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0
    val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val today = todayStr()
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row {
            for (d in listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")) {
                Text(d, Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Spacer(Modifier.height(4.dp))
        val cells = firstDow + days
        for (row in 0 until (cells + 6) / 7) {
            Row {
                for (col in 0 until 7) {
                    val day = row * 7 + col - firstDow + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                        if (day in 1..days) {
                            val date = "%s-%02d".format(month, day)
                            val st = att[date] ?: ""
                            val c = attColor(st)
                            val future = date > today
                            Box(
                                Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                    .background(if (st.isNotEmpty()) c.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                                    .border(if (date == today) 1.5.dp else 0.dp, if (date == today) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
                                    .clickable(enabled = !future) { onTap(date, st) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$day", fontSize = 13.sp, color = if (future) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
                                    if (st.isNotEmpty()) Text(st, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = c)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaySheet(vm: AppViewModel, s: Staff, kind0: String, payable: Double, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(kind0) }
    var amount by remember { mutableStateOf(if (kind0 == "salary" && payable > 0) qtyText(payable).replace(",", "") else "") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayStr()) }
    var toCash by remember { mutableStateOf("Yes") }
    var err by remember { mutableStateOf<String?>(null) }
    Sheet("Pay ${s.name}", onClose) {
        Pills(listOf("salary", "advance", "bonus"), kind, { kind = it }, label = { it.replaceFirstChar { c -> c.uppercase() } })
        Spacer(Modifier.height(12.dp))
        AmountField(amount, { amount = it }, big = true)
        Field(note, { note = it }, "Note (optional)")
        DateField(date, { date = it })
        Text("Also record in cash book?", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Pills(listOf("Yes", "No"), toCash, { toCash = it })
        Spacer(Modifier.height(10.dp))
        ErrorLine(err)
        SaveButton("Save payment") {
            val a = parseAmount(amount)
            if (a == null || a <= 0) { err = "Enter an amount more than zero."; return@SaveButton }
            vm.act("Payment saved", { post("staff_pay_add", obj("staff_id" to s.id, "kind" to kind, "amount" to a, "note" to note.trim(), "date" to date, "to_cashbook" to (toCash == "Yes"))) }) { onClose() }
        }
    }
}
