package com.finanzas.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun duration(m: Int): String {
    if (m >= 600) return "más de 50 años"
    val y = m / 12
    val r = m % 12
    return when {
        y == 0 -> "$r meses"
        r == 0 -> "$y años"
        else -> "$y años y $r meses"
    }
}

@Composable
fun DebtPayoffTab(debts: List<Debt>) {
    val active = debts.filter { it.remaining > 0 }
    var rates by remember(active.size) { mutableStateOf(List(active.size) { "0" }) }
    var extraText by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Pair<Payoff, Payoff>?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Pago de deudas", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Compara dos métodos: bola de nieve (pagar primero la deuda más pequeña) y avalancha (pagar primero la de mayor tasa).", color = Silver, fontSize = 13.sp)
        if (active.isEmpty()) {
            Text("No tienes deudas pendientes registradas. Agrégalas en Mi plan → Deudas.", color = Silver)
        } else {
            active.forEachIndexed { i, d ->
                Panel {
                    Text(d.name, fontWeight = FontWeight.SemiBold)
                    Text("Pendiente ${money(d.remaining)} · cuota ${money(d.installment)}", color = Silver, fontSize = 12.sp)
                    OutlinedTextField(
                        rates.getOrElse(i) { "0" }, { v -> rates = rates.mapIndexed { j, old -> if (j == i) v.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6) else old } },
                        label = { Text("Tasa anual (%) — mírala en tu extracto") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            NumField("Dinero extra al mes para deudas (COP, opcional)", extraText) { extraText = it }
            Button(onClick = {
                val bp = active.indices.map { i ->
                    val t = rates.getOrElse(i) { "0" }.replace(',', '.').toDoubleOrNull() ?: 0.0
                    (t * 100).toLong()
                }
                val extra = extraText.toLongOrNull() ?: 0L
                result = Pair(simulatePayoff(active, bp, extra, "SNOWBALL"), simulatePayoff(active, bp, extra, "AVALANCHE"))
            }, colors = ButtonDefaults.buttonColors(containerColor = Blue)) { Text("Comparar métodos") }

            result?.let { (snow, aval) ->
                listOf("Bola de nieve" to snow, "Avalancha" to aval).forEach { (name, r) ->
                    Panel {
                        Text(name, fontWeight = FontWeight.SemiBold)
                        if (!r.finished) Text("Con esos pagos no se terminan de pagar las deudas en 50 años. Sube el pago mensual.", color = Red, fontSize = 13.sp)
                        else {
                            Text("Terminas en ${duration(r.months)}")
                            Text("Intereses pagados: ${money(r.interest)}", color = Silver)
                            if (r.order.isNotEmpty()) Text("Orden en que se cancelan: " + r.order.joinToString(" → "), color = Silver, fontSize = 12.sp)
                        }
                    }
                }
                if (snow.finished && aval.finished) {
                    val diff = snow.interest - aval.interest
                    Text(
                        when {
                            diff > 0 -> "La avalancha te ahorra ${money(diff)} en intereses frente a la bola de nieve."
                            diff < 0 -> "La bola de nieve te ahorra ${money(-diff)} en intereses frente a la avalancha."
                            else -> "Con estos datos los dos métodos cuestan lo mismo."
                        }, fontWeight = FontWeight.SemiBold
                    )
                    Text("La avalancha suele costar menos intereses; la bola de nieve da victorias rápidas que ayudan a mantener la constancia.", color = Silver, fontSize = 12.sp)
                }
            }
            Text("Es una simulación educativa: supone pagos constantes y no incluye comisiones ni seguros. No realiza ningún pago.", color = Silver, fontSize = 11.sp)
        }
        Spacer(Modifier.height(24.dp))
    }
}
