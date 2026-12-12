package com.finanzas.app

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AnalysisScreen(
    s: Summary, txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>, goals: List<Goal>,
    accounts: List<Account>, recurrings: List<Recurring>, receivables: List<Receivable>
) {
    var sub by remember { mutableIntStateOf(0) }
    val names = listOf("Asistente", "Gráficos", "Cierre", "Salud", "Hormiga", "Proyección", "Simulador", "Retos", "Deudas")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 16.dp, top = 12.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEachIndexed { i, n -> FilterChip(sub == i, { sub = i }, label = { Text(n) }) }
        }
        when (sub) {
            0 -> AssistantTab(AssistantData(s, accounts, txs, pockets, debts, goals, recurrings, receivables))
            1 -> StatsScreen(txs)
            2 -> ClosingTab(txs, pockets, debts)
            3 -> HealthTab(s, txs, pockets, debts)
            4 -> AntTab(txs)
            5 -> ProjectionTab(s, txs, debts)
            6 -> SimulatorTab(s, debts, pockets)
            7 -> ChallengesTab(txs, pockets)
            else -> DebtPayoffTab(debts)
        }
    }
}

@Composable
private fun ClosingTab(txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>) {
    var offset by remember { mutableIntStateOf(1) }
    val c = remember(txs, pockets, offset) { closing(txs, pockets, offset) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Cierre mensual", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(offset == 1, { offset = 1 }, label = { Text("Mes pasado (${monthLabel(1)})") })
                FilterChip(offset == 0, { offset = 0 }, label = { Text("Este mes (${monthLabel(0)})") })
            }
        }
        item {
            Panel {
                Text("Ingresos: ${money(c.income)}", color = Green)
                Text("Gastos: ${money(c.expense)}", color = Red)
                Text("Balance: ${money(c.income - c.expense)}", fontWeight = FontWeight.SemiBold)
                Text(if (c.expenseDiff >= 0) "Gastaste ${money(c.expenseDiff)} más que el mes anterior." else "Gastaste ${money(-c.expenseDiff)} menos que el mes anterior.",
                    color = Silver, fontSize = 12.sp)
            }
        }
        item {
            Panel {
                Text("Categorías con más gasto", fontWeight = FontWeight.SemiBold)
                if (c.topCats.isEmpty()) Text("Sin gastos en este mes.", color = Silver)
                c.topCats.forEach { Text("${it.first}: ${money(it.second)}") }
            }
        }
        item {
            Panel {
                Text("Presupuestos: ${c.budgetsOk} cumplidos · ${c.budgetsOver} excedidos")
                Text("Obligaciones pagadas: ${money(c.obligPaid)}")
                Text("Deudas pendientes hoy: ${money(debts.sumOf { it.remaining })}", color = Silver)
            }
        }
        item { Text("Este cierre es solo de lectura: no modifica presupuestos ni movimientos.", color = Silver, fontSize = 12.sp) }
    }
}

@Composable
private fun HealthTab(s: Summary, txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>) {
    val f = remember(txs, pockets, debts, s) { healthFactors(s, txs, pockets, debts) }
    val total = f.sumOf { it.score }
    val col = when { total >= 70 -> Green; total >= 40 -> Amber; else -> Red }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Salud financiera", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item {
            Panel {
                Text("$total / 100", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = col)
                LinearProgressIndicator(progress = { total / 100f }, color = col, modifier = Modifier.fillMaxWidth())
            }
        }
        items(f) { x ->
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(x.name, fontWeight = FontWeight.SemiBold); Text("${x.score}/${x.max}", color = Silver)
                }
                Text(x.tip, color = Silver, fontSize = 12.sp)
            }
        }
        item { Text("Indicador orientativo: no es una calificación crediticia ni una evaluación profesional.", color = Silver, fontSize = 12.sp) }
    }
}

@Composable
private fun AntTab(txs: List<Tx>) {
    var th by remember { mutableStateOf("20000") }
    val limit = th.toLongOrNull() ?: 0L
    val ants = remember(txs, limit) { antExpenses(txs, limit) }
    val monthExp = monthSum(txs, "EXPENSE").coerceAtLeast(1L)
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Gastos hormiga", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Pequeños gastos que se repiten (3 o más veces en 30 días).", color = Silver, fontSize = 13.sp) }
        item { NumField("Se considera pequeño hasta (COP)", th) { th = it } }
        if (ants.isEmpty()) item { Text("No se detectan gastos hormiga con este valor. Buen registro.", color = Silver) }
        items(ants) { a ->
            Panel {
                Text(a.category, fontWeight = FontWeight.SemiBold)
                Text("${a.count} veces · ${money(a.total)} en 30 días")
                Text("A este ritmo: ${money(a.total * 12)} al año · ${(a.total * 100 / monthExp)}% de tus gastos del mes", color = Silver, fontSize = 12.sp)
            }
        }
        if (ants.isNotEmpty()) item { Text("No tienes que eliminarlos: solo conviene saber cuánto suman y si te aportan lo que esperas.", color = Silver, fontSize = 12.sp) }
    }
}

@Composable
private fun ProjectionTab(s: Summary, txs: List<Tx>, debts: List<Debt>) {
    val horizons = listOf(7, 15, 30, 90)
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Proyección", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Escenario conservador: no cuenta ingresos futuros como dinero seguro.", color = Silver, fontSize = 13.sp) }
        items(horizons) { h ->
            val p = remember(h, txs, debts, s) { projection(h, s, txs, debts) }
            val conservative = p.balance - p.scheduled - p.variable
            Panel {
                Text("Próximos $h días", fontWeight = FontWeight.SemiBold)
                Text("Saldo real hoy: ${money(p.balance)}")
                Text("Cuotas programadas: -${money(p.scheduled)}", color = Amber)
                Text("Gastos variables estimados: -${money(p.variable)}", color = Silver)
                Text("Saldo proyectado: ${money(conservative)}", fontWeight = FontWeight.Bold, color = if (conservative < 0) Red else Color.White)
                Text("Si se repitieran tus ingresos promedio (estimado): ${money(conservative + p.incomeEst)}", color = Silver, fontSize = 12.sp)
            }
        }
        item { Text("Supuestos: gastos variables = promedio de los últimos 30 días (sin obligaciones); cuotas según el día de vencimiento de tus deudas; ingresos estimados = promedio de 90 días.", color = Silver, fontSize = 12.sp) }
    }
}

@Composable
private fun SimulatorTab(s: Summary, debts: List<Debt>, pockets: List<Pocket>) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var n by remember { mutableStateOf("1") }
    var res by remember { mutableStateOf<PurchaseResult?>(null) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("¿Me puedo permitir esta compra?", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { TextF("Producto", name) { name = it } }
        item { NumField("Precio (COP)", price) { price = it } }
        item { NumField("Número de cuotas (1 = de contado)", n) { n = it.take(2) } }
        item {
            Button(enabled = (price.toLongOrNull() ?: 0L) > 0, onClick = {
                res = evaluatePurchase(price.toLong(), n.toIntOrNull() ?: 1, s, debts, pockets)
            }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Analizar") }
        }
        res?.let { r ->
            item {
                Panel {
                    Text(if (name.isBlank()) "Resultado" else name, color = Silver, fontSize = 12.sp)
                    Text(r.verdict, fontWeight = FontWeight.Bold, fontSize = 18.sp,
                        color = when (r.level) { 0 -> Green; 1 -> Amber; else -> Red })
                    Text(r.detail, fontSize = 13.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantTab(d: AssistantData) {
    val msgs = remember { mutableStateListOf<Pair<Boolean, String>>() }
    var input by remember { mutableStateOf("") }
    fun ask(q: String) {
        if (q.isBlank()) return
        msgs.add(true to q.trim())
        msgs.add(false to assistantAnswer(q, d))
        input = ""
    }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Asistente", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Responde con tus registros, en tu teléfono y sin internet. No mueve dinero ni da asesoría financiera.", color = Silver, fontSize = 12.sp)
        LazyColumn(Modifier.weight(1f).padding(vertical = 8.dp), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (msgs.isEmpty()) item { Text("Toca una pregunta o escribe la tuya.", color = Silver) }
            items(msgs.size) { i ->
                val (mine, text) = msgs[i]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(Modifier.fillMaxWidth(0.88f).background(if (mine) Color(0xFF14337F) else Graphite, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(12.dp)) {
                        Text(text, fontSize = 14.sp)
                    }
                }
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            assistantSuggestions.forEach { q -> AssistChip(onClick = { ask(q) }, label = { Text(q, fontSize = 12.sp) }) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(input, { input = it }, label = { Text("Escribe tu pregunta") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { ask(input) }, enabled = input.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Enviar") }
        }
    }
}

@Composable
private fun ChallengesTab(txs: List<Tx>, pockets: List<Pocket>) {
    val tz = java.util.TimeZone.getDefault()
    val day = 86_400_000L
    fun key(ms: Long) = (ms + tz.getOffset(ms)) / day
    val days = txs.map { key(it.dateMillis) }.toSet()
    val today = key(System.currentTimeMillis())
    var streak = 0
    var k = if (today in days) today else today - 1
    while (k in days) { streak++; k-- }
    val b = budgetStat(pockets, txs)
    val inc = monthSum(txs, "INCOME"); val exp = monthSum(txs, "EXPENSE")

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Retos", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Metas pequeñas para crear hábito. Son opcionales, personales y no se comparan con nadie.", color = Silver, fontSize = 13.sp) }
        item {
            Panel {
                Text("Registra tus movimientos 7 días seguidos", fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(progress = { (streak / 7f).coerceIn(0f, 1f) }, color = Blue, modifier = Modifier.fillMaxWidth())
                Text(if (streak >= 7) "¡Logrado! Llevas $streak días." else "Llevas $streak de 7 días.", color = Silver, fontSize = 12.sp)
            }
        }
        item {
            Panel {
                Text("Cumple tu presupuesto del mes", fontWeight = FontWeight.SemiBold)
                if (b.target <= 0) Text("Define tu presupuesto en Mi plan → Presupuesto para activar este reto.", color = Silver, fontSize = 12.sp)
                else {
                    val pct = (b.spent * 100 / b.target).toInt()
                    LinearProgressIndicator(progress = { (b.spent.toFloat() / b.target).coerceIn(0f, 1f) },
                        color = if (pct > 100) Red else Green, modifier = Modifier.fillMaxWidth())
                    Text(if (pct <= 100) "Vas en $pct%: dentro del presupuesto." else "Superaste el presupuesto en ${money(b.spent - b.target)}. Puede pasar; el próximo mes lo ajustas.", color = Silver, fontSize = 12.sp)
                }
            }
        }
        item {
            Panel {
                Text("Gasta menos de lo que ganas este mes", fontWeight = FontWeight.SemiBold)
                if (inc <= 0) Text("Registra tus ingresos del mes para activar este reto.", color = Silver, fontSize = 12.sp)
                else {
                    LinearProgressIndicator(progress = { (exp.toFloat() / inc).coerceIn(0f, 1f) }, color = if (exp <= inc) Green else Red, modifier = Modifier.fillMaxWidth())
                    Text("Gastaste ${money(exp)} de ${money(inc)} (${exp * 100 / inc}%).", color = Silver, fontSize = 12.sp)
                }
            }
        }
    }
}
