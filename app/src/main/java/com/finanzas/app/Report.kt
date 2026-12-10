package com.finanzas.app

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Report {
    data class Range(val start: Long, val end: Long, val label: String)

    private val loc = Locale("es", "CO")

    /** kind: WEEK, MONTH, QUARTER, SEMESTER o YEAR. offset 0 = período actual, 1 = anterior, etc. */
    fun range(kind: String, offset: Int): Range {
        val c = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val day = SimpleDateFormat("d MMM yyyy", loc)
        val start: Long
        val end: Long
        val label: String
        when (kind) {
            "WEEK" -> {
                c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                c.add(Calendar.DAY_OF_MONTH, -7 * offset)
                start = c.timeInMillis
                c.add(Calendar.DAY_OF_MONTH, 7)
                end = c.timeInMillis - 1
                label = "Semana del ${day.format(Date(start))} al ${day.format(Date(end))}"
            }
            "QUARTER", "SEMESTER" -> {
                val size = if (kind == "QUARTER") 3 else 6
                val first = c.get(Calendar.MONTH) / size * size
                c.set(Calendar.DAY_OF_MONTH, 1)
                c.set(Calendar.MONTH, first)
                c.add(Calendar.MONTH, -size * offset)
                start = c.timeInMillis
                val n = c.get(Calendar.MONTH) / size + 1
                val y = c.get(Calendar.YEAR)
                c.add(Calendar.MONTH, size)
                end = c.timeInMillis - 1
                label = (if (kind == "QUARTER") "Trimestre $n de $y" else "Semestre $n de $y")
            }
            "YEAR" -> {
                c.set(Calendar.DAY_OF_MONTH, 1); c.set(Calendar.MONTH, 0)
                c.add(Calendar.YEAR, -offset)
                start = c.timeInMillis
                val y = c.get(Calendar.YEAR)
                c.add(Calendar.YEAR, 1)
                end = c.timeInMillis - 1
                label = "Año $y"
            }
            else -> {
                c.set(Calendar.DAY_OF_MONTH, 1)
                c.add(Calendar.MONTH, -offset)
                start = c.timeInMillis
                label = SimpleDateFormat("MMMM yyyy", loc).format(c.time).replaceFirstChar { it.uppercase() }
                c.add(Calendar.MONTH, 1)
                end = c.timeInMillis - 1
            }
        }
        return Range(start, end, label)
    }

    fun build(txs: List<Tx>, pockets: List<Pocket>, debts: List<Debt>, kind: String, offset: Int): ByteArray {
        val r = range(kind, offset)
        val inRange = txs.filter { it.dateMillis in r.start..r.end }.sortedBy { it.dateMillis }
        val income = inRange.filter { it.type == "INCOME" }.sumOf { it.amount }
        val expenses = inRange.filter { it.type == "EXPENSE" }
        val expense = expenses.sumOf { it.amount }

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

        val fmt = SimpleDateFormat("dd/MM", loc)
        line("Informe financiero — ${r.label}", title, 28f)
        line("Ingresos: ${money(income)}")
        line("Gastos: ${money(expense)}")
        line("Balance: ${money(income - expense)}", head, 24f)

        line("Gastos por categoría", head, 20f)
        val cats = expenses.groupBy { it.category }.map { it.key to it.value.sumOf { x -> x.amount } }.sortedByDescending { it.second }
        if (cats.isEmpty()) line("Sin gastos.")
        cats.forEach {
            val pct = if (expense > 0) it.second * 100 / expense else 0
            line("${it.first}: ${money(it.second)} ($pct%)")
        }
        y += 8f

        if (kind == "MONTH") {
            val c = closing(txs, pockets, offset)
            line("Presupuestos: ${c.budgetsOk} cumplidos, ${c.budgetsOver} excedidos", normal, 22f)
        }
        line("Deudas pendientes hoy: ${money(debts.sumOf { it.remaining })}", normal, 24f)

        line("Movimientos del período", head, 20f)
        if (inRange.isEmpty()) line("Sin movimientos.")
        inRange.forEach {
            val sign = when (it.type) { "INCOME" -> "+"; "EXPENSE" -> "-"; else -> "" }
            line("${fmt.format(Date(it.dateMillis))}  ${it.category}  ${it.description}  $sign${money(it.amount)}")
        }
        y += 10f
        line("Generado por Finanzas el ${SimpleDateFormat("dd/MM/yyyy", loc).format(Date())}. Documento informativo.")

        doc.finishPage(page)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }
}
