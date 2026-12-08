package com.finanzas.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth(fraction.coerceIn(0.01f, 1f)).height(8.dp).background(color, RoundedCornerShape(4.dp)))
}

@Composable
fun StatsScreen(txs: List<Tx>) {
    val byCat = txs.filter { it.type == "EXPENSE" && isThisMonth(it.dateMillis) }
        .groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        .toList().sortedByDescending { it.second }
    val maxCat = byCat.maxOfOrNull { it.second } ?: 0L
    val months = (5 downTo 0).map { Triple(monthLabel(it), monthSum(txs, "INCOME", it), monthSum(txs, "EXPENSE", it)) }
    val maxM = months.maxOf { maxOf(it.second, it.third) }

    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Estadísticas", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
        item { Text("Gastos por categoría (este mes)", fontWeight = FontWeight.SemiBold) }
        if (byCat.isEmpty()) item { Text("Aún no hay gastos este mes.", color = Silver) }
        items(byCat) { (cat, v) ->
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(cat); Text(money(v), color = Silver) }
                Bar(if (maxCat > 0) v.toFloat() / maxCat else 0f, Blue)
            }
        }
        item { Text("Ingresos vs. gastos (6 meses)", fontWeight = FontWeight.SemiBold) }
        items(months) { (label, inc, exp) ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(label, color = Silver, fontSize = 12.sp)
                Bar(if (maxM > 0) inc.toFloat() / maxM else 0f, Green)
                Bar(if (maxM > 0) exp.toFloat() / maxM else 0f, Red)
                Text("Ingresos ${money(inc)}  ·  Gastos ${money(exp)}", fontSize = 11.sp, color = Silver)
            }
        }
    }
}
