package com.finanzas.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Límites mensuales opcionales por categoría de gasto. Solo avisan: no apartan ni reparten dinero. */
object Limits {
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var state by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    fun get(c: Context): Map<String, Long> {
        val raw = prefs(c).getString("limits", null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().associateWith { o.getLong(it) }.filterValues { it > 0 }
        } catch (e: Exception) { emptyMap() }
    }

    fun load(c: Context) { state = get(c) }

    fun set(c: Context, category: String, amount: Long) {
        val m = get(c).toMutableMap()
        if (amount > 0) m[category] = amount else m.remove(category)
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        prefs(c).edit().putString("limits", o.toString()).apply()
        state = m
    }
}
