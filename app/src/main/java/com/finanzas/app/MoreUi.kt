package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

/** Gastos fijos del mes: tú decides cuándo pagar cada uno; al pagar se descuenta de tu dinero disponible. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FixedTab(vm: FinanzasViewModel, recurrings: List<Recurring>, accounts: List<Account>) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Recurring?>(null) }
    var del by remember { mutableStateOf<Recurring?>(null) }
    val fixed = recurrings.filter { it.type == "EXPENSE" }.sortedBy { it.dayOfMonth }
    val st = fixedStat(recurrings)
    val pending = fixed.filter { !isPaid(it) }
    val accName = accounts.associate { it.id to it.name }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Gastos fijos", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Arriendo, servicios, suscripciones, cuotas... Cuando recibas un ingreso, toca «Pagar» en los que quieras: se descuentan de tu dinero disponible. Nada se paga solo.", color = Silver, fontSize = 13.sp)
        Panel {
            Text("Este mes", fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(progress = { if (st.total > 0) st.paid.toFloat() / st.total else 0f }, color = Green, modifier = Modifier.fillMaxWidth())
            Text("Pagados ${st.paidCount} de ${st.count}", color = Silver, fontSize = 12.sp)
            Text("Total ${money(st.total)} · Pagado ${money(st.paid)} · Pendiente ${money(st.pending)}", fontSize = 13.sp)
        }
        if (fixed.isEmpty()) Text("Aún no tienes gastos fijos. Agrega el primero.", color = Silver)
        fixed.forEach { r ->
            val paid = isPaid(r)
            val days = daysUntil(r.dayOfMonth)
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(r.name, fontWeight = FontWeight.SemiBold)
                    Text(money(r.amount), fontWeight = FontWeight.SemiBold)
                }
                Text(
                    if (paid) "✓ Pagado este mes" else if (days == 0) "Vence hoy" else "Vence el día ${r.dayOfMonth} (en $days días)",
                    color = if (paid) Green else if (days <= 3) Amber else Silver, fontSize = 12.sp
                )
                Text("${r.category} · ${accName[r.accountId] ?: "Cuenta"}", color = Silver, fontSize = 11.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!paid) Button(onClick = { vm.payFixed(listOf(r)) }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Pagar") }
                    TextButton(onClick = { editing = r }) { Text("Editar") }
                    TextButton(onClick = { del = r }) { Text("Eliminar", color = Silver) }
                }
            }
        }
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Agregar gasto fijo") }
        if (pending.size > 1) OutlinedButton(onClick = { vm.payFixed(pending) }, modifier = Modifier.fillMaxWidth()) { Text("Pagar todos los pendientes (${money(st.pending)})") }
        Spacer(Modifier.height(24.dp))
    }

    if (adding) FixedDialog(null, accounts, onDismiss = { adding = false }) { name, amount, day, acc, cat ->
        vm.addRecurring(name, "EXPENSE", amount, cat, acc, day); adding = false
    }
    editing?.let { r ->
        FixedDialog(r, accounts, onDismiss = { editing = null }) { name, amount, day, acc, cat ->
            vm.updateRecurring(r.id, name, amount, day, acc, cat); editing = null
        }
    }
    del?.let { r ->
        AlertDialog(
            onDismissRequest = { del = null },
            title = { Text("¿Eliminar ${r.name}?") },
            text = { Text("Los pagos ya registrados se conservan en Movimientos.") },
            confirmButton = { TextButton(onClick = { vm.deleteRecurring(r); del = null }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { del = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FixedDialog(
    r: Recurring?, accounts: List<Account>, onDismiss: () -> Unit,
    onSave: (String, Long, Int, Long, String) -> Unit
) {
    var name by remember { mutableStateOf(r?.name ?: "") }
    var amount by remember { mutableStateOf(r?.amount?.toString() ?: "") }
    var day by remember { mutableStateOf(r?.dayOfMonth?.toString() ?: "") }
    var cat by remember { mutableStateOf(r?.category ?: "Vivienda") }
    var acc by remember { mutableLongStateOf(r?.accountId ?: (accounts.firstOrNull()?.id ?: 0L)) }
    val v = amount.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (r == null) "Nuevo gasto fijo" else "Editar gasto fijo") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextF("Nombre (ej. Arriendo, Internet)", name) { name = it }
                NumField("Valor (COP)", amount) { amount = it }
                NumField("Día del mes en que vence (1-31)", day) { day = it.take(2) }
                TextF("Categoría", cat) { cat = it }
                Text("Se paga desde la cuenta:", color = Silver, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { a -> FilterChip(acc == a.id, { acc = a.id }, label = { Text(a.name) }) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && v > 0 && acc != 0L, onClick = { onSave(name, v, day.toIntOrNull() ?: 1, acc, cat) }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

/** Tarjeta que aparece al registrar un ingreso: eliges qué gastos fijos pagar con ese dinero. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayFixedSheet(income: Long, pending: List<Recurring>, available: Long, onPay: (List<Recurring>) -> Unit, onSkip: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val chosen = pending.filter { it.id in selected }
    val total = chosen.sumOf { it.amount }
    ModalBottomSheet(
        onDismissRequest = onSkip, sheetState = sheet, containerColor = Graphite,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Ingreso registrado: ${money(income)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text("¿Quieres pagar gastos fijos ahora? Elige los que desees.", color = Silver, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text("Dinero disponible: ${money(available)}  ·  Después de pagar: ${money(available - total)}",
                color = if (available - total < 0) Red else Blue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            pending.forEach { r ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = r.id in selected, onCheckedChange = { on -> selected = if (on) selected + r.id else selected - r.id })
                    Column(Modifier.weight(1f)) {
                        Text(r.name)
                        Text("Vence el día ${r.dayOfMonth}", color = Silver, fontSize = 11.sp)
                    }
                    Text(money(r.amount), color = Silver)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { selected = pending.map { it.id }.toSet() }) { Text("Seleccionar todos") }
                TextButton(onClick = { selected = emptySet() }) { Text("Ninguno", color = Silver) }
            }
            Button(
                enabled = chosen.isNotEmpty(), onClick = { onPay(chosen) },
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) { Text("Pagar ${chosen.size} (${money(total)})", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Ahora no", color = Silver) }
        }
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
