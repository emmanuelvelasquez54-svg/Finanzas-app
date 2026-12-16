package com.finanzas.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val manual = listOf(
    "Primeros pasos" to "1) En Perfil revisa tus cuentas (efectivo, Nequi, banco) y su saldo inicial.\n2) En Mi dinero → Gastos fijos agrega arriendo, servicios, suscripciones y cuotas, con su valor y día de vencimiento.\n3) Registra tus ingresos y gastos con el botón +. Elige la categoría de cada uno.",
    "Ingresos y gastos" to "Toca + (o «− Gasto» / «+ Ingreso» en Inicio). Pon el valor con el teclado, elige categoría y cuenta, y guarda. Tus ingresos y gastos se agrupan por categoría en Inicio. Toca un movimiento en Movimientos para editarlo, duplicarlo, eliminarlo (con «Deshacer») o adjuntarle una factura.",
    "Pagar gastos fijos" to "Cuando registras un ingreso, se abre una tarjeta con tus gastos fijos pendientes: marca los que quieras pagar y toca «Pagar». Cada uno se registra como gasto y se descuenta de tu dinero disponible. También puedes pagarlos desde Inicio o desde Mi dinero → Gastos fijos. Nada se paga solo y un gasto fijo no se paga dos veces en el mismo mes.",
    "Dinero disponible" to "Es lo que tienes en tus cuentas menos lo apartado en metas. Debajo ves los gastos fijos pendientes y cuánto te quedaría al pagarlos. «Puedes gastar hoy» es lo disponible menos los fijos pendientes, dividido entre los días que faltan hasta tu próximo pago (configura cada cuánto te pagan en Perfil → Ajustes).",
    "Facturas" to "«Escanear factura» abre la cámara o te deja elegir una imagen o PDF. La app lee el total, el comercio y la fecha; tú confirmas. Queda registrado como gasto y la factura queda adjunta. Mira las facturas en Movimientos → Facturas.",
    "Límites por categoría" to "Opcional. En Mi dinero → Límites le pones un tope mensual a una categoría (por ejemplo Alimentación). La app te avisa al llegar al 75%, 90% y 100%, y mientras registras un gasto te muestra cuánto te queda de ese límite. No aparta ni reparte tu dinero.",
    "Mi dinero" to "Gastos fijos, Metas (ahorro con objetivo), Deudas (con pagos), Por cobrar (dinero que te deben) y Calendario con vencimientos y movimientos.",
    "Widget y accesos rápidos" to "Mantén pulsada la pantalla de inicio → Widgets → Finanzas. Tiene tres tamaños y muestra tu dinero disponible, fijos pendientes y próximo pago. Mantén pulsado el ícono de la app para registrar un gasto, un ingreso o escanear una factura directo.",
    "Análisis" to "Asistente (preguntas sobre tus datos), gráficos, cierre mensual, salud financiera, gastos hormiga, proyecciones, simulador de compras, retos y simulador de pago de deudas.",
    "Seguridad y respaldo" to "Activa un PIN en Perfil (con huella si tu teléfono la tiene) y elige cuánto tiempo puede estar la app en segundo plano antes de pedirlo. Crea respaldos (.json) y guárdalos fuera del teléfono. El respaldo no está cifrado.",
    "Importar un extracto" to "Perfil → Importar extracto (CSV). El archivo necesita columnas como Fecha, Descripción y Valor (o Débito/Crédito). La app omite movimientos repetidos y adivina la categoría; puedes corregirla después editando cada movimiento."
)

@Composable
fun ManualDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manual de uso") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                manual.forEach { (t, body) ->
                    Text(t, fontWeight = FontWeight.SemiBold)
                    Text(body, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }
    )
}
