package com.finanzas.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Tile = Color(0xFF1C1D22)

fun catIcon(name: String): String = when (name.lowercase()) {
    "alimentación" -> "🍽️"
    "transporte" -> "🚌"
    "servicios públicos" -> "💡"
    "salud" -> "💊"
    "gastos personales" -> "🛍️"
    "entretenimiento" -> "🎬"
    "otros" -> "📦"
    "obligaciones" -> "📅"
    "salario" -> "💼"
    "trabajo independiente" -> "🧑‍💻"
    "ventas" -> "🏷️"
    "otros ingresos" -> "➕"
    "cobros" -> "🤝"
    else -> "•"
}

@Composable
private fun RowScope.Seg(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f).background(if (selected) color else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick).padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (selected) Color.White else Silver, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Key(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.height(52.dp).background(Tile, RoundedCornerShape(14.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Chip2(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.background(if (selected) Color(0xFF14337F) else Tile, RoundedCornerShape(12.dp))
            .border(1.dp, if (selected) Blue else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)
    ) { Text(label, fontSize = 13.sp, maxLines = 1) }
}

/** Registro de movimientos como tarjeta que sube desde abajo, con teclado numérico propio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDialog(
    accounts: List<Account>, pockets: List<Pocket>, initialType: String,
    initialAmount: Long = 0L, initialCategory: String = "", initialDesc: String = "", initialAccount: Long = 0L,
    title: String = "Registrar movimiento", note: String? = null,
    hint: ((String, String, Long) -> List<Hint>)? = null,
    onDismiss: () -> Unit, onSave: (String, Long, String, Long, String) -> Unit
) {
    var type by remember { mutableStateOf(initialType) }
    var digits by remember { mutableStateOf(if (initialAmount > 0) initialAmount.toString() else "") }
    var category by remember { mutableStateOf(initialCategory) }
    var desc by remember { mutableStateOf(initialDesc) }
    var accId by remember { mutableLongStateOf(if (initialAccount != 0L) initialAccount else accounts.firstOrNull()?.id ?: 0L) }
    val v = digits.toLongOrNull() ?: 0L
    val cats = if (type == "EXPENSE")
        (pockets.filter { it.kind == "SPEND" }.map { it.name } + listOf("Salud", "Servicios públicos", "Otros")).distinct()
    else listOf("Salario", "Trabajo independiente", "Ventas", "Otros ingresos")
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = sheet,
        containerColor = Color(0xFF101114),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(title, color = Silver, fontSize = 13.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Row(Modifier.fillMaxWidth().background(Graphite, RoundedCornerShape(14.dp)).padding(4.dp)) {
                Seg("Gasto", type == "EXPENSE", Red) { type = "EXPENSE"; category = "" }
                Seg("Ingreso", type == "INCOME", Green) { type = "INCOME"; category = "" }
            }
            Text(
                money(v), fontSize = 46.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                color = if (type == "INCOME") Green else Color.White, modifier = Modifier.fillMaxWidth()
            )
            if (note != null) Text(note, color = Amber, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            (hint?.invoke(type, category, v) ?: emptyList()).forEach { h ->
                Text(h.text, color = if (h.warn) Amber else Silver, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }

            Text("Categoría", color = Silver, fontSize = 12.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { c ->
                    val sel = category.equals(c, ignoreCase = true)
                    Column(
                        Modifier.width(86.dp).background(if (sel) Color(0xFF14337F) else Tile, RoundedCornerShape(16.dp))
                            .border(1.dp, if (sel) Blue else Color.Transparent, RoundedCornerShape(16.dp))
                            .clickable { category = c }.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(catIcon(c), fontSize = 22.sp)
                        Text(c, fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
            TextF("Otra categoría (opcional)", category) { category = it }

            Text("Cuenta", color = Silver, fontSize = 12.sp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { a -> Chip2(a.name, accId == a.id) { accId = a.id } }
            }
            TextF("Descripción (opcional)", desc) { desc = it }

            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "000", "0", "⌫").chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { k ->
                        Key(k, Modifier.weight(1f)) {
                            digits = if (k == "⌫") digits.dropLast(1)
                            else (digits + k).trimStart('0').let { if (it.length <= 10) it else digits }
                        }
                    }
                }
            }
            Button(
                onClick = { onSave(type, v, category, accId, desc) },
                enabled = v > 0 && accId != 0L,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (type == "INCOME") Green else Blue)
            ) { Text("Guardar", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}
