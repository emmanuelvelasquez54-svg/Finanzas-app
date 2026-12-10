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
fun PlanScreen(
    vm: FinanzasViewModel, s: Summary, txs: List<Tx>,
    pockets: List<Pocket>, debts: List<Debt>, goals: List<Goal>, accounts: List<Account>,
    recurrings: List<Recurring>, receivables: List<Receivable>
) {
    var sub by remember { mutableIntStateOf(0) }
    val names = listOf("Presupuesto", "Plan", "Bolsillos", "Metas", "Deudas", "Recurrentes", "Por cobrar", "Calendario")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 12.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, n -> FilterChip(sub == i, { sub = i }, label = { Text(n) }) }
        }
        when (sub) {
            0 -> BudgetTab(vm, txs, pockets, debts, recurrings)
            1 -> PlanTab(vm, s, debts, pockets, goals)
            2 -> PocketsTab(vm, s, txs, pockets)
            3 -> GoalsTab(vm, s, goals)
            4 -> DebtsTab(vm, txs, debts, accounts)
            5 -> RecurringTab(vm, recurrings, accounts)
            6 -> ReceivableTab(vm, receivables, accounts)
            else -> MonthCalendarTab(txs, debts, recurrings)
        }
    }
}

@Composable
private fun PlanTab(vm: FinanzasViewModel, s: Summary, debts: List<Debt>, pockets: List<Pocket>, goals: List<Goal>) {
    var incomeText by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf<List<PlanLine>>(emptyList()) }
    var amounts by remember { mutableStateOf<List<String>>(emptyList()) }
    var calculated by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val free = maxOf(s.free, 0L)
    fun amountAt(i: Int): Long = amounts.getOrNull(i)?.toLongOrNull() ?: 0L
    val total = plan.indices.sumOf { amountAt(it) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Mi plan financiero", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Dinero libre por asignar: ${money(free)}. El plan solo reparte dinero que no está ya comprometido.", color = Silver, fontSize = 13.sp)
        NumField("¿Cuánto quieres distribuir? (COP)", incomeText) { incomeText = it }
        Button(enabled = (incomeText.toLongOrNull() ?: 0L) > 0, onClick = {
            try {
                val built = buildPlan(incomeText.toLong(), s, debts, pockets, goals)
                plan = built; amounts = built.map { it.amount.toString() }; calculated = true; err = null
            } catch (e: Exception) { err = "No se pudo calcular: ${e.message ?: e.javaClass.simpleName}" }
        }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Calcular propuesta") }

        if (calculated && plan.isEmpty()) {
            Text("No hay nada que asignar: faltan bolsillos con presupuesto mensual, deudas o metas, o no hay dinero libre.", color = Silver)
        }
        plan.forEachIndexed { i, line ->
            Panel {
                Text(line.label, fontWeight = FontWeight.SemiBold)
                NumField("Valor (COP)", amounts.getOrNull(i) ?: "") { v -> amounts = amounts.mapIndexed { j, old -> if (j == i) v else old } }
                Text(line.why, color = Silver, fontSize = 12.sp)
            }
        }
        if (plan.isNotEmpty()) {
            Text("Total propuesto: ${money(total)}", fontWeight = FontWeight.SemiBold)
            err?.let { Text(it, color = Red) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (total > free) err = "El total supera tu dinero libre (${money(free)})."
                    else {
                        vm.applyPlan(plan.mapIndexed { i, l -> l.copy(amount = amountAt(i)) })
                        plan = emptyList(); amounts = emptyList(); calculated = false; incomeText = ""; err = null
                    }
                }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Aceptar plan") }
                OutlinedButton(onClick = { plan = emptyList(); amounts = emptyList(); calculated = false; err = null }) { Text("Rechazar") }
            }
        } else err?.let { Text(it, color = Red) }
        Spacer(Modifier.height(24.dp))
    }
}

private fun kindLabel(k: String) = when (k) { "OBLIG" -> "Obligaciones"; "SAVE" -> "Ahorro"; else -> "Gasto" }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PocketsTab(vm: FinanzasViewModel, s: Summary, txs: List<Tx>, pockets: List<Pocket>) {
    var assign by remember { mutableStateOf<Pocket?>(null) }
    var release by remember { mutableStateOf<Pocket?>(null) }
    var del by remember { mutableStateOf<Pocket?>(null) }
    var editBudget by remember { mutableStateOf<Pocket?>(null) }
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("SPEND") }
    var target by remember { mutableStateOf("") }
    val free = maxOf(s.free, 0L)

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Bolsillos y presupuestos", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Libre por asignar: ${money(free)}", color = Silver) }
        items(pockets, key = { it.id }) { p ->
            val spent = txs.filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount }
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(p.name, fontWeight = FontWeight.SemiBold)
                    Text(kindLabel(p.kind), color = Silver, fontSize = 12.sp)
                }
                Text(if (p.balance < 0) "Excedido: ${money(p.balance)}" else "Disponible: ${money(p.balance)}",
                    color = if (p.balance < 0) Red else androidx.compose.ui.graphics.Color.White)
                if (p.kind == "SPEND" && p.monthlyTarget > 0) {
                    val pct = (spent * 100 / p.monthlyTarget).toInt()
                    val col = when { pct >= 90 -> Red; pct >= 75 -> Amber; else -> Blue }
                    LinearProgressIndicator(progress = { (spent.toFloat() / p.monthlyTarget).coerceIn(0f, 1f) }, color = col, modifier = Modifier.fillMaxWidth())
                    val alert = when { pct >= 100 -> " · presupuesto agotado"; pct >= 90 -> " · cerca del límite"; pct >= 75 -> " · 75% usado"; pct >= 50 -> " · mitad usada"; else -> "" }
                    Text("Gastado ${money(spent)} de ${money(p.monthlyTarget)} ($pct%)$alert", color = Silver, fontSize = 12.sp)
                } else if (p.monthlyTarget > 0) {
                    Text("Meta mensual: ${money(p.monthlyTarget)}", color = Silver, fontSize = 12.sp)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { assign = p }) { Text("Asignar") }
                    TextButton(onClick = { editBudget = p }) { Text("Presupuesto") }
                    TextButton(onClick = { release = p }, enabled = p.balance > 0) { Text("Liberar") }
                    TextButton(onClick = { del = p }) { Text("Eliminar", color = Silver) }
                }
            }
        }
        item { Text("Nuevo bolsillo", fontWeight = FontWeight.SemiBold) }
        item { TextF("Nombre", name) { name = it } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(kind == "SPEND", { kind = "SPEND" }, label = { Text("Gasto") })
                FilterChip(kind == "SAVE", { kind = "SAVE" }, label = { Text("Ahorro") })
                FilterChip(kind == "OBLIG", { kind = "OBLIG" }, label = { Text("Obligaciones") })
            }
        }
        item { NumField("Presupuesto mensual (COP, opcional)", target) { target = it } }
        item {
            Button(enabled = name.isNotBlank(), onClick = { vm.addPocket(name, kind, target.toLongOrNull() ?: 0L); name = ""; target = "" },
                colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Crear bolsillo") }
        }
    }
    assign?.let { p -> AmountDialog("Asignar a ${p.name}", free, onDismiss = { assign = null }) { vm.adjustPocket(p.id, it); assign = null } }
    release?.let { p -> AmountDialog("Liberar de ${p.name}", maxOf(p.balance, 0L), onDismiss = { release = null }) { vm.adjustPocket(p.id, -it); release = null } }
    editBudget?.let { p -> AmountDialog("Presupuesto mensual de ${p.name}", 100_000_000L, p.monthlyTarget, onDismiss = { editBudget = null }) { vm.setPocketTarget(p.id, it); editBudget = null } }
    del?.let { p ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text("¿Eliminar ${p.name}?") },
            text = { Text("Su dinero reservado volverá a quedar libre. Los movimientos pasados se conservan.") },
            confirmButton = { TextButton(onClick = { vm.deletePocket(p); del = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancelar") } })
    }
}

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

@Composable
private fun CalendarTab(debts: List<Debt>) {
    val upcoming = debts.filter { it.remaining > 0 }.sortedBy { daysUntil(it.dueDay) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Próximos vencimientos", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        if (upcoming.isEmpty()) item { Text("No tienes obligaciones pendientes.", color = Silver) }
        items(upcoming, key = { it.id }) { d ->
            val n = daysUntil(d.dueDay)
            Panel {
                Text(d.name, fontWeight = FontWeight.SemiBold)
                Text(if (n == 0) "Vence hoy" else "Vence en $n días (día ${d.dueDay})",
                    color = if (n <= 5) Amber else Silver)
                Text("Cuota: ${money(minOf(d.installment, d.remaining))}", color = Silver, fontSize = 12.sp)
            }
        }
    }
}
