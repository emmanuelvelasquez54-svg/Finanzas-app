package com.finanzas.app

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val cop = NumberFormat.getIntegerInstance(Locale("es", "CO"))
fun money(v: Long): String = (if (v < 0) "-$" else "$") + cop.format(Math.abs(v))

fun balanceOf(a: Account, txs: List<Tx>): Long {
    var total = a.initialBalance
    for (t in txs) {
        when (t.type) {
            "INCOME" -> if (t.accountId == a.id) total += t.amount
            "EXPENSE" -> if (t.accountId == a.id) total -= t.amount
            "TRANSFER" -> {
                if (t.accountId == a.id) total -= t.amount
                if (t.toAccountId == a.id) total += t.amount
            }
        }
    }
    return total
}

fun inMonth(millis: Long, offset: Int): Boolean {
    val ref = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
    val c = Calendar.getInstance().apply { timeInMillis = millis }
    return ref.get(Calendar.YEAR) == c.get(Calendar.YEAR) && ref.get(Calendar.MONTH) == c.get(Calendar.MONTH)
}

fun isThisMonth(millis: Long): Boolean = inMonth(millis, 0)

fun monthSum(txs: List<Tx>, type: String, offset: Int = 0): Long =
    txs.filter { it.type == type && inMonth(it.dateMillis, offset) }.sumOf { it.amount }

fun monthLabel(offset: Int): String {
    val c = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
    return SimpleDateFormat("MMM", Locale("es", "CO")).format(c.time)
}

fun daysUntil(dueDay: Int): Int {
    val now = Calendar.getInstance()
    val today = now.get(Calendar.DAY_OF_MONTH)
    val dim = now.getActualMaximum(Calendar.DAY_OF_MONTH)
    val d = minOf(dueDay, dim)
    if (d >= today) return d - today
    val next = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, 1) }
    val nd = minOf(dueDay, next.getActualMaximum(Calendar.DAY_OF_MONTH))
    return (dim - today) + nd
}

data class Summary(
    val total: Long,        // suma de saldos de todas tus cuentas
    val reserved: Long,     // dinero apartado en metas
    val free: Long,         // dinero disponible = total - metas
    val pendingFixed: Long, // gastos fijos de este mes que aún no has pagado
    val spendable: Long,    // disponible después de pagar los fijos pendientes
    val daysLeft: Int,
    val daily: Long,
    val weekly: Long
)

fun summary(accounts: List<Account>, txs: List<Tx>, goals: List<Goal>, recurrings: List<Recurring>, daysLeftOverride: Int? = null): Summary {
    val total = accounts.sumOf { balanceOf(it, txs) }
    val reserved = goals.sumOf { it.saved }
    val free = total - reserved
    val pendingFixed = recurrings.filter { it.type == "EXPENSE" && it.lastKey != currentYm() }.sumOf { it.amount }
    val spendable = maxOf(free - pendingFixed, 0L)
    val now = Calendar.getInstance()
    val daysLeft = (daysLeftOverride ?: (now.getActualMaximum(Calendar.DAY_OF_MONTH) - now.get(Calendar.DAY_OF_MONTH) + 1)).coerceAtLeast(1)
    val daily = spendable / daysLeft
    val weekly = daily * minOf(7, daysLeft)
    return Summary(total, reserved, free, pendingFixed, spendable, daysLeft, daily, weekly)
}

fun monthKey(): Int {
    val c = Calendar.getInstance()
    return c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1
}

/** Recurrentes cuyo día ya llegó este mes y aún no se han registrado ni omitido. */
fun dueRecurring(list: List<Recurring>): List<Recurring> {
    val now = Calendar.getInstance()
    val today = now.get(Calendar.DAY_OF_MONTH)
    val dim = now.getActualMaximum(Calendar.DAY_OF_MONTH)
    val key = monthKey()
    return list.filter { it.lastKey != key && today >= minOf(it.dayOfMonth, dim) }
}

fun currentYm(): Int {
    val c = Calendar.getInstance()
    return c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1
}

/** Recurrentes cuyo día ya llegó este mes y que aún no se han registrado ni omitido. */
fun pendingRecurrings(list: List<Recurring>): List<Recurring> {
    val now = Calendar.getInstance()
    val today = now.get(Calendar.DAY_OF_MONTH)
    val dim = now.getActualMaximum(Calendar.DAY_OF_MONTH)
    val ym = currentYm()
    return list.filter { it.lastKey != ym && minOf(it.dayOfMonth, dim) <= today }
}

fun dateLabel(ms: Long): String = SimpleDateFormat("d MMM", Locale("es", "CO")).format(java.util.Date(ms))



data class Hint(val text: String, val warn: Boolean)









fun isToday(ms: Long): Boolean {
    val a = Calendar.getInstance()
    val b = Calendar.getInstance().apply { timeInMillis = ms }
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

data class NextDue(val name: String, val amount: Long, val days: Int)

/** Próximo pago: la cuota de deuda o el gasto recurrente que vence primero. */
fun nextDue(debts: List<Debt>, recurrings: List<Recurring>): NextDue? {
    val c = mutableListOf<NextDue>()
    debts.filter { it.remaining > 0 }.forEach { c += NextDue(it.name, minOf(it.installment, it.remaining), daysUntil(it.dueDay)) }
    recurrings.filter { it.type == "EXPENSE" && !isPaid(it) }.forEach { c += NextDue(it.name, it.amount, daysUntil(it.dayOfMonth)) }
    return c.minByOrNull { it.days }
}

fun dueText(n: NextDue): String = when (n.days) { 0 -> "hoy"; 1 -> "mañana"; else -> "en ${n.days} días" }

// ---------- Gastos fijos y categorías ----------
fun isPaid(r: Recurring): Boolean = r.lastKey == currentYm()

data class FixedStat(val count: Int, val paidCount: Int, val total: Long, val paid: Long, val pending: Long)

fun fixedStat(list: List<Recurring>): FixedStat {
    val f = list.filter { it.type == "EXPENSE" }
    val paid = f.filter { isPaid(it) }
    return FixedStat(f.size, paid.size, f.sumOf { it.amount }, paid.sumOf { it.amount }, f.filter { !isPaid(it) }.sumOf { it.amount })
}

val defaultExpenseCats = listOf("Alimentación", "Transporte", "Servicios públicos", "Salud", "Vivienda", "Educación", "Entretenimiento", "Ropa y compras", "Otros")
val defaultIncomeCats = listOf("Salario", "Trabajo independiente", "Ventas", "Comisiones", "Regalos", "Otros ingresos")

fun expenseCategories(txs: List<Tx>, recurrings: List<Recurring>): List<String> =
    (defaultExpenseCats + txs.filter { it.type == "EXPENSE" }.map { it.category } + recurrings.filter { it.type == "EXPENSE" }.map { it.category })
        .filter { it.isNotBlank() && it != "Obligaciones" && it != "Transferencia" }.distinct()

fun incomeCategories(txs: List<Tx>): List<String> =
    (defaultIncomeCats + txs.filter { it.type == "INCOME" }.map { it.category }).filter { it.isNotBlank() }.distinct()

fun categoryTotals(txs: List<Tx>, type: String, offset: Int = 0): List<Pair<String, Long>> =
    txs.filter { it.type == type && inMonth(it.dateMillis, offset) }
        .groupBy { it.category }.map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }


/** Avisos en vivo mientras registras un gasto: dinero disponible y límite de la categoría (si lo definiste). */
fun spendHints(s: Summary, limits: Map<String, Long> = emptyMap(), txs: List<Tx> = emptyList()): (String, String, Long) -> List<Hint> = { type, category, amount ->
    val out = mutableListOf<Hint>()
    if (type == "EXPENSE" && amount > 0) {
        if (amount > s.free) out += Hint("Es más que tu dinero disponible (${money(s.free)}).", true)
        else if (amount > s.spendable) out += Hint("Con este gasto no te alcanzaría para tus gastos fijos pendientes (${money(s.pendingFixed)}).", true)
        else if (s.daily > 0 && amount > s.daily) out += Hint("Supera lo que puedes gastar hoy (${money(s.daily)}).", false)
        else out += Hint("Después de este gasto te quedarían ${money(s.free - amount)} disponibles.", false)
        val cat = category.trim().ifBlank { "Otros" }
        val limit = limits[cat] ?: 0L
        if (limit > 0) {
            val spent = txs.filter { it.type == "EXPENSE" && it.category == cat && isThisMonth(it.dateMillis) }.sumOf { it.amount }
            val left = limit - spent - amount
            out += if (left < 0) Hint("Superas el límite de $cat por ${money(-left)}.", true)
            else Hint("Te quedarán ${money(left)} del límite de $cat este mes.", false)
        }
    }
    out
}

/** Mensaje si este gasto hace cruzar el 75%, 90% o 100% del límite de su categoría. */
fun limitAlert(limits: Map<String, Long>, txs: List<Tx>, category: String, amount: Long): String? {
    val limit = limits[category] ?: return null
    if (limit <= 0) return null
    val spent = txs.filter { it.type == "EXPENSE" && it.category == category && isThisMonth(it.dateMillis) }.sumOf { it.amount }
    val before = spent * 100 / limit
    val after = (spent + amount) * 100 / limit
    val th = listOf(100, 90, 75).firstOrNull { before < it && after >= it } ?: return null
    return if (th >= 100) "Llegaste al límite de $category (${money(limit)})." else "Llevas el $th% del límite de $category."
}
