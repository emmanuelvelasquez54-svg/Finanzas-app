package com.finanzas.app

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Report {
    fun build(txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>, offset: Int): ByteArray {
        val doc = PdfDocument()
        val normal = Paint().apply { textSize = 11f }
        val title = Paint().apply { textSize = 18f; isFakeBoldText = true }
        val head = Paint().apply { textSize = 13f; isFakeBoldText = true }
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create())
        var y = 50f

        fun line(t: String, p: Paint = normal, gap: Float = 17f) {
            if (y > 800f) {
                doc.finishPage(page)
                pageNo++
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create())
                y = 50f
            }
            page.canvas.drawText(if (t.length > 85) t.take(85) + "…" else t, 40f, y, p)
            y += gap
        }

        val cal = Calendar.getInstance().apply { add(Calendar.MONTH, -offset) }
        val month = SimpleDateFormat("MMMM yyyy", Locale("es", "CO")).format(cal.time)
        val c = closing(txs, pockets, offset)
        val monthTxs = txs.filter { inMonth(it.dateMillis, offset) }.sortedBy { it.dateMillis }
        val fmt = SimpleDateFormat("dd/MM", Locale("es", "CO"))

        line("Informe financiero — $month", title, 28f)
        line("Ingresos: ${money(c.income)}")
        line("Gastos: ${money(c.expense)}")
        line("Balance: ${money(c.income - c.expense)}", head, 24f)

        line("Gastos por categoría", head, 20f)
        val cats = monthTxs.filter { it.type == "EXPENSE" }.groupBy { it.category }
            .map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }
        if (cats.isEmpty()) line("Sin gastos.")
        cats.forEach { line("${it.first}: ${money(it.second)}") }
        y += 8f

        line("Presupuestos: ${c.budgetsOk} cumplidos, ${c.budgetsOver} excedidos", normal, 22f)
        line("Deudas pendientes: ${money(debts.sumOf { it.remaining })}", normal, 24f)

        line("Movimientos del mes", head, 20f)
        if (monthTxs.isEmpty()) line("Sin movimientos.")
        monthTxs.forEach {
            val sign = when (it.type) { "INCOME" -> "+"; "EXPENSE" -> "-"; else -> "" }
            line("${fmt.format(Date(it.dateMillis))}  ${it.category}  ${it.description}  $sign${money(it.amount)}")
        }
        y += 10f
        line("Generado por Finanzas el ${SimpleDateFormat("dd/MM/yyyy", Locale("es", "CO")).format(Date())}. Documento informativo.")

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }
}
