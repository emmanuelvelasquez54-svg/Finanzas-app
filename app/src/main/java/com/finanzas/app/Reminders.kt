package com.finanzas.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

object Reminders {
    private const val CHANNEL = "finanzas_recordatorios"
    private const val WORK = "finanzas_reminders"

    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun enabled(c: Context): Boolean = prefs(c).getBoolean("reminders", false)

    fun set(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("reminders", on).apply()
        val wm = WorkManager.getInstance(c)
        if (on) {
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build())
        } else {
            wm.cancelUniqueWork(WORK)
        }
    }


    fun notify(c: Context, text: String, id: Int = 1) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recordatorios", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, 10, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Finanzas")
            .setContentText(text.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(c).notify(id, n) } catch (e: SecurityException) { }
    }
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val dao = AppDb.get(applicationContext).dao()
        val lines = mutableListOf<String>()
        dao.allDebts().filter { it.remaining > 0 && daysUntil(it.dueDay) <= 3 }.forEach {
            val n = daysUntil(it.dueDay)
            lines += "${it.name}: cuota ${money(minOf(it.installment, it.remaining))} " + (if (n == 0) "vence hoy" else "vence en $n días")
        }
        val pend = pendingRecurrings(dao.allRecurrings())
        if (pend.isNotEmpty()) lines += "Tienes ${pend.size} pago(s) recurrente(s) por registrar."
        if (lines.isNotEmpty()) Reminders.notify(applicationContext, lines.joinToString("\n"))
        return Result.success()
    }
}
