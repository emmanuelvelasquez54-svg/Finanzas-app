package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun BudgetTab(vm: FinanzasViewModel, txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>, recurrings: List<Recurring>) {
    var incomeText by remember { mutableStateOf(avgMonthlyIncome(txs).let { if (it > 0) it.toString() else "" }) }
    var lines by remember { mutableStateOf<List<BudgetLine>?>(null) }
    var applied by remember { mutableStateOf(false) }
    val edits = remember(lines) { mutableStateListOf<String>().apply { lines?.forEach { add(it.amount.toString()) } } }
    val income = incomeText.toLongOrNull() ?: 0L

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Presupuesto automático", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Dime cuánto ganas al mes y la app reparte: primero tus obligaciones, luego ahorro y el resto en gastos. Puedes ajustar todo antes de aplicar.", color = Silver, fontSize = 13.sp) }
        item { NumField("Ingreso mensual (COP)", incomeText) { incomeText = it; applied = false } }
        item {
            Button(enabled = income > 0, onClick = { lines = buildBudget(income, pockets, debts, recurrings, txs); applied = false },
                colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Calcular mi presupuesto") }
        }
        val l = lines
        if (l != null) {
            l.forEachIndexed { i, line ->
                item {
                    Panel {
                        Text(line.name, fontWeight = FontWeight.SemiBold)
                        if (line.kind == "INFO") {
                            if (line.amount > 0) Text(money(line.amount), color = Amber)
                        } else {
                            NumField("Valor mensual (COP)", edits[i]) { edits[i] = it; applied = false }
                        }
                        Text(line.why, color = Silver, fontSize = 12.sp)
                    }
                }
            }
            val total = l.indices.sumOf { if (l[it].kind == "INFO") l[it].amount else (edits[it].toLongOrNull() ?: 0L) }
            item {
                Text("Total repartido: ${money(total)} de ${money(income)}", fontWeight = FontWeight.SemiBold,
                    color = if (total > income) Red else androidx.compose.ui.graphics.Color.White)
            }
            if (total > income) item { Text("Lo repartido supera tu ingreso. Baja algún valor.", color = Red, fontSize = 12.sp) }
            item {
                Button(enabled = total <= income && !applied, onClick = {
                    vm.applyBudget(l.mapIndexed { i, x -> if (x.kind == "INFO") x else x.copy(amount = edits[i].toLongOrNull() ?: 0L) })
                    applied = true
                }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text(if (applied) "Presupuesto aplicado" else "Aplicar presupuesto") }
            }
            if (applied) item {
                Text("Listo. Cada gasto o factura de estas categorías se descontará de su presupuesto. Ahora ve a «Plan» para apartar el dinero que tengas libre en estos bolsillos.", color = Silver, fontSize = 13.sp)
            }
        }
    }
}
