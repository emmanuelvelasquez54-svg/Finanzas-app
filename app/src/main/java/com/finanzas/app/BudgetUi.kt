package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Presupuesto automático. Usa Column con scroll (no LazyColumn) para que la lista editable y los valores nunca se desfasen. */
@Composable
fun BudgetTab(vm: FinanzasViewModel, txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>, recurrings: List<Recurring>) {
    var incomeText by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<BudgetLine>>(emptyList()) }
    var amounts by remember { mutableStateOf<List<String>>(emptyList()) }
    var applied by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val income = incomeText.toLongOrNull() ?: 0L

    fun amountAt(i: Int): Long = amounts.getOrNull(i)?.toLongOrNull() ?: 0L
    val total = lines.indices.sumOf { i -> if (lines[i].kind == "INFO") lines[i].amount else amountAt(i) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Presupuesto automático", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Dime cuánto ganas al mes y la app reparte: primero tus obligaciones, luego ahorro y el resto en gastos. Puedes ajustar todo antes de aplicar.", color = Silver, fontSize = 13.sp)
        NumField("Ingreso mensual (COP)", incomeText) { incomeText = it; applied = false }
        val avg = avgMonthlyIncome(txs)
        if (incomeText.isEmpty() && avg > 0) {
            TextButton(onClick = { incomeText = avg.toString() }) { Text("Usar mi ingreso promedio: ${money(avg)}") }
        }
        Button(
            enabled = income > 0,
            onClick = {
                try {
                    val built = buildBudget(income, pockets, debts, recurrings, txs)
                    lines = built
                    amounts = built.map { it.amount.toString() }
                    applied = false
                    error = null
                } catch (e: Exception) {
                    error = "No se pudo calcular: ${e.javaClass.simpleName} ${e.message ?: ""}"
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = Blue)
        ) { Text("Calcular mi presupuesto") }
        error?.let { Text(it, color = Red, fontSize = 12.sp) }

        lines.forEachIndexed { i, line ->
            Panel {
                Text(line.name, fontWeight = FontWeight.SemiBold)
                if (line.kind == "INFO") {
                    if (line.amount > 0) Text(money(line.amount), color = Amber)
                } else {
                    NumField("Valor mensual (COP)", amounts.getOrNull(i) ?: "") { v ->
                        amounts = amounts.mapIndexed { j, old -> if (j == i) v else old }
                        applied = false
                    }
                }
                Text(line.why, color = Silver, fontSize = 12.sp)
            }
        }

        if (lines.isNotEmpty()) {
            Text("Total repartido: ${money(total)} de ${money(income)}", fontWeight = FontWeight.SemiBold,
                color = if (total > income) Red else Color.White)
            if (total > income) Text("Lo repartido supera tu ingreso. Baja algún valor.", color = Red, fontSize = 12.sp)
            Button(
                enabled = total <= income && !applied,
                onClick = {
                    vm.applyBudget(lines.mapIndexed { i, x -> if (x.kind == "INFO") x else x.copy(amount = amountAt(i)) })
                    applied = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) { Text(if (applied) "Presupuesto aplicado" else "Aplicar presupuesto") }
            if (applied) Text("Listo. Cada gasto o factura de estas categorías se descontará de su presupuesto. Ahora ve a «Plan» para apartar el dinero que tengas libre en estos bolsillos.", color = Silver, fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}
