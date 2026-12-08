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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StockTab(vm: AppViewModel) {
    var items by remember { mutableStateOf<List<Item>?>(null) }
    var value by remember { mutableStateOf(0.0) }
    var lowCount by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var onlyLow by remember { mutableStateOf("All items") }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(vm.tick, vm.bizId) {
        vm.load({ get("items") }) { r ->
            items = r.optJSONArray("items").mapObj { it.toItem() }
            value = r.optDouble("stock_value", 0.0); lowCount = r.optInt("low_count", 0)
        }
    }
    val all = items ?: emptyList()
    val list = all.filter { (onlyLow == "All items" || it.isLow) && (query.isBlank() || it.name.contains(query, true)) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 12.dp)) {
                    Text("Stock", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp))
                    Spacer(Modifier.height(12.dp))
                    InkBand {
                        Row {
                            BandFigure("Stock value at cost", value, Color.White, Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Low stock", color = Ledger.colors.onBandSoft, fontSize = 13.sp)
                                Text("$lowCount ${if (lowCount == 1) "item" else "items"}", color = if (lowCount > 0) BandLoss else Color.White,
                                    fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, placeholder = { Text("Search items") },
                        leadingIcon = { Icon(Icons.Default.Search, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 10.dp)
                    )
                    Pills(listOf("All items", "Low stock"), onlyLow, { onlyLow = it }, Modifier.padding(horizontal = 16.dp))
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (items != null && list.isEmpty()) item {
                if (all.isEmpty()) EmptyState("No items yet", "Add the things you sell. Bills will take them out of stock for you.")
                else EmptyState("Nothing here", "No items match.")
            }
            items(list, key = { it.id }) { it2 ->
                ItemRow(it2) { vm.open(Route.ItemDetail(it2.id)) }
                Hairline(Modifier.padding(start = 20.dp))
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add item") },
            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
    if (adding) ItemSheet(vm, null) { adding = false }
}

@Composable
private fun ItemRow(it: Item, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(it.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Text("Sells at ${money(it.salePrice)} / ${it.unit}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${qtyText(it.qty)} ${it.unit}", fontWeight = FontWeight.Bold, fontSize = 16.sp, style = Tabular,
                color = if (it.isLow || it.qty <= 0) Ledger.colors.loss else MaterialTheme.colorScheme.onSurface)
            if (it.isLow) Text("Low stock", fontSize = 11.sp, color = Ledger.colors.loss)
        }
    }
}

@Composable
fun ItemSheet(vm: AppViewModel, item: Item?, onClose: () -> Unit) {
    var name by remember { mutableStateOf(item?.name ?: "") }
    var unit by remember { mutableStateOf(item?.unit ?: "pcs") }
    var sale by remember { mutableStateOf(item?.let { qtyText(it.salePrice).replace(",", "") } ?: "") }
    var cost by remember { mutableStateOf(item?.let { qtyText(it.costPrice).replace(",", "") } ?: "") }
    var low by remember { mutableStateOf(item?.let { if (it.lowStock > 0) qtyText(it.lowStock) else "" } ?: "") }
    var opening by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }

    Sheet(if (item == null) "Add item" else "Edit item", onClose) {
        Field(name, { name = it }, "Item name")
        Pills(listOf("pcs", "kg", "g", "litre", "box", "dozen", "metre", "pack"), unit, { unit = it })
        Spacer(Modifier.height(10.dp))
        Row {
            AmountField(sale, { sale = it }, "Sale price", Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            AmountField(cost, { cost = it }, "Cost price", Modifier.weight(1f))
        }
        Row {
            if (item == null) {
                Field(opening, { opening = it.filter { c -> c.isDigit() || c == '.' } }, "Opening stock", Modifier.weight(1f), KeyboardType.Decimal)
                Spacer(Modifier.width(10.dp))
            }
            Field(low, { low = it.filter { c -> c.isDigit() || c == '.' } }, "Warn when below", Modifier.weight(1f), KeyboardType.Decimal)
        }
        SaveButton("Save", enabled = name.isNotBlank()) {
            val body = obj("id" to item?.id, "name" to name.trim(), "unit" to unit, "sale_price" to (parseAmount(sale) ?: 0.0),
                "cost_price" to (parseAmount(cost) ?: 0.0), "low_stock" to (parseAmount(low) ?: 0.0), "opening_qty" to (parseAmount(opening) ?: 0.0))
            vm.act("Saved", { post(if (item == null) "item_add" else "item_update", body) }) { onClose() }
        }
        if (item != null) TextButton(onClick = { confirm = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Delete item", color = Ledger.colors.loss) }
    }
    if (confirm && item != null) {
        Confirm("Delete ${item.name}?", "The item will be removed from your stock list. Old bills keep it.", "Delete", { confirm = false }) {
            vm.act("Item deleted", { post("item_delete", obj("id" to item.id)) }) { onClose(); vm.back() }
        }
    }
}

@Composable
fun ItemScreen(vm: AppViewModel, id: Long) {
    var item by remember { mutableStateOf<Item?>(null) }
    var moves by remember { mutableStateOf<List<StockMove>>(emptyList()) }
    var moveKind by remember { mutableStateOf<String?>(null) }
    var edit by remember { mutableStateOf(false) }
    var delMove by remember { mutableStateOf<StockMove?>(null) }

    LaunchedEffect(vm.tick, id) {
        vm.load({ get("item_moves", "item_id" to id) }) { r ->
            item = r.getJSONObject("item").toItem()
            moves = r.optJSONArray("moves").mapObj { it.toMove() }
        }
    }
    val it0 = item
    Column(Modifier.fillMaxSize()) {
        TopBar(it0?.name ?: "", it0?.let { "Sells at ${money(it.salePrice)} / ${it.unit}" }, onBack = { vm.back() }) {
            IconButton(onClick = { edit = true }) { Icon(Icons.Default.Edit, "Edit item") }
        }
        if (it0 == null) return@Column
        Panel {
            Text("In stock", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            Text("${qtyText(it0.qty)} ${it0.unit}", fontSize = 32.sp, fontWeight = FontWeight.Bold, style = Tabular,
                color = if (it0.isLow || it0.qty <= 0) Ledger.colors.loss else MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            KeyValue("Value at cost", it0.qty.coerceAtLeast(0.0) * it0.costPrice)
            KeyValue("Profit per ${it0.unit}", it0.salePrice - it0.costPrice, if (it0.salePrice >= it0.costPrice) Ledger.colors.gain else Ledger.colors.loss)
        }
        SectionTitle("Stock history")
        LazyColumn(Modifier.weight(1f)) {
            if (moves.isEmpty()) item { EmptyState("No stock movement yet", "Use Stock in when goods arrive and Stock out for anything that leaves without a bill.") }
            items(moves, key = { it.id }) { m ->
                Row(Modifier.fillMaxWidth().clickable { delMove = m }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(prettyDate(m.date), fontWeight = FontWeight.Medium)
                        val sub = listOf(m.note, if (m.price > 0) "@ ${money(m.price)}" else "").filter { it.isNotBlank() }.joinToString("  ")
                        if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text((if (m.kind == "in") "+" else "−") + qtyText(m.qty), fontWeight = FontWeight.Bold, style = Tabular, fontSize = 16.sp,
                        color = if (m.kind == "in") Ledger.colors.gain else Ledger.colors.loss)
                }
                Hairline(Modifier.padding(start = 20.dp))
            }
        }
        MoneyButtons("Stock out", "Stock in", { moveKind = "out" }, { moveKind = "in" })
    }
    if (edit && it0 != null) ItemSheet(vm, it0) { edit = false }
    moveKind?.let { k -> if (it0 != null) StockMoveSheet(vm, it0, k) { moveKind = null } }
    delMove?.let { m ->
        if (m.billId > 0) {
            Confirm("From bill", "This stock left with a bill. Open the bill to change it.", "Open bill", { delMove = null }) { vm.open(Route.BillDetail(m.billId)) }
        } else {
            Confirm("Delete this entry?", "${qtyText(m.qty)} ${it0?.unit ?: ""} on ${prettyDate(m.date)} will be removed and stock corrected.", "Delete", { delMove = null }) {
                vm.act("Entry deleted", { post("stock_move_delete", obj("id" to m.id)) })
            }
        }
    }
}

@Composable
private fun StockMoveSheet(vm: AppViewModel, item: Item, kind: String, onClose: () -> Unit) {
    var qty by remember { mutableStateOf("") }
    var price by remember { mutableStateOf(qtyText(if (kind == "in") item.costPrice else item.salePrice).replace(",", "")) }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(todayStr()) }
    var err by remember { mutableStateOf<String?>(null) }
    Sheet(if (kind == "in") "Stock in: ${item.name}" else "Stock out: ${item.name}", onClose) {
        Field(qty, { qty = it.filter { c -> c.isDigit() || c == '.' } }, "Quantity (${item.unit})", keyboard = KeyboardType.Decimal)
        AmountField(price, { price = it }, if (kind == "in") "Cost per ${item.unit}" else "Price per ${item.unit}")
        Field(note, { note = it }, if (kind == "in") "Note, e.g. supplier name" else "Note, e.g. damaged, used")
        DateField(date, { date = it })
        ErrorLine(err)
        SaveButton("Save", color = if (kind == "in") Ledger.colors.gain else Ledger.colors.loss) {
            val q = parseAmount(qty)
            if (q == null || q <= 0) { err = "Enter a quantity more than zero."; return@SaveButton }
            vm.act("Stock updated", { post("stock_move", obj("item_id" to item.id, "kind" to kind, "qty" to q, "price" to (parseAmount(price) ?: 0.0), "note" to note.trim(), "date" to date)) }) { onClose() }
        }
    }
}
