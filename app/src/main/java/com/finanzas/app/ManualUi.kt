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
    "Primeros pasos" to "1) En Perfil crea tus cuentas (efectivo, Nequi, banco) con su saldo inicial.\n2) En Mi plan → Presupuesto escribe tu ingreso mensual y pulsa «Calcular por mí», o «Armarlo yo». Ajusta y aplica.\n3) Registra ingresos y gastos con el botón + o desde el widget.",
    "Registrar movimientos" to "Toca + (o «− Gasto» / «+ Ingreso» en Inicio). Pon el valor con el teclado, elige categoría y cuenta, y guarda. Mientras escribes verás cuánto te queda del presupuesto. Toca un movimiento en Movimientos para editarlo, duplicarlo o eliminarlo; si lo eliminas, puedes deshacerlo al instante.",
    "Facturas" to "«Escanear factura» abre la cámara o te deja elegir una imagen o PDF. La app lee el total, el comercio y la fecha; tú confirmas. Queda registrado como gasto y la factura queda adjunta. También puedes adjuntar una factura a un movimiento que ya existe desde su detalle.",
    "Mi plan" to "Presupuesto: define cuánto gastar por categoría. Plan: reparte el dinero libre entre obligaciones, bolsillos y metas. Bolsillos: dinero apartado por categoría. Metas: ahorro con objetivo. Deudas, Recurrentes (arriendo, suscripciones) y Por cobrar completan el cuadro.",
    "¿Cuánto puedo gastar?" to "Inicio muestra tu límite diario y semanal: es tu dinero libre más lo que queda en tus bolsillos de gasto, dividido entre los días que faltan del mes. No incluye obligaciones ni ahorro apartados.",
    "Widget y accesos rápidos" to "Mantén pulsada la pantalla de inicio → Widgets → Finanzas. Tiene tres tamaños. Mantén pulsado el ícono de la app para registrar un gasto, un ingreso o escanear una factura directo.",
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
