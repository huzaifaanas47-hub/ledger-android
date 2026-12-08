@file:OptIn(ExperimentalMaterial3Api::class)

package pk.ledger.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// ---------- formatting ----------

fun money(v: Double): String {
    val a = Math.abs(v)
    val s = if (Math.abs(a - Math.rint(a)) < 0.005) String.format(Locale.US, "%,.0f", a) else String.format(Locale.US, "%,.2f", a)
    return "Rs $s"
}

fun qtyText(v: Double): String =
    if (Math.abs(v - Math.rint(v)) < 0.0005) String.format(Locale.US, "%,.0f", v) else String.format(Locale.US, "%,.3f", v).trimEnd('0')

fun isZero(v: Double) = Math.abs(v) < 0.005

private fun fmt(p: String) = SimpleDateFormat(p, Locale.US)

fun todayStr(): String = fmt("yyyy-MM-dd").format(Date())
fun thisMonth(): String = fmt("yyyy-MM").format(Date())

/** "2026-12-08" -> "8 Dec 2026" */
fun prettyDate(d: String): String = runCatching { fmt("d MMM yyyy").format(fmt("yyyy-MM-dd").parse(d)!!) }.getOrDefault(d)
fun shortDate(d: String): String = runCatching { fmt("d MMM").format(fmt("yyyy-MM-dd").parse(d)!!) }.getOrDefault(d)
fun monthLabel(m: String): String = runCatching { fmt("MMMM yyyy").format(fmt("yyyy-MM").parse(m)!!) }.getOrDefault(m)

fun shiftMonth(m: String, by: Int): String {
    val c = Calendar.getInstance()
    c.time = fmt("yyyy-MM").parse(m) ?: Date()
    c.add(Calendar.MONTH, by)
    return fmt("yyyy-MM").format(c.time)
}
fun monthStart(m: String) = "$m-01"
fun monthEnd(m: String): String {
    val c = Calendar.getInstance()
    c.time = fmt("yyyy-MM").parse(m) ?: Date()
    c.set(Calendar.DAY_OF_MONTH, c.getActualMaximum(Calendar.DAY_OF_MONTH))
    return fmt("yyyy-MM-dd").format(c.time)
}

fun parseAmount(s: String): Double? = s.replace(",", "").trim().toDoubleOrNull()

val Tabular = TextStyle(fontFeatureSettings = "tnum")

// ---------- phone actions ----------

fun waNumber(phone: String): String {
    val d = phone.filter { it.isDigit() }
    return if (d.startsWith("0")) "92" + d.drop(1) else d
}
fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(i, "Share"))
}
fun openDialer(ctx: Context, phone: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+" + waNumber(phone)))) }
}
fun openWhatsApp(ctx: Context, phone: String, text: String) {
    val url = "https://wa.me/" + waNumber(phone) + "?text=" + Uri.encode(text)
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

// ---------- building blocks ----------

@Composable
fun MoneyText(v: Double, color: Color = MaterialTheme.colorScheme.onSurface, size: TextUnit = 15.sp, weight: FontWeight = FontWeight.SemiBold, modifier: Modifier = Modifier) {
    Text(money(v), modifier = modifier, color = color, fontSize = size, fontWeight = weight, style = Tabular, maxLines = 1)
}

@Composable
fun Hairline(modifier: Modifier = Modifier) = HorizontalDivider(modifier, thickness = 1.dp, color = Ledger.colors.rule)

@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            Column {
                Text(title, maxLines = 1, style = MaterialTheme.typography.titleLarge)
                if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        },
        navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = actions,
        windowInsets = WindowInsets(0, 0, 0, 0),
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

/** The deep ink band that carries a screen's key totals. */
@Composable
fun InkBand(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp))
            .background(Ledger.colors.band).padding(18.dp),
        content = content
    )
}

@Composable
fun BandFigure(label: String, value: Double, color: Color, modifier: Modifier = Modifier, alignEnd: Boolean = false) {
    Column(modifier, horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
        Text(label, color = Ledger.colors.onBandSoft, fontSize = 13.sp)
        Spacer(Modifier.height(2.dp))
        Text(money(value), color = color, fontSize = 24.sp, fontWeight = FontWeight.Bold, style = Tabular, maxLines = 1)
    }
}

@Composable
fun Initial(name: String, tint: Color = MaterialTheme.colorScheme.primary, size: Dp = 42.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) { Text(name.trim().take(1).uppercase(), color = tint, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
}

@Composable
fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Red/green pair of big buttons at the bottom of a screen. */
@Composable
fun MoneyButtons(leftLabel: String, rightLabel: String, onLeft: () -> Unit, onRight: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Button(onClick = onLeft, colors = ButtonDefaults.buttonColors(containerColor = Ledger.colors.loss, contentColor = Color.White),
            modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(leftLabel, fontWeight = FontWeight.Bold) }
        Button(onClick = onRight, colors = ButtonDefaults.buttonColors(containerColor = Ledger.colors.gain, contentColor = Color.White),
            modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(rightLabel, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun MonthSwitcher(month: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(shiftMonth(month, -1)) }) { Icon(Icons.Default.KeyboardArrowLeft, "Previous month") }
        Text(monthLabel(month), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange(shiftMonth(month, 1)) }, enabled = month < thisMonth()) { Icon(Icons.Default.KeyboardArrowRight, "Next month") }
    }
}

/** A row of choice pills; scrolls sideways when there are many. */
@Composable
fun Pills(options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, label: (String) -> String = { it }) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (o in options) {
            val on = o == selected
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                    .border(BorderStroke(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline), RoundedCornerShape(50))
                    .clickable { onSelect(o) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(label(o), color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

// ---------- forms ----------

@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth().padding(bottom = 10.dp)
    )
}

@Composable
fun AmountField(value: String, onChange: (String) -> Unit, label: String = "Amount", modifier: Modifier = Modifier, big: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || it == '.' }) },
        label = { Text(label) }, singleLine = true, prefix = { Text("Rs ") },
        textStyle = if (big) Tabular.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold) else Tabular.copy(fontSize = 16.sp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth().padding(bottom = 10.dp)
    )
}

private val utc: TimeZone = TimeZone.getTimeZone("UTC")
private fun toMillis(d: String): Long? = runCatching { fmt("yyyy-MM-dd").apply { timeZone = utc }.parse(d)!!.time }.getOrNull()
private fun fromMillis(ms: Long): String = fmt("yyyy-MM-dd").apply { timeZone = utc }.format(Date(ms))

/** Tap to pick a date. Empty value shows the placeholder (used for optional dates). */
@Composable
fun DateField(value: String, onChange: (String) -> Unit, label: String = "Date", optional: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(12.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable { open = true }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.DateRange, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (value.isBlank()) "Not set" else prettyDate(value), fontSize = 16.sp)
        }
        if (optional && value.isNotBlank()) TextButton(onClick = { onChange("") }) { Text("Clear") }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = toMillis(value.ifBlank { todayStr() }))
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onChange(fromMillis(it)) }; open = false }) { Text("Set date") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        ) { DatePicker(state = state) }
    }
}

@Composable
fun SaveButton(text: String, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(52.dp)
    ) { Text(text, fontWeight = FontWeight.Bold) }
}

@Composable
fun ErrorLine(text: String?) {
    if (text != null) Text(text, color = Ledger.colors.loss, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
fun Confirm(title: String, body: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action, color = Ledger.colors.loss) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Label on the left, value on the right; used in summaries. */
@Composable
fun KeyValue(label: String, value: Double, color: Color = MaterialTheme.colorScheme.onSurface, bold: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
        MoneyText(value, color = color, weight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface).border(1.dp, Ledger.colors.rule, RoundedCornerShape(16.dp)).padding(16.dp),
        content = content
    )
}
