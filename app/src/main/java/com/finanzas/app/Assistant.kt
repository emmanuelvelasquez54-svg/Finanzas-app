package com.finanzas.app

import java.text.Normalizer
import java.util.Calendar

class AssistantData(
    val s: Summary, val accounts: List<Account>, val txs: List<Tx>, val pockets: List<Pocket>,
    val debts: List<Debt>, val goals: List<Goal>, val recurrings: List<Recurring>, val receivables: List<Receivable>
)

val assistantSuggestions = listOf(
    "¿Cuánto gasté este mes?",
    "¿En qué categoría gasto más?",
    "¿Cuánto puedo gastar hoy?",
    "¿Cuáles son mis próximos pagos?",
    "¿Cuánto he ahorrado?",
    "¿Cómo ha cambiado mi situación?",
    "¿Qué gastos podría reducir?",
    "¿Cómo organizo mi próximo ingreso?"
)

private fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase()

private fun startOfDay(offsetDays: Int): Long =
    Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -offsetDays)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

/** Asistente local: responde con los registros del usuario, sin internet. Solo lee datos, nunca mueve dinero. */
fun assistantAnswer(question: String, d: AssistantData): String {
    val q = norm(question)
    fun has(vararg k: String) = k.any { q.contains(it) }
    val expMonth = d.txs.filter { it.type == "EXPENSE" && isThisMonth(it.dateMillis) }

    return when {
        has("categoria", "mas gasto", "donde gasto") -> {
            val top = expMonth.groupBy { it.category }.map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }.take(3)
            if (top.isEmpty()) "Este mes aún no tienes gastos registrados."
            else "Este mes gastas más en: " + top.joinToString("; ") { "${it.first} (${money(it.second)})" } +
                ".\nCálculo: suma de tus gastos del mes agrupados por categoría."
        }
        has("puedo gastar", "limite", "me alcanza") -> {
            "Hoy puedes gastar ${money(d.s.daily)}; esta semana ${money(d.s.weekly)}; este mes ${money(d.s.spendable)}.\n" +
                "Cálculo: tu dinero libre (${money(maxOf(d.s.free, 0L))}) más tus bolsillos de gasto, dividido entre los ${d.s.daysLeft} días que quedan del mes. " +
                "No incluye lo apartado para obligaciones, ahorro ni metas."
        }
        has("gaste", "gasto", "gastado") -> {
            when {
                has("hoy") -> {
                    val t = d.txs.filter { it.type == "EXPENSE" && it.dateMillis >= startOfDay(0) }.sumOf { it.amount }
                    "Hoy llevas gastados ${money(t)}."
                }
                has("semana") -> {
                    val t = d.txs.filter { it.type == "EXPENSE" && it.dateMillis >= startOfDay(6) }.sumOf { it.amount }
                    "En los últimos 7 días gastaste ${money(t)}."
                }
                else -> "Este mes llevas gastados ${money(expMonth.sumOf { it.amount })} en ${expMonth.size} movimientos.\n" +
                    "Ingresos del mes: ${money(monthSum(d.txs, "INCOME"))}."
            }
        }
        has("disponible", "cuanto tengo", "saldo", "dinero tengo") -> {
            "En tus cuentas tienes ${money(d.s.total)}. De eso, ${money(d.s.reserved)} está apartado (obligaciones, ahorro, metas) y ${money(maxOf(d.s.free, 0L))} está libre sin asignar."
        }
        has("pago", "proximo", "vence", "vencimiento", "deuda", "debo") -> {
            val due = d.debts.filter { it.remaining > 0 }.sortedBy { daysUntil(it.dueDay) }
            val pend = pendingRecurrings(d.recurrings)
            val sb = StringBuilder()
            if (due.isEmpty()) sb.append("No tienes deudas pendientes registradas.")
            else {
                sb.append("Próximos vencimientos:\n")
                due.take(4).forEach { sb.append("• ${it.name}: ${money(minOf(it.installment, it.remaining))} en ${daysUntil(it.dueDay)} días\n") }
                sb.append("Total pendiente de deudas: ${money(due.sumOf { it.remaining })}.")
            }
            if (pend.isNotEmpty()) sb.append("\nAdemás tienes ${pend.size} pago(s) recurrente(s) por registrar este mes.")
            sb.toString()
        }
        has("ahorr") -> {
            val saved = d.pockets.filter { it.kind == "SAVE" }.sumOf { maxOf(it.balance, 0L) }
            val goals = d.goals.sumOf { it.saved }
            "Tienes ${money(saved)} en bolsillos de ahorro y ${money(goals)} en metas (total ${money(saved + goals)}).\n" +
                (if (d.goals.isNotEmpty()) "Metas: " + d.goals.joinToString("; ") { "${it.name} ${if (it.target > 0) it.saved * 100 / it.target else 0}%" } else "Aún no has creado metas.")
        }
        has("cambiado", "evolucion", "situacion", "mes pasado", "compar") -> {
            val e0 = monthSum(d.txs, "EXPENSE"); val e1 = monthSum(d.txs, "EXPENSE", 1)
            val i0 = monthSum(d.txs, "INCOME"); val i1 = monthSum(d.txs, "INCOME", 1)
            "Gastos: ${money(e0)} este mes vs ${money(e1)} el mes pasado (${if (e0 >= e1) "+" else "-"}${money(Math.abs(e0 - e1))}).\n" +
                "Ingresos: ${money(i0)} vs ${money(i1)}.\nEl mes en curso aún no termina, así que la comparación es parcial."
        }
        has("reducir", "recortar", "ahorrar mas", "gastar menos") -> {
            val top = expMonth.groupBy { it.category }.map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }.take(2)
            val ants = antExpenses(d.txs, 20000).take(2)
            if (top.isEmpty()) "Aún no hay gastos este mes para analizar."
            else "Tus mayores gastos son ${top.joinToString(" y ") { "${it.first} (${money(it.second)})" }}; revisa si alguno tiene margen sin afectar lo esencial.\n" +
                (if (ants.isNotEmpty()) "También hay gastos pequeños repetidos: " + ants.joinToString("; ") { "${it.category} (${it.count} veces, ${money(it.total)} en 30 días)" } + "." else "No se detectan gastos hormiga importantes.") +
                "\nSon observaciones sobre tus datos, no una orden: tú decides."
        }
        has("organiz", "distribu", "ingreso", "presupuesto") -> {
            val free = maxOf(d.s.free, 0L)
            if (free <= 0) "Ahora no tienes dinero libre por asignar. Cuando registres un ingreso, ve a Mi plan → Plan para repartirlo."
            else {
                val plan = buildPlan(free, d.s, d.debts, d.pockets, d.goals)
                if (plan.isEmpty()) "Tienes ${money(free)} libres, pero no hay presupuestos, deudas ni metas a las que asignarlos. Empieza en Mi plan → Presupuesto."
                else "Con tus ${money(free)} libres, la propuesta sería:\n" + plan.joinToString("\n") { "• ${it.label}: ${money(it.amount)}" } +
                    "\nPuedes aceptarla o editarla en Mi plan → Plan."
            }
        }
        has("cobrar", "me deben", "deben") -> {
            val open = d.receivables.filter { !it.settled }
            if (open.isEmpty()) "Nadie te debe nada por ahora."
            else "Te deben ${money(open.sumOf { it.amount })}: " + open.joinToString("; ") { "${it.person} ${money(it.amount)}" }
        }
        else -> "No entendí esa pregunta. Prueba con una de las sugerencias o con frases como «cuánto gasté esta semana», «cuánto puedo gastar» o «cuáles son mis próximos pagos»."
    }
}
