package com.finanzas.app

import java.util.Calendar

private const val DAY = 86_400_000L

// ---------- Salud financiera ----------
data class Factor(val name: String, val score: Int, val max: Int, val tip: String)

fun healthFactors(s: Summary, txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>): List<Factor> {
    val avgInc = (0..2).sumOf { monthSum(txs, "INCOME", it) } / 3
    val avgExp = (0..2).sumOf { monthSum(txs, "EXPENSE", it) } / 3
    val out = mutableListOf<Factor>()

    // 1. Ahorro (30)
    if (avgInc <= 0) out += Factor("Ahorro", 0, 30, "Registra tus ingresos para poder calcularlo.")
    else {
        val rate = (avgInc - avgExp).toDouble() / avgInc
        out += Factor("Ahorro", ((rate / 0.2).coerceIn(0.0, 1.0) * 30).toInt(), 30,
            "Estás guardando cerca del ${(rate * 100).toInt().coerceAtLeast(0)}% de lo que ingresa. Una referencia común es llegar al 20%.")
    }
    // 2. Reservas (25)
    if (avgExp <= 0) out += Factor("Reservas", 0, 25, "Registra tus gastos para medir cuántos meses cubren tus reservas.")
    else {
        val months = s.reserved.toDouble() / avgExp
        out += Factor("Reservas", ((months / 3).coerceIn(0.0, 1.0) * 25).toInt(), 25,
            "Tus reservas cubren unos ${"%.1f".format(months)} meses de gastos. Una referencia es 3 meses.")
    }
    // 3. Deudas (20)
    val debt = debts.sumOf { it.remaining }
    if (debt == 0L) out += Factor("Deudas", 20, 20, "No tienes deudas registradas.")
    else if (avgInc <= 0) out += Factor("Deudas", 0, 20, "Registra ingresos para comparar tus deudas con lo que ganas.")
    else {
        val r = debt.toDouble() / avgInc
        out += Factor("Deudas", ((1 - (r / 6).coerceIn(0.0, 1.0)) * 20).toInt(), 20,
            "Tus deudas equivalen a ${"%.1f".format(r)} meses de ingresos.")
    }
    // 4. Presupuestos (15)
    val budgets = pockets.filter { it.kind == "SPEND" && it.monthlyTarget > 0 }
    if (budgets.isEmpty()) out += Factor("Presupuestos", 7, 15, "Define un presupuesto mensual en tus bolsillos de gasto.")
    else {
        val ok = budgets.count { p -> txs.filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount } <= p.monthlyTarget }
        out += Factor("Presupuestos", ok * 15 / budgets.size, 15, "Cumples $ok de ${budgets.size} presupuestos este mes.")
    }
    // 5. Regularidad (10)
    val now = System.currentTimeMillis()
    val days = txs.filter { now - it.dateMillis <= 14 * DAY }.map { it.dateMillis / DAY }.distinct().size
    out += Factor("Regularidad", minOf(days * 10 / 14, 10), 10, "Registraste movimientos en $days de los últimos 14 días.")
    return out
}

// ---------- Gastos hormiga ----------
data class Ant(val category: String, val count: Int, val total: Long)

fun antExpenses(txs: List<Tx>, threshold: Long): List<Ant> {
    val now = System.currentTimeMillis()
    return txs.filter { it.type == "EXPENSE" && it.amount <= threshold && it.category != "Obligaciones" && now - it.dateMillis <= 30 * DAY }
        .groupBy { it.category }
        .map { Ant(it.key, it.value.size, it.value.sumOf { x -> x.amount }) }
        .filter { it.count >= 3 }
        .sortedByDescending { it.total }
}

// ---------- Simulador de compras ----------
data class PurchaseResult(val level: Int, val verdict: String, val detail: String)

fun evaluatePurchase(price: Long, installments: Int, s: Summary, debts: List<Debt>, pockets: List<Pocket>): PurchaseResult {
    val dueSoon = debts.filter { it.remaining > 0 && daysUntil(it.dueDay) < s.daysLeft }.sumOf { minOf(it.installment, it.remaining) }
    val funded = maxOf(pockets.firstOrNull { it.kind == "OBLIG" }?.balance ?: 0L, 0L)
    val unfunded = maxOf(dueSoon - funded, 0L)
    val effective = maxOf(s.spendable - unfunded, 0L)
    val n = maxOf(installments, 1)
    val cost = (price + n - 1) / n

    val level = when {
        cost * 2 <= effective -> 0
        cost <= effective -> 1
        else -> 2
    }
    val verdict = when (level) {
        0 -> "Compatible con tu presupuesto"
        1 -> "Requiere ajustar otros gastos"
        else -> "Podría afectar tus obligaciones o metas"
    }
    val sb = StringBuilder()
    sb.append("Este mes pagarías ${money(cost)}. ")
    sb.append("Tu dinero realmente gastable es ${money(effective)}")
    if (unfunded > 0) sb.append(" (ya descontadas cuotas por vencer que aún no tienes reservadas: ${money(unfunded)})")
    sb.append(". ")
    if (level <= 1) {
        sb.append("Tu límite diario pasaría de ${money(effective / s.daysLeft)} a ${money((effective - cost) / s.daysLeft)}. ")
    } else {
        sb.append("Faltarían ${money(cost - effective)}; tendrías que sacarlo de obligaciones, ahorro o metas. ")
    }
    if (n > 1) sb.append("Son $n cuotas (total ${money(price)} sin intereses): es un compromiso por $n meses, no dinero extra. ")
    sb.append("Esto es orientativo y no incluye intereses ni cobros adicionales.")
    return PurchaseResult(level, verdict, sb.toString())
}

// ---------- Proyección ----------
data class Proj(val days: Int, val balance: Long, val scheduled: Long, val variable: Long, val incomeEst: Long)

fun projection(days: Int, s: Summary, txs: List<Tx>, debts: List<Debt>): Proj {
    val now = System.currentTimeMillis()
    val var30 = txs.filter { it.type == "EXPENSE" && it.category != "Obligaciones" && now - it.dateMillis <= 30 * DAY }.sumOf { it.amount }
    val inc90 = txs.filter { it.type == "INCOME" && now - it.dateMillis <= 90 * DAY }.sumOf { it.amount }
    val paid = mutableMapOf<Long, Long>()
    var scheduled = 0L
    for (d in 1..days) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, d) }
        val dom = cal.get(Calendar.DAY_OF_MONTH)
        val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (debt in debts) {
            val left = debt.remaining - (paid[debt.id] ?: 0L)
            if (left > 0 && minOf(debt.dueDay, dim) == dom) {
                val pay = minOf(debt.installment, left)
                paid[debt.id] = (paid[debt.id] ?: 0L) + pay
                scheduled += pay
            }
        }
    }
    return Proj(days, s.total, scheduled, var30 * days / 30, inc90 * days / 90)
}

// ---------- Cierre mensual ----------
data class Closing(
    val income: Long, val expense: Long, val topCats: List<Pair<String, Long>>,
    val expenseDiff: Long, val budgetsOk: Int, val budgetsOver: Int, val obligPaid: Long
)

fun closing(txs: List<Tx>, pockets: List<Pocket>, offset: Int): Closing {
    val exp = txs.filter { it.type == "EXPENSE" && inMonth(it.dateMillis, offset) }
    val top = exp.groupBy { it.category }.map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }.take(3)
    val budgets = pockets.filter { it.kind == "SPEND" && it.monthlyTarget > 0 }
    var ok = 0; var over = 0
    for (p in budgets) {
        val spent = exp.filter { it.pocketId == p.id }.sumOf { it.amount }
        if (spent <= p.monthlyTarget) ok++ else over++
    }
    val prevExp = monthSum(txs, "EXPENSE", offset + 1)
    return Closing(monthSum(txs, "INCOME", offset), exp.sumOf { it.amount }, top,
        exp.sumOf { it.amount } - prevExp, ok, over, exp.filter { it.category == "Obligaciones" }.sumOf { it.amount })
}


// ---------- Simulador de pago de deudas (bola de nieve vs avalancha) ----------
data class Payoff(val months: Int, val interest: Long, val order: List<String>, val finished: Boolean)

/** rateBp = tasa anual en puntos básicos (24,5% -> 2450). Método: SNOWBALL (menor saldo primero) o AVALANCHE (mayor tasa primero). */
fun simulatePayoff(debts: List<Debt>, rateBp: List<Long>, extra: Long, method: String): Payoff {
    val n = debts.size
    val bal = LongArray(n) { debts[it].remaining }
    val mins = LongArray(n) { maxOf(debts[it].installment, 0L) }
    val budget = mins.sum() + extra
    if (bal.all { it <= 0L }) return Payoff(0, 0L, emptyList(), true)
    if (budget <= 0L) return Payoff(0, 0L, emptyList(), false)
    val order = mutableListOf<String>()
    var interest = 0L
    var month = 0
    while (bal.any { it > 0L } && month < 600) {
        month++
        for (i in 0 until n) {
            if (bal[i] > 0L) {
                val add = bal[i] * rateBp[i] / 120000L
                bal[i] += add
                interest += add
            }
        }
        var left = budget
        for (i in 0 until n) {
            if (bal[i] > 0L) {
                val p = minOf(mins[i], bal[i], left)
                bal[i] -= p
                left -= p
            }
        }
        while (left > 0L) {
            val alive = (0 until n).filter { bal[it] > 0L }
            if (alive.isEmpty()) break
            val idx = if (method == "AVALANCHE") alive.maxWithOrNull(compareBy<Int>({ rateBp[it] }, { -bal[it] }))!! else alive.minByOrNull { bal[it] }!!
            val p = minOf(left, bal[idx])
            bal[idx] -= p
            left -= p
        }
        for (i in 0 until n) {
            if (bal[i] <= 0L && debts[i].remaining > 0L && debts[i].name !in order) order += debts[i].name
        }
    }
    return Payoff(month, interest, order, bal.all { it <= 0L })
}
