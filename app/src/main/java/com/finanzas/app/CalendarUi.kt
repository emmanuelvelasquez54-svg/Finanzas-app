package com.finanzas.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Calendario mensual: vencimientos de deudas, pagos recurrentes y movimientos registrados. */
@Composable
fun MonthCalendarTab(txs: List<Tx>, debts: List<Debt>, recurrings: List<Recurring>) {
    var offset by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(0) }
    val sel = selected
    val cal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset) }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH)
    val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val first = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // lunes = 0
    val monthName = SimpleDateFormat("MMMM yyyy", Locale("es", "CO")).format(cal.time).replaceFirstChar { it.uppercase() }
    val now = Calendar.getInstance()
    val todayD = if (now.get(Calendar.YEAR) == year && now.get(Calendar.MONTH) == month) now.get(Calendar.DAY_OF_MONTH) else -1

    val txByDay = txs.filter {
        val c = Calendar.getInstance().apply { timeInMillis = it.dateMillis }
        c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month
    }.groupBy { Calendar.getInstance().apply { timeInMillis = it.dateMillis }.get(Calendar.DAY_OF_MONTH) }

    fun debtsOn(d: Int) = debts.filter { it.remaining > 0 && minOf(it.dueDay, dim) == d }
    fun recsOn(d: Int) = recurrings.filter { minOf(it.dayOfMonth, dim) == d }

    val weeks = (first + dim + 6) / 7

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Calendario", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { offset--; selected = 0 }) { Text("‹", fontSize = 22.sp) }
                Text(monthName, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { offset++; selected = 0 }) { Text("›", fontSize = 22.sp) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth()) {
                listOf("L", "M", "M", "J", "V", "S", "D").forEach {
                    Text(it, Modifier.weight(1f), color = Silver, fontSize = 12.sp, textAlign = TextAlign.Center)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (w in 0 until weeks) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0..6) {
                            val d = w * 7 + c - first + 1
                            if (d < 1 || d > dim) {
                                Box(Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val hasDebt = debtsOn(d).isNotEmpty()
                                val recs = recsOn(d)
                                val hasIn = recs.any { it.type == "INCOME" }
                                val hasOut = recs.any { it.type == "EXPENSE" }
                                val hasTx = txByDay.containsKey(d)
                                Column(
                                    Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                                        .background(if (sel == d) Color(0xFF22304F) else Graphite)
                                        .border(if (d == todayD) 2.dp else 0.dp, if (d == todayD) Blue else Color.Transparent, RoundedCornerShape(10.dp))
                                        .clickable { selected = d },
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                                ) {
                                    Text(d.toString(), fontSize = 13.sp, fontWeight = if (d == todayD) FontWeight.Bold else FontWeight.Normal)
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        if (hasDebt) Box(Modifier.size(5.dp).background(Amber, CircleShape))
                                        if (hasOut) Box(Modifier.size(5.dp).background(Red, CircleShape))
                                        if (hasIn) Box(Modifier.size(5.dp).background(Green, CircleShape))
                                        if (hasTx) Box(Modifier.size(5.dp).background(Blue, CircleShape))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("● Amarillo: cuota de deuda   ● Rojo: gasto recurrente   ● Verde: ingreso recurrente   ● Azul: movimientos registrados",
                color = Silver, fontSize = 11.sp)
        }
        if (sel in 1..dim) {
            item { Text("Día $sel", fontWeight = FontWeight.SemiBold) }
            val ds = debtsOn(sel); val rs = recsOn(sel); val ts = txByDay[sel] ?: emptyList()
            if (ds.isEmpty() && rs.isEmpty() && ts.isEmpty()) item { Text("Sin eventos este día.", color = Silver) }
            ds.forEach { d -> item { Panel { Text("Vence: ${d.name}", fontWeight = FontWeight.SemiBold, color = Amber); Text("Cuota ${money(minOf(d.installment, d.remaining))}", color = Silver, fontSize = 12.sp) } } }
            rs.forEach { r -> item { Panel { Text("Recurrente: ${r.name}", fontWeight = FontWeight.SemiBold); Text((if (r.type == "INCOME") "Ingreso " else "Gasto ") + money(r.amount), color = if (r.type == "INCOME") Green else Red, fontSize = 12.sp) } } }
            ts.forEach { t ->
                item {
                    val sign = when (t.type) { "INCOME" -> "+"; "EXPENSE" -> "-"; else -> "" }
                    Panel { Text(t.category + (if (t.description.isNotBlank()) " · " + t.description else ""), fontSize = 13.sp); Text(sign + money(t.amount), color = Silver, fontSize = 12.sp) }
                }
            }
        }
    }
}
