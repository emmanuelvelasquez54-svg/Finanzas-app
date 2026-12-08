package com.finanzas.app

import java.util.Calendar

data class Parsed(val amount: Long, val merchant: String, val category: String, val dateMillis: Long?)

/** Lectura aproximada del texto de una factura. El usuario siempre confirma o corrige antes de guardar. */
object Invoice {
    private val numRe = Regex("""\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+(?:[.,]\d{1,2})?""")
    private val keyRe = Regex("(?i)(total a pagar|valor a pagar|neto a pagar|a pagar|total|importe)")
    private val noRe = Regex("(?i)(subtotal|sub total|iva|impuesto|propina|descuento|cambio|efectivo)")

    fun empty() = Parsed(0L, "", "", null)

    private fun parseAmount(tok: String): Long? {
        val t = tok.replace(Regex("[^0-9.,]"), "")
        if (t.isEmpty()) return null
        val last = maxOf(t.lastIndexOf('.'), t.lastIndexOf(','))
        val intPart = if (last >= 0 && t.length - last - 1 in 1..2) t.substring(0, last) else t
        return intPart.filter { it.isDigit() }.toLongOrNull()
    }

    private fun nums(line: String): List<Long> =
        numRe.findAll(line).mapNotNull { parseAmount(it.value) }.filter { it in 500L..50_000_000L }.toList()

    private fun guessCategory(lower: String): String = when {
        Regex("restaurante|cafe|café|panader|supermercado|exito|éxito|olimpica|olímpica|tienda|carulla|jumbo|d1|ara |pizza|burger|comida|almuerzo").containsMatchIn(lower) -> "Alimentación"
        Regex("gasolina|terpel|primax|texaco|biomax|taxi|uber|didi|peaje|parqueadero|transmilenio").containsMatchIn(lower) -> "Transporte"
        Regex("droguer|farmacia|clinica|clínica|medic|cruz verde|eps|laboratorio").containsMatchIn(lower) -> "Salud"
        Regex("claro|movistar|tigo|wom|energia|energía|acueducto|gas natural|epm|enel|internet|vanti").containsMatchIn(lower) -> "Servicios públicos"
        Regex("cine|netflix|spotify|teatro|concierto|bar |discoteca").containsMatchIn(lower) -> "Entretenimiento"
        else -> "Otros"
    }

    private fun findDate(raw: String): Long? {
        val dmy = Regex("""(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})""").find(raw)
        val ymd = Regex("""(\d{4})[/-](\d{1,2})[/-](\d{1,2})""").find(raw)
        var y = 0; var m = 0; var d = 0
        if (ymd != null) { y = ymd.groupValues[1].toInt(); m = ymd.groupValues[2].toInt(); d = ymd.groupValues[3].toInt() }
        else if (dmy != null) {
            d = dmy.groupValues[1].toInt(); m = dmy.groupValues[2].toInt(); y = dmy.groupValues[3].toInt()
            if (y < 100) y += 2000
        } else return null
        if (y !in 2000..2100 || m !in 1..12 || d !in 1..31) return null
        return Calendar.getInstance().apply { clear(); set(y, m - 1, d, 12, 0) }.timeInMillis
    }

    fun parse(raw: String): Parsed {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var amount = 0L
        var found = false
        for (i in lines.indices) {
            val l = lines[i]
            if (keyRe.containsMatchIn(l) && !noRe.containsMatchIn(l)) {
                var n = nums(l)
                if (n.isEmpty() && i + 1 < lines.size) n = nums(lines[i + 1])
                if (n.isNotEmpty()) { amount = maxOf(amount, n.max()); found = true }
            }
        }
        if (!found) amount = lines.flatMap { nums(it) }.maxOrNull() ?: 0L
        val merchant = lines.firstOrNull { l -> l.count { it.isLetter() } >= 4 }?.take(40) ?: ""
        return Parsed(amount, merchant, guessCategory(raw.lowercase()), findDate(raw))
    }
}
