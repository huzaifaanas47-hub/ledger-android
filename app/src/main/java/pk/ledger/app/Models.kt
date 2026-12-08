package pk.ledger.app

import org.json.JSONObject

data class Business(val id: Long, val name: String, val phone: String, val address: String)
data class User(val name: String, val phone: String)

data class Party(
    val id: Long, val name: String, val phone: String, val type: String, val address: String,
    val dueDate: String, val balance: Double, val lastDate: String
)
data class Entry(val id: Long, val kind: String, val amount: Double, val note: String, val date: String, val billId: Long, val running: Double)

data class CashItem(
    val id: Long, val kind: String, val category: String, val amount: Double, val note: String,
    val mode: String, val account: String, val date: String, val billId: Long
)
data class BankAccount(val account: String, val balance: Double)

data class Item(
    val id: Long, val name: String, val unit: String, val salePrice: Double, val costPrice: Double,
    val qty: Double, val lowStock: Double, val isLow: Boolean
)
data class StockMove(val id: Long, val kind: String, val qty: Double, val price: Double, val note: String, val date: String, val billId: Long)

data class Bill(
    val id: Long, val no: Int, val partyId: Long, val customer: String, val phone: String, val date: String,
    val subtotal: Double, val discount: Double, val total: Double, val paid: Double, val due: Double, val note: String
)
data class BillLine(val itemId: Long, val name: String, val qty: Double, val price: Double) {
    val amount: Double get() = Math.round(qty * price * 100.0) / 100.0
}

data class StaffSummary(
    val present: Int, val absent: Int, val half: Int, val leave: Int,
    val earned: Double, val bonus: Double, val paid: Double, val advance: Double, val payable: Double
)
data class Staff(
    val id: Long, val name: String, val phone: String, val salary: Double, val salaryType: String,
    val joined: String, val today: String, val summary: StaffSummary?
)
data class StaffPay(val id: Long, val kind: String, val amount: Double, val note: String, val date: String)

// ---------- parsing ----------

fun JSONObject.toBusiness() = Business(getLong("id"), str("name"), str("phone"), str("address"))

fun JSONObject.toParty() = Party(
    getLong("id"), str("name"), str("phone"), optString("type", "customer"), str("address"),
    str("due_date"), optDouble("balance", 0.0), str("last_date")
)

fun JSONObject.toEntry() = Entry(
    getLong("id"), str("kind"), optDouble("amount", 0.0), str("note"), str("date"),
    optLong("bill_id", 0), optDouble("running", 0.0)
)

fun JSONObject.toCash() = CashItem(
    getLong("id"), str("kind"), str("category"), optDouble("amount", 0.0), str("note"),
    optString("mode", "cash"), str("account"), str("date"), optLong("bill_id", 0)
)

fun JSONObject.toItem() = Item(
    getLong("id"), str("name"), str("unit"), optDouble("sale_price", 0.0), optDouble("cost_price", 0.0),
    optDouble("qty", 0.0), optDouble("low_stock", 0.0), optBoolean("is_low", false)
)

fun JSONObject.toMove() = StockMove(getLong("id"), str("kind"), optDouble("qty", 0.0), optDouble("price", 0.0), str("note"), str("date"), optLong("bill_id", 0))

fun JSONObject.toBill() = Bill(
    getLong("id"), optInt("bill_no", 0), optLong("party_id", 0), str("customer_name"), str("customer_phone"), str("date"),
    optDouble("subtotal", 0.0), optDouble("discount", 0.0), optDouble("total", 0.0), optDouble("paid", 0.0),
    optDouble("due", 0.0), str("note")
)

fun JSONObject.toLine() = BillLine(optLong("item_id", 0), str("name"), optDouble("qty", 0.0), optDouble("price", 0.0))

fun JSONObject.toSummary() = StaffSummary(
    optInt("present"), optInt("absent"), optInt("half"), optInt("leave"),
    optDouble("earned", 0.0), optDouble("bonus", 0.0), optDouble("paid", 0.0), optDouble("advance", 0.0), optDouble("payable", 0.0)
)

fun JSONObject.toStaff() = Staff(
    getLong("id"), str("name"), str("phone"), optDouble("salary", 0.0), optString("salary_type", "monthly"),
    str("joined"), str("today"), optJSONObject("summary")?.toSummary()
)

fun JSONObject.toPay() = StaffPay(getLong("id"), str("kind"), optDouble("amount", 0.0), str("note"), str("date"))
