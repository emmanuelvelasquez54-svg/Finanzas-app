package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Límites opcionales por categoría: avisan al llegar al 75%, 90% y 100%. */
@Composable
fun LimitsTab(txs: List<Tx>, recurrings: List<Recurring>) {
    val ctx = LocalContext.current
    val limits = Limits.state
    var editing by remember { mutableStateOf<String?>(null) }
    val cats = expenseCategories(txs, recurrings)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Límites por categoría", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Opcional. Ponle un tope mensual a las categorías donde quieres controlarte y la app te avisa al llegar al 75%, 90% y 100%. No reparte ni aparta dinero: tu dinero disponible sigue siendo el mismo.", color = Silver, fontSize = 13.sp)
        cats.forEach { c ->
            val limit = limits[c] ?: 0L
            val spent = txs.filter { it.type == "EXPENSE" && it.category == c && isThisMonth(it.dateMillis) }.sumOf { it.amount }
            val pct = if (limit > 0) (spent * 100 / limit).toInt() else 0
            val col = when { pct >= 100 -> Red; pct >= 75 -> Amber; else -> Blue }
            Panel {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(c, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { editing = c }) { Text(if (limit > 0) "Cambiar" else "Poner límite") }
                }
                if (limit > 0) {
                    LinearProgressIndicator(progress = { (spent.toFloat() / limit).coerceIn(0f, 1f) }, color = col, modifier = Modifier.fillMaxWidth())
                    Text("Gastado ${money(spent)} de ${money(limit)} ($pct%)" + (if (pct >= 100) " · límite superado" else ""), color = if (pct >= 75) col else Silver, fontSize = 12.sp)
                } else {
                    Text("Gastado este mes: ${money(spent)}", color = Silver, fontSize = 12.sp)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { c ->
        LimitDialog(c, limits[c] ?: 0L, onDismiss = { editing = null },
            onSave = { Limits.set(ctx, c, it); editing = null },
            onClear = { Limits.set(ctx, c, 0L); editing = null })
    }
}

@Composable
private fun LimitDialog(category: String, current: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit, onClear: () -> Unit) {
    var t by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    val v = t.toLongOrNull() ?: 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Límite mensual de $category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NumField("Límite (COP al mes)", t) { t = it }
                if (current > 0) TextButton(onClick = onClear) { Text("Quitar límite", color = Red) }
            }
        },
        confirmButton = { TextButton(enabled = v > 0, onClick = { onSave(v) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
