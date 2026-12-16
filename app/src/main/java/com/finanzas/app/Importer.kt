package com.finanzas.app

import java.util.Calendar

/** Importa extractos bancarios en CSV (separador coma, punto y coma o tabulación). */
object Importer {
    data class Row(val date: Long, val desc: String, val amount: Long) // amount con signo: negativo = gasto
    data class Result(val rows: List<Row>, val invalid: Int, val error: String?)

    private fun split(line: String, d: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var quoted = false
        for (ch in line) {
            when {
                ch == '"' -> quoted = !quoted
                ch == d && !quoted -> { out += sb.toString().trim(); sb.clear() }
                else -> sb.append(ch)
            }
        }
        out += sb.toString().trim()
        return out
    }

    private fun norm(s: String) = s.lowercase().replace("á", "a").replace("é", "e").replace("í", "i").replace("ó", "o").replace("ú", "u")

    fun parseAmount(raw: String): Long? {
        var t = raw.trim()
        if (t.isEmpty()) return null
        val neg = t.startsWith("-") || t.startsWith("(") || t.endsWith("-")
        t = t.replace(Regex("[^0-9.,]"), "")
        if (t.isEmpty()) return null
        val last = maxOf(t.lastIndexOf('.'), t.lastIndexOf(','))
        val intPart = if (last >= 0 && t.length - last - 1 in 1..2) t.substring(0, last) else t
        val v = intPart.filter { it.isDigit() }.toLongOrNull() ?: return null
        return if (neg) -v else v
    }

    fun parseDate(s: String): Long? {
        val t = s.trim()
        val ymd = Regex("""(\d{4})[/-](\d{1,2})[/-](\d{1,2})""").find(t)
        val dmy = Regex("""(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})""").find(t)
        val y: Int
        val m: Int
        val d: Int
        if (ymd != null) {
            y = ymd.groupValues[1].toInt(); m = ymd.groupValues[2].toInt(); d = ymd.groupValues[3].toInt()
        } else if (dmy != null) {
            d = dmy.groupValues[1].toInt(); m = dmy.groupValues[2].toInt()
            y = dmy.groupValues[3].toInt().let { if (it < 100) it + 2000 else it }
        } else return null
        if (y !in 2000..2100 || m !in 1..12 || d !in 1..31) return null
        return Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis
    }

    fun parse(text: String): Result {
        val lines = text.replace("\uFEFF", "").lines().filter { it.isNotBlank() }
        if (lines.size < 2) return Result(emptyList(), 0, "El archivo está vacío o no tiene filas.")
        val delim = listOf(';', ',', '\t').maxByOrNull { d -> lines.first().count { it == d } } ?: ','

        var headerIdx = -1
        for (i in 0 until minOf(lines.size, 10)) {
            val cells = split(lines[i], delim).map { norm(it) }
            if (cells.any { it.contains("fecha") || it == "date" }) { headerIdx = i; break }
        }
        var dateC = -1; var descC = -1; var amtC = -1; var debC = -1; var credC = -1
        if (headerIdx >= 0) {
            split(lines[headerIdx], delim).map { norm(it) }.forEachIndexed { i, c ->
                when {
                    dateC < 0 && (c.contains("fecha") || c.contains("date")) -> dateC = i
                    descC < 0 && (c.contains("descrip") || c.contains("concepto") || c.contains("detalle") || c.contains("movimiento") || c.contains("referencia")) -> descC = i
                    debC < 0 && (c.contains("debito") || c.contains("retiro") || c.contains("cargo")) -> debC = i
                    credC < 0 && (c.contains("credito") || c.contains("abono") || c.contains("deposito")) -> credC = i
                    amtC < 0 && (c.contains("valor") || c.contains("monto") || c.contains("importe") || c.contains("amount")) -> amtC = i
                }
            }
        } else { dateC = 0; descC = 1; amtC = 2 }
        if (dateC < 0 || (amtC < 0 && debC < 0 && credC < 0))
            return Result(emptyList(), 0, "No pude identificar las columnas. El archivo debe tener encabezados como Fecha, Descripción y Valor.")

        val rows = mutableListOf<Row>()
        var invalid = 0
        for (i in (headerIdx + 1) until minOf(lines.size, headerIdx + 1 + 3000)) {
            val cells = split(lines[i], delim)
            val date = parseDate(cells.getOrNull(dateC) ?: "")
            val amount: Long? = if (amtC >= 0) parseAmount(cells.getOrNull(amtC) ?: "") else {
                val d = parseAmount(cells.getOrNull(debC) ?: "")?.let { -Math.abs(it) }
                val c = parseAmount(cells.getOrNull(credC) ?: "")
                if (d != null && d != 0L) d else c
            }
            if (date == null || amount == null || amount == 0L) { invalid++; continue }
            rows += Row(date, if (descC >= 0) (cells.getOrNull(descC) ?: "") else "", amount)
        }
        if (rows.isEmpty()) return Result(emptyList(), invalid, "No encontré movimientos válidos en el archivo.")
        return Result(rows, invalid, null)
    }
}
