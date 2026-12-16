package com.finanzas.app

import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Genera un .xlsx mínimo (sin librerías) con todos los movimientos. */
object Xlsx {
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun str(ref: String, v: String) = "<c r=\"$ref\" t=\"inlineStr\"><is><t>${esc(v)}</t></is></c>"
    private fun num(ref: String, v: Long) = "<c r=\"$ref\"><v>$v</v></c>"

    fun build(txs: List<Tx>, accounts: List<Account>): ByteArray {
        val names = accounts.associate { it.id to it.name }
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val cols = listOf("A", "B", "C", "D", "E", "F", "G")
        val sb = StringBuilder()
        sb.append("<row r=\"1\">")
        listOf("Fecha", "Tipo", "Categoría", "Descripción", "Valor (COP)", "Cuenta", "Cuenta destino").forEachIndexed { i, h -> sb.append(str("${cols[i]}1", h)) }
        sb.append("</row>")
        txs.forEachIndexed { idx, t ->
            val r = idx + 2
            val tipo = when (t.type) { "INCOME" -> "Ingreso"; "EXPENSE" -> "Gasto"; else -> "Transferencia" }
            sb.append("<row r=\"$r\">")
                .append(str("A$r", fmt.format(Date(t.dateMillis))))
                .append(str("B$r", tipo))
                .append(str("C$r", t.category))
                .append(str("D$r", t.description))
                .append(num("E$r", t.amount))
                .append(str("F$r", names[t.accountId] ?: ""))
                .append(str("G$r", t.toAccountId?.let { names[it] } ?: ""))
                .append("</row>")
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun add(name: String, content: String) { z.putNextEntry(ZipEntry(name)); z.write(content.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            val head = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
            add("[Content_Types].xml", head + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>")
            add("_rels/.rels", head + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")
            add("xl/workbook.xml", head + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"Movimientos\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>")
            add("xl/_rels/workbook.xml.rels", head + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/></Relationships>")
            add("xl/worksheets/sheet1.xml", head + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>$sb</sheetData></worksheet>")
        }
        return out.toByteArray()
    }
}
