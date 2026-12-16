package com.finanzas.app

import android.content.Context
import android.util.Log
import java.io.File

/** Guarda el detalle técnico de un cierre inesperado para mostrarlo al volver a abrir la app. */
object CrashLog {
    private fun file(c: Context) = File(c.filesDir, "crash.txt")

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { file(app).writeText(Log.getStackTraceString(e).take(6000)) } catch (_: Throwable) { }
            previous?.uncaughtException(t, e)
        }
    }

    fun read(ctx: Context): String? = file(ctx).takeIf { it.exists() }?.readText()

    fun clear(ctx: Context) { file(ctx).delete() }
}
