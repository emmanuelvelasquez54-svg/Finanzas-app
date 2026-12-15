package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Row2(val name: String, val kind: String, val amount: String, val why: String)

private fun kindName(k: String) = when (k) { "OBLIG" -> "Obligaciones"; "SAVE" -> "Ahorro"; else -> "Gasto" }

/**
 * Presupuesto: la app lo calcula por ti ("Calcular por mí") o lo armas tú ("Armarlo yo"),
 * con sugerencias en vivo. Usa Column con scroll y listas inmutables para evitar desfases.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BudgetTab(vm: FinanzasViewModel, txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>, recurrings: List<Recurring>) {
    var incomeText by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<Row2>>(emptyList()) }
    var infos by remember { mutableStateOf<List<BudgetLine>>(emptyList()) }
    var applied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf("SPEND") }
    val income = incomeText.toLongOrNull() ?: 0L

    fun amt(r: Row2): Long = r.amount.toLongOrNull() ?: 0L
    val infoTotal = infos.sumOf { it.amount }
    val total = rows.sumOf { amt(it) } + infoTotal
    val tips = if (rows.isNotEmpty() && income > 0)
        budgetSuggestions(income, rows.map { BudgetLine(it.name, it.kind, amt(it), "") }, infoTotal, txs)
    else emptyList()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Presupuesto", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Puedes pedirle a la app que lo calcule o armarlo tú mismo. En ambos casos puedes cambiar cada valor y ver sugerencias antes de aplicar.", color = Silver, fontSize = 13.sp)
        val ctx = LocalContext.current
        var freq by remember { mutableStateOf(Payday.freq(ctx)) }
        Text("¿Cada cuánto te pagan?", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("MONTH" to "Mensual", "QUINCENAL" to "Quincenal", "SEMANAL" to "Semanal").forEach { (k, n) ->
                FilterChip(freq == k, { freq = k; Payday.setFreq(ctx, k) }, label = { Text(n) })
            }
        }
        Text(
            when (freq) {
                "QUINCENAL" -> "Con pago quincenal, la guía sugiere la mitad de tu presupuesto mensual en cada pago."
                "SEMANAL" -> "Con pago semanal, la guía sugiere cerca de la cuarta parte de tu presupuesto mensual en cada pago."
                else -> "Con pago mensual, la guía sugiere tu presupuesto mensual completo."
            } + " Abajo escribe el total del mes (la suma de todos tus pagos).",
            color = Silver, fontSize = 12.sp
        )
        Text("Cada vez que registres un ingreso, se abre una tarjeta para que TÚ lo repartas entre tus categorías. Tu presupuesto sirve de guía, pero la decisión es tuya.",
            color = Silver, fontSize = 12.sp)
        NumField("Ingreso total del mes (COP)", incomeText) { incomeText = it; applied = false }
        val avg = avgMonthlyIncome(txs)
        if (incomeText.isEmpty() && avg > 0) {
            TextButton(onClick = { incomeText = avg.toString() }) { Text("Usar mi ingreso promedio: ${money(avg)}") }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = income > 0,
                onClick = {
                    try {
                        val built = buildBudget(income, pockets, debts, recurrings, txs)
                        rows = built.filter { it.kind != "INFO" }.map { Row2(it.name, it.kind, it.amount.toString(), it.why) }
                        infos = built.filter { it.kind == "INFO" }
                        applied = false; error = null
                    } catch (e: Exception) {
                        error = "No se pudo calcular: ${e.javaClass.simpleName} ${e.message ?: ""}"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) { Text("Calcular por mí") }
            OutlinedButton(onClick = {
                val debtsM = debts.filter { it.remaining > 0 }.sumOf { minOf(it.installment, it.remaining) }
                val recM = recurrings.filter { it.type == "EXPENSE" }.sumOf { it.amount }
                rows = pockets.map { p ->
                    val value = if (p.kind == "OBLIG" && p.monthlyTarget == 0L) debtsM else p.monthlyTarget
                    Row2(p.name, p.kind, value.toString(), if (p.kind == "OBLIG") "Tus cuotas de deuda suman ${money(debtsM)}." else "Tu bolsillo actual.")
                }
                infos = if (recM > 0) listOf(BudgetLine("Gastos fijos recurrentes", "INFO", recM, "Pagos fijos que registraste; ya cuentan dentro del total.")) else emptyList()
                applied = false; error = null
            }) { Text("Armarlo yo") }
        }
        error?.let { Text(it, color = Red, fontSize = 12.sp) }

        infos.forEach { info ->
            Panel {
                Text(info.name, fontWeight = FontWeight.SemiBold)
                if (info.amount > 0) Text(money(info.amount), color = Amber)
                Text(info.why, color = Silver, fontSize = 12.sp)
            }
        }

        rows.forEachIndexed { i, r ->
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(r.name, fontWeight = FontWeight.SemiBold)
                    Text(kindName(r.kind), color = Silver, fontSize = 12.sp)
                }
                NumField("Valor mensual (COP)", r.amount) { v ->
                    rows = rows.mapIndexed { j, old -> if (j == i) old.copy(amount = v) else old }
                    applied = false
                }
                if (r.why.isNotBlank()) Text(r.why, color = Silver, fontSize = 12.sp)
                TextButton(onClick = { rows = rows.filterIndexed { j, _ -> j != i }; applied = false }) { Text("Quitar", color = Silver) }
            }
        }

        if (rows.isNotEmpty() || infos.isNotEmpty()) {
            Text("Agregar una categoría", fontWeight = FontWeight.SemiBold)
            TextF("Nombre (ej. Educación, Mascotas)", newName) { newName = it }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(newKind == "SPEND", { newKind = "SPEND" }, label = { Text("Gasto") })
                FilterChip(newKind == "SAVE", { newKind = "SAVE" }, label = { Text("Ahorro") })
                FilterChip(newKind == "OBLIG", { newKind = "OBLIG" }, label = { Text("Obligaciones") })
            }
            OutlinedButton(
                enabled = newName.isNotBlank() && rows.none { it.name.equals(newName.trim(), ignoreCase = true) },
                onClick = { rows = rows + Row2(newName.trim(), newKind, "0", "Categoría creada por ti."); newName = ""; applied = false }
            ) { Text("Agregar") }

            Text("Total repartido: ${money(total)} de ${money(income)}", fontWeight = FontWeight.SemiBold,
                color = if (total > income) Red else Color.White)

            if (tips.isNotEmpty()) {
                Panel {
                    Text("Sugerencias", fontWeight = FontWeight.SemiBold)
                    tips.forEach { Text("• " + it.text, color = if (it.warn) Amber else Silver, fontSize = 13.sp) }
                }
            }

            Button(
                enabled = rows.isNotEmpty() && total <= income && !applied,
                onClick = {
                    vm.applyBudget(rows.map { BudgetLine(it.name, it.kind, amt(it), it.why) })
                    applied = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) { Text(if (applied) "Presupuesto aplicado" else "Aplicar presupuesto") }
            if (total > income) Text("Lo repartido supera tu ingreso. Baja algún valor para poder aplicarlo.", color = Red, fontSize = 12.sp)
            if (applied) Text("Listo. Cada gasto o factura de estas categorías se descontará de su presupuesto. Ahora ve a «Plan» para apartar el dinero que tengas libre en estos bolsillos.", color = Silver, fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}
