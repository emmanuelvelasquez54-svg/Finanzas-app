package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AccountPickDialog(title: String, accounts: List<Account>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Text("¿En qué cuenta?", color = Silver, fontSize = 12.sp)
                accounts.forEach { a -> TextButton(onClick = { onPick(a.id) }) { Text(a.name) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringTab(vm: FinanzasViewModel, recurrings: List<Recurring>, accounts: List<Account>) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var day by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("EXPENSE") }
    var acc by remember { mutableLongStateOf(accounts.firstOrNull()?.id ?: 0L) }
    var del by remember { mutableStateOf<Recurring?>(null) }
    val pending = pendingRecurrings(recurrings)
    val monthly = recurrings.filter { it.type == "EXPENSE" }.sumOf { it.amount }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Pagos recurrentes", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Arriendo, internet, suscripciones, salario... Tú confirmas cada uno cada mes: nada se registra solo ni se duplica.", color = Silver, fontSize = 13.sp) }
        if (pending.isNotEmpty()) {
            item { Text("Pendientes de registrar este mes", fontWeight = FontWeight.SemiBold, color = Amber) }
            items(pending, key = { "p" + it.id }) { r ->
                Panel {
                    Text("${r.name} · ${money(r.amount)}", fontWeight = FontWeight.SemiBold)
                    Text("Día ${r.dayOfMonth} · ${if (r.type == "INCOME") "Ingreso" else "Gasto"}", color = Silver, fontSize = 12.sp)
                    Row {
                        TextButton(onClick = { vm.applyRecurring(r) }) { Text("Registrar") }
                        TextButton(onClick = { vm.skipRecurring(r) }) { Text("Omitir este mes", color = Silver) }
                    }
                }
            }
        }
        item { Text("Gastos recurrentes: ${money(monthly)} al mes · ${money(monthly * 12)} al año", color = Silver, fontSize = 13.sp) }
        items(recurrings, key = { it.id }) { r ->
            Panel {
                Text("${r.name} · ${money(r.amount)}", fontWeight = FontWeight.SemiBold)
                Text("${if (r.type == "INCOME") "Ingreso" else "Gasto"} · día ${r.dayOfMonth} · ${r.category}", color = Silver, fontSize = 12.sp)
                TextButton(onClick = { del = r }) { Text("Eliminar", color = Silver) }
            }
        }
        item { Text("Nuevo recurrente", fontWeight = FontWeight.SemiBold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(type == "EXPENSE", { type = "EXPENSE" }, label = { Text("Gasto") })
                FilterChip(type == "INCOME", { type = "INCOME" }, label = { Text("Ingreso") })
            }
        }
        item { TextF("Nombre (ej. Netflix, Arriendo)", name) { name = it } }
        item { NumField("Valor (COP)", amount) { amount = it } }
        item { NumField("Día del mes (1-31)", day) { day = it.take(2) } }
        item { TextF("Categoría (ej. Suscripciones)", cat) { cat = it } }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                accounts.forEach { a -> FilterChip(acc == a.id, { acc = a.id }, label = { Text(a.name) }) }
            }
        }
        item {
            Button(enabled = name.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0, onClick = {
                vm.addRecurring(name, type, amount.toLong(), cat, acc, day.toIntOrNull() ?: 1)
                name = ""; amount = ""; day = ""; cat = ""
            }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Guardar recurrente") }
        }
    }
    del?.let { r ->
        AlertDialog(onDismissRequest = { del = null }, title = { Text("¿Eliminar ${r.name}?") },
            text = { Text("Los movimientos ya registrados se conservan.") },
            confirmButton = { TextButton(onClick = { vm.deleteRecurring(r); del = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancelar") } })
    }
}

@Composable
fun ReceivableTab(vm: FinanzasViewModel, receivables: List<Receivable>, accounts: List<Account>) {
    var person by remember { mutableStateOf("") }
    var concept by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var settle by remember { mutableStateOf<Receivable?>(null) }
    val open = receivables.filter { !it.settled }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Por cobrar", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Gastos compartidos y préstamos a otras personas. No cuentan como ingreso hasta que los cobras.", color = Silver, fontSize = 13.sp) }
        item { Text("Pendiente de recuperar: ${money(open.sumOf { it.amount })}", fontWeight = FontWeight.SemiBold) }
        if (open.isEmpty()) item { Text("Nadie te debe nada por ahora.", color = Silver) }
        items(open, key = { it.id }) { r ->
            Panel {
                Text("${r.person} · ${money(r.amount)}", fontWeight = FontWeight.SemiBold)
                if (r.concept.isNotBlank()) Text(r.concept, color = Silver, fontSize = 12.sp)
                Row {
                    TextButton(onClick = { settle = r }) { Text("Ya me pagó") }
                    TextButton(onClick = { vm.deleteReceivable(r) }) { Text("Eliminar", color = Silver) }
                }
            }
        }
        item { Text("Nuevo", fontWeight = FontWeight.SemiBold) }
        item { TextF("¿Quién te debe?", person) { person = it } }
        item { TextF("Concepto (ej. almuerzo, préstamo)", concept) { concept = it } }
        item { NumField("Valor que te debe (COP)", amount) { amount = it } }
        item {
            Button(enabled = person.isNotBlank() && (amount.toLongOrNull() ?: 0L) > 0, onClick = {
                vm.addReceivable(person, concept, amount.toLong()); person = ""; concept = ""; amount = ""
            }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Guardar") }
        }
    }
    settle?.let { r ->
        AccountPickDialog("Cobro de ${r.person}: ${money(r.amount)}", accounts, { settle = null }) { id -> vm.settleReceivable(r, id); settle = null }
    }
}
