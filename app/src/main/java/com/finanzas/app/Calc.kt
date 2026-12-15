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
    val total: Long,      // suma de saldos de cuentas
    val reserved: Long,   // dinero comprometido en bolsillos y metas
    val free: Long,       // total - reservado (sin asignar)
    val spendable: Long,  // libre + bolsillos de gasto
    val daysLeft: Int,
    val daily: Long,
    val weekly: Long
)

fun summary(accounts: List<Account>, txs: List<Tx>, pockets: List<Pocket>, goals: List<Goal>, daysLeftOverride: Int? = null): Summary {
    val total = accounts.sumOf { balanceOf(it, txs) }
    val reserved = pockets.sumOf { maxOf(it.balance, 0L) } + goals.sumOf { it.saved }
    val free = total - reserved
    val spendPockets = pockets.filter { it.kind == "SPEND" }.sumOf { maxOf(it.balance, 0L) }
    val spendable = maxOf(free + spendPockets, 0L)
    val now = Calendar.getInstance()
    val daysLeft = (daysLeftOverride ?: (now.getActualMaximum(Calendar.DAY_OF_MONTH) - now.get(Calendar.DAY_OF_MONTH) + 1)).coerceAtLeast(1)
    val daily = spendable / daysLeft
    val weekly = daily * minOf(7, daysLeft)
    return Summary(total, reserved, free, spendable, daysLeft, daily, weekly)
}

data class PlanLine(
    val label: String,
    val amount: Long,
    val why: String,
    val pocketName: String? = null,
    val goalId: Long? = null
)

/** Propuesta de distribución. Nunca asigna más que el dinero libre (evita asignar dos veces el mismo dinero). */
fun buildPlan(income: Long, s: Summary, debts: List<Debt>, pockets: List<Pocket>, goals: List<Goal>): List<PlanLine> {
    var rest = minOf(income, maxOf(s.free, 0L))
    val out = mutableListOf<PlanLine>()

    val need = debts.filter { it.remaining > 0 }.sumOf { minOf(it.installment, it.remaining) }
    val oblig = pockets.firstOrNull { it.kind == "OBLIG" }
    val already = maxOf(oblig?.balance ?: 0L, 0L)
    val a1 = minOf(rest, maxOf(need - already, 0L))
    if (a1 > 0) {
        out += PlanLine("Obligaciones", a1,
            "Primero lo que debes pagar: cuotas de tus deudas (${money(need)}) menos lo ya reservado (${money(already)}).",
            oblig?.name ?: "Obligaciones")
        rest -= a1
    }

    val ordered = pockets.filter { it.kind != "OBLIG" && it.monthlyTarget > 0 }.sortedBy { if (it.kind == "SPEND") 0 else 1 }
    for (p in ordered) {
        val n = maxOf(p.monthlyTarget - maxOf(p.balance, 0L), 0L)
        val a = minOf(rest, n)
        if (a > 0) {
            out += PlanLine(p.name, a, "Completa tu presupuesto mensual de ${p.name} (${money(p.monthlyTarget)}).", p.name)
            rest -= a
        }
    }

    val open = goals.filter { it.saved < it.target }
    val totalNeed = open.sumOf { it.target - it.saved }
    if (rest > 0 && totalNeed > 0) {
        val pool = minOf(rest, totalNeed)
        var given = 0L
        open.forEachIndexed { i, g ->
            val gneed = g.target - g.saved
            val share = if (i == open.lastIndex) pool - given else pool * gneed / totalNeed
            val a = minOf(share, gneed)
            if (a > 0) {
                out += PlanLine("Meta: ${g.name}", a, "Lo que sobra va a tus metas, en proporción a lo que le falta a cada una.", goalId = g.id)
                given += a
            }
        }
    }
    return out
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

data class BudgetStat(val target: Long, val spent: Long)

/** Presupuesto del mes: suma de presupuestos de bolsillos de gasto y lo gastado en ellos (incluye facturas). */
fun budgetStat(pockets: List<Pocket>, txs: List<Tx>): BudgetStat {
    val ps = pockets.filter { it.kind == "SPEND" && it.monthlyTarget > 0 }
    val spent = ps.sumOf { p -> txs.filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount } }
    return BudgetStat(ps.sumOf { it.monthlyTarget }, spent)
}

data class Hint(val text: String, val warn: Boolean)

/** Avisos en vivo mientras registras un gasto: presupuesto del bolsillo y límite diario. */
fun spendHints(s: Summary, pockets: List<Pocket>, txs: List<Tx>): (String, String, Long) -> List<Hint> = { type, category, amount ->
    val out = mutableListOf<Hint>()
    if (type == "EXPENSE" && amount > 0) {
        val cat = category.trim().ifBlank { "Otros" }
        val p = pockets.firstOrNull { it.name.equals(cat, ignoreCase = true) }
        if (p != null) {
            if (p.monthlyTarget > 0) {
                val spent = txs.filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount }
                val left = p.monthlyTarget - spent - amount
                if (left < 0) out += Hint("Superas el presupuesto de ${p.name} por ${money(-left)}.", true)
                else out += Hint("Te quedarán ${money(left)} del presupuesto de ${p.name} este mes (usado ${(spent + amount) * 100 / p.monthlyTarget}%).", false)
            } else if (p.balance - amount < 0) {
                out += Hint("Es más de lo que tienes apartado en ${p.name}; saldrá de tu dinero libre.", true)
            }
        } else {
            out += Hint("«$cat» no tiene bolsillo, así que no resta de ningún presupuesto. Créalo en Mi plan → Bolsillos.", false)
        }
        if (s.daily > 0 && amount > s.daily) out += Hint("Supera tu límite diario (${money(s.daily)}).", true)
    }
    out
}

// ---------- Presupuesto automático ----------
data class BudgetLine(val name: String, val kind: String, val amount: Long, val why: String)

fun avgMonthlyIncome(txs: List<Tx>): Long {
    val v = (0..2).map { monthSum(txs, "INCOME", it) }.filter { it > 0 }
    return if (v.isEmpty()) 0L else v.sum() / v.size
}

private fun r1000(v: Long): Long = (v / 1000) * 1000

fun buildBudget(income: Long, pockets: List<Pocket>, debts: List<Debt>, recurrings: List<Recurring>, txs: List<Tx>): List<BudgetLine> {
    val out = mutableListOf<BudgetLine>()
    val debtsM = debts.filter { it.remaining > 0 }.sumOf { minOf(it.installment, it.remaining) }
    val recM = recurrings.filter { it.type == "EXPENSE" }.sumOf { it.amount }
    if (debtsM > 0) out += BudgetLine("Obligaciones", "OBLIG", debtsM, "Cuotas de tus deudas: es lo primero que se aparta.")
    if (recM > 0) out += BudgetLine("Gastos fijos recurrentes", "INFO", recM, "Arriendo, suscripciones y pagos fijos que registraste. Ya se descuentan del dinero repartible.")
    val avail = income - debtsM - recM
    if (avail <= 0) {
        out += BudgetLine("Atención", "INFO", 0, "Tus compromisos fijos igualan o superan tus ingresos: no queda dinero para repartir. Revisa deudas y pagos recurrentes.")
        return out
    }
    val save = minOf(income * 20 / 100, avail * 35 / 100)
    val ahorro = r1000(save * 60 / 100)
    val fondo = r1000(save - save * 60 / 100)
    val pool = maxOf(avail - ahorro - fondo, 0L)

    val defaults = linkedMapOf("Alimentación" to 30L, "Transporte" to 12L, "Servicios públicos" to 12L, "Salud" to 6L,
        "Gastos personales" to 10L, "Entretenimiento" to 8L, "Otros" to 6L)
    val names = (defaults.keys + pockets.filter { it.kind == "SPEND" }.map { it.name }).distinct()
    val idToName = pockets.associate { it.id to it.name.lowercase() }
    val hist = names.associateWith { n ->
        txs.filter { it.type == "EXPENSE" && it.pocketId != null && idToName[it.pocketId] == n.lowercase() && (0..2).any { m -> inMonth(it.dateMillis, m) } }.sumOf { it.amount }
    }
    val histTotal = hist.values.sum()
    val weights = names.associateWith { n ->
        if (histTotal > 0) maxOf(hist[n] ?: 0L, histTotal / 20) else (defaults[n] ?: 5L)
    }
    val totalW = weights.values.sum().coerceAtLeast(1L)
    val amounts = names.associateWith { r1000(pool * weights[it]!! / totalW) }
    val spendLines = names.map { nm ->
        BudgetLine(nm, "SPEND", amounts[nm] ?: 0L,
            if (histTotal > 0) "Proporcional a lo que gastaste en los últimos 3 meses." else "Reparto sugerido para empezar; se ajustará con tu historial.")
    }.sortedByDescending { it.amount }.toMutableList()
    val left = pool - spendLines.sumOf { it.amount }
    if (spendLines.isNotEmpty() && left > 0) spendLines[0] = spendLines[0].copy(amount = spendLines[0].amount + left)
    out += spendLines
    if (ahorro > 0) out += BudgetLine("Ahorro", "SAVE", ahorro, "Cerca del 12% de tus ingresos para tus metas.")
    if (fondo > 0) out += BudgetLine("Fondo de emergencia", "SAVE", fondo, "Cerca del 8% de tus ingresos, para imprevistos.")
    return out
}


/** Sugerencias sobre el presupuesto que se está armando (automático o manual). */
fun budgetSuggestions(income: Long, lines: List<BudgetLine>, infoTotal: Long, txs: List<Tx>): List<Hint> {
    if (income <= 0 || lines.isEmpty()) return emptyList()
    val out = mutableListOf<Hint>()
    val total = lines.sumOf { it.amount } + infoTotal
    if (total > income) out += Hint("Tu presupuesto supera tu ingreso por ${money(total - income)}. Baja alguna categoría.", true)
    else if ((income - total) * 100 / income >= 5) out += Hint("Te sobran ${money(income - total)} sin asignar. Podrías sumarlos a ahorro o a una meta.", false)

    val save = lines.filter { it.kind == "SAVE" }.sumOf { it.amount }
    val pct = save * 100 / income
    if (pct < 10) out += Hint("Estás destinando solo el $pct% de tu ingreso a ahorro. Una referencia común es entre 10% y 20%.", pct < 5)
    if (lines.none { it.kind == "SAVE" && it.name.contains("emerg", ignoreCase = true) && it.amount > 0 })
        out += Hint("Considera apartar algo cada mes para un fondo de emergencia (idealmente 3 meses de gastos).", false)

    val committed = lines.filter { it.kind == "OBLIG" }.sumOf { it.amount } + infoTotal
    if (committed * 100 / income > 50)
        out += Hint("Tus compromisos fijos son el ${committed * 100 / income}% de tu ingreso. Es alto: evita nuevas deudas y revisa suscripciones.", true)

    val avg = txs.filter { it.type == "EXPENSE" && (0..2).any { m -> inMonth(it.dateMillis, m) } }
        .groupBy { it.category.lowercase() }.mapValues { e -> e.value.sumOf { x -> x.amount } / 3 }
    for (l in lines.filter { it.kind == "SPEND" }) {
        val a = avg[l.name.lowercase()] ?: continue
        if (a <= 0) continue
        if (l.amount < a * 9 / 10)
            out += Hint("En «${l.name}» gastas en promedio ${money(a)} al mes y presupuestas ${money(l.amount)}. Súbelo o recorta ese gasto.", true)
        else if (l.amount > a * 3 / 2 && l.amount - a > 20000)
            out += Hint("En «${l.name}» presupuestas ${money(l.amount)} pero gastas en promedio ${money(a)}. Podrías bajarlo y pasar la diferencia a ahorro.", false)
    }
    val names = lines.map { it.name.lowercase() }.toSet()
    avg.filter { it.key !in names && it.value > 0 && it.key != "obligaciones" && it.key != "transferencia" && it.key != "cobros" }
        .entries.sortedByDescending { it.value }.take(2)
        .forEach { out += Hint("Gastas en promedio ${money(it.value)} al mes en «${it.key}» y no tiene presupuesto. Agrégala.", false) }
    return out.sortedByDescending { it.warn }.take(6)
}

/** Reparte un ingreso entre los bolsillos con presupuesto mensual, según cada cuánto te pagan. */
fun distributeIncome(income: Long, freq: String, pockets: List<Pocket>): List<PlanLine> {
    val targets = pockets.filter { it.monthlyTarget > 0 }
    if (income <= 0 || targets.isEmpty()) return emptyList()
    fun share(t: Long): Long = when (freq) { "QUINCENAL" -> t / 2; "SEMANAL" -> t * 12 / 52; else -> t }
    val needs = targets.map { share(it.monthlyTarget) }
    val sumNeed = needs.sum()
    if (sumNeed <= 0) return emptyList()
    val amounts = needs.map { if (income >= sumNeed) it else it * income / sumNeed }.toMutableList()
    if (income < sumNeed) {
        val diff = income - amounts.sum()
        if (diff > 0) amounts[0] = amounts[0] + diff
    }
    val periodo = when (freq) { "QUINCENAL" -> "quincena"; "SEMANAL" -> "semana"; else -> "mes" }
    return targets.mapIndexed { i, p ->
        PlanLine(p.name, amounts[i], "Su parte de este ingreso según tu presupuesto (${money(p.monthlyTarget)} al mes, por $periodo).", p.name)
    }.filter { it.amount > 0 }
}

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
    recurrings.filter { it.type == "EXPENSE" }.forEach { c += NextDue(it.name, it.amount, daysUntil(it.dayOfMonth)) }
    return c.minByOrNull { it.days }
}

fun dueText(n: NextDue): String = when (n.days) { 0 -> "hoy"; 1 -> "mañana"; else -> "en ${n.days} días" }
