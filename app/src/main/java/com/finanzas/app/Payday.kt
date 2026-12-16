package com.finanzas.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Calendar

/** Cada cuánto te pagan (MONTH, QUINCENAL, SEMANAL) y se usa para calcular el límite diario hasta el próximo pago. */
object Payday {
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var freqState by mutableStateOf("MONTH")
        private set

    fun load(c: Context) { freqState = freq(c) }
    fun freq(c: Context): String = prefs(c).getString("payfreq", "MONTH") ?: "MONTH"
    fun setFreq(c: Context, f: String) { prefs(c).edit().putString("payfreq", f).apply(); freqState = f }
    fun auto(c: Context): Boolean = prefs(c).getBoolean("autodist", false)
    fun setAuto(c: Context, on: Boolean) { prefs(c).edit().putBoolean("autodist", on).apply() }

    /** Días que quedan (contando hoy) del período de pago actual. */
    fun daysLeft(freq: String): Int {
        val now = Calendar.getInstance()
        val day = now.get(Calendar.DAY_OF_MONTH)
        val dim = now.getActualMaximum(Calendar.DAY_OF_MONTH)
        return when (freq) {
            "QUINCENAL" -> if (day <= 15) 16 - day else dim - day + 1
            "SEMANAL" -> 7 - ((now.get(Calendar.DAY_OF_WEEK) + 5) % 7)
            else -> dim - day + 1
        }.coerceAtLeast(1)
    }
}
