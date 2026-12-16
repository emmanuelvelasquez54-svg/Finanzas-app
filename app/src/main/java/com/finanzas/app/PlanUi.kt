package com.finanzas.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp





@Composable
private fun GoalsTab(vm: FinanzasViewModel, s: Summary, goals: List<Goal>) {
    var add by remember { mutableStateOf<Goal?>(null) }
    var del by remember { mutableStateOf<Goal?>(null) }
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    val free = maxOf(s.free, 0L)
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Metas de ahorro", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        if (goals.isEmpty()) item { Text("Crea tu primera meta abajo.", color = Silver) }
        items(goals, key = { it.id }) { g ->
            val pct = if (g.target > 0) (g.saved * 100 / g.target).toInt() else 0
            Panel {
                Text(g.name, fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(progress = { (g.saved.toFloat() / g.target).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text("${money(g.saved)} de ${money(g.target)} ($pct%)", color = Silver, fontSize = 12.sp)
                Row {
                    TextButton(onClick = { add = g }, enabled = g.saved < g.target) { Text("Aportar") }
                    TextButton(onClick = { del = g }) { Text("Eliminar", color = Silver) }
                }
            }
        }
        item { Text("Nueva meta", fontWeight = FontWeight.SemiBold) }
        item { TextF("Nombre", name) { name = it } }
        item { NumField("Valor objetivo (COP)", target) { target = it } }
        item {
            Button(enabled = name.isNotBlank() && (target.toLongOrNull() ?: 0L) > 0, onClick = { vm.addGoal(name, target.toLong()); name = ""; target = "" },
                colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Crear meta") }
        }
    }
    add?.let { g -> AmountDialog("Aportar a ${g.name}", minOf(free, g.target - g.saved), onDismiss = { add = null }) { vm.contribute(g.id, it); add = null } }
    del?.let { g ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text("¿Eliminar ${g.name}?") },
            text = { Text("Lo ahorrado en esta meta volverá a quedar libre.") },
            confirmButton = { TextButton(onClick = { vm.deleteGoal(g); del = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancelar") } })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtsTab(vm: FinanzasViewModel, txs: List<Tx>, debts: List<Debt>, accounts: List<Account>) {
    var pay by remember { mutableStateOf<Debt?>(null) }
    var del by remember { mutableStateOf<Debt?>(null) }
    var name by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var inst by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Deudas y obligaciones", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Total pendiente: ${money(debts.sumOf { it.remaining })}", color = Silver) }
        items(debts, key = { it.id }) { d ->
            Panel {
                Text(d.name, fontWeight = FontWeight.SemiBold)
                Text("Pendiente ${money(d.remaining)} de ${money(d.total)}", color = Silver, fontSize = 12.sp)
                Text("Cuota ${money(d.installment)} · vence el día ${d.dueDay}", color = Silver, fontSize = 12.sp)
                Row {
                    TextButton(onClick = { pay = d }, enabled = d.remaining > 0) { Text("Registrar pago") }
                    TextButton(onClick = { del = d }) { Text("Eliminar", color = Silver) }
                }
            }
        }
        item { Text("Nueva deuda", fontWeight = FontWeight.SemiBold) }
        item { TextF("Nombre", name) { name = it } }
        item { NumField("Saldo pendiente (COP)", total) { total = it } }
        item { NumField("Valor de la cuota (COP)", inst) { inst = it } }
        item { NumField("Día de vencimiento (1-31)", day) { day = it.take(2) } }
        item {
            Button(enabled = name.isNotBlank() && (total.toLongOrNull() ?: 0L) > 0, onClick = {
                vm.addDebt(name, total.toLong(), inst.toLongOrNull() ?: 0L, day.toIntOrNull() ?: 1)
                name = ""; total = ""; inst = ""; day = ""
            }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Crear deuda") }
        }
    }
    pay?.let { d ->
        var amount by remember(d.id) { mutableStateOf(minOf(d.installment, d.remaining).toString()) }
        var acc by remember(d.id) { mutableLongStateOf(accounts.firstOrNull()?.id ?: 0L) }
        val v = amount.toLongOrNull() ?: 0L
        val bal = accounts.firstOrNull { it.id == acc }?.let { balanceOf(it, txs) } ?: 0L
        AlertDialog(
            onDismissRequest = { pay = null },
            title = { Text("Pago: ${d.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField("Valor (COP)", amount) { amount = it }
                    Text("Cuenta de pago", color = Silver, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { accounts.forEach { a -> FilterChip(acc == a.id, { acc = a.id }, label = { Text(a.name) }) } }
                    Text("Saldo de la cuenta: ${money(bal)}. Máximo: ${money(d.remaining)}.", color = Silver, fontSize = 12.sp)
                }
            },
            confirmButton = { TextButton(enabled = v in 1L..d.remaining && v <= bal, onClick = { vm.payDebt(d.id, v, acc); pay = null }) { Text("Pagar") } },
            dismissButton = { TextButton(onClick = { pay = null }) { Text("Cancelar") } }
        )
    }
    del?.let { d ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text("¿Eliminar ${d.name}?") },
            text = { Text("Los pagos ya registrados se conservan en Movimientos.") },
            confirmButton = { TextButton(onClick = { vm.deleteDebt(d); del = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancelar") } })
    }
}


/** "Mi dinero": gastos fijos, metas, deudas, por cobrar y calendario. */
@Composable
fun PlanScreen(
    vm: FinanzasViewModel, s: Summary, txs: List<Tx>,
    debts: List<Debt>, goals: List<Goal>, accounts: List<Account>,
    recurrings: List<Recurring>, receivables: List<Receivable>
) {
    var sub by remember { mutableIntStateOf(0) }
    val names = listOf("Gastos fijos", "Límites", "Metas", "Deudas", "Por cobrar", "Calendario")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 12.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, n -> FilterChip(sub == i, { sub = i }, label = { Text(n) }) }
        }
        when (sub) {
            0 -> FixedTab(vm, recurrings, accounts)
            1 -> LimitsTab(txs, recurrings)
            2 -> GoalsTab(vm, s, goals)
            3 -> DebtsTab(vm, txs, debts, accounts)
            4 -> ReceivableTab(vm, receivables, accounts)
            else -> MonthCalendarTab(txs, debts, recurrings)
        }
    }
}
