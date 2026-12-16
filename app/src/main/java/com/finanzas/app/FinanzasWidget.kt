package com.finanzas.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.runBlocking

/** Widget adaptable: dinero disponible, gastos fijos pendientes, próximo pago y gastos del mes por categoría. */
class FinanzasWidget : AppWidgetProvider() {

    private data class Cat(val name: String, val spent: Long, val target: Long)

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        Thread {
            try {
                val dao = AppDb.get(context).dao()
                val txs = runBlocking { dao.allTxs() }
                val goals = runBlocking { dao.allGoals() }
                val recs = runBlocking { dao.allRecurrings() }
                val debts = runBlocking { dao.allDebts() }
                val s = runBlocking { summary(dao.allAccounts(), txs, goals, recs, Payday.daysLeft(Payday.freq(context))) }
                val fs = fixedStat(recs)
                val next = nextDue(debts, recs)
                val today = txs.filter { it.type == "EXPENSE" && isToday(it.dateMillis) }.sumOf { it.amount }
                val totalExp = monthSum(txs, "EXPENSE").coerceAtLeast(1L)
                val cats = categoryTotals(txs, "EXPENSE").take(3).map { Cat(it.first, it.second, totalExp) }
                for (id in ids) mgr.updateAppWidget(id, views(context, s, fs, cats, today, next))
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun views(ctx: Context, s: Summary, fs: FixedStat, cats: List<Cat>, today: Long, next: NextDue?): RemoteViews {
        val medium = build(ctx, R.layout.widget_finanzas, s, fs, cats, today, next)
        if (Build.VERSION.SDK_INT < 31) return medium
        val small = build(ctx, R.layout.widget_small, s, fs, cats, today, next)
        val large = build(ctx, R.layout.widget_large, s, fs, cats, today, next)
        return RemoteViews(mapOf(SizeF(110f, 110f) to small, SizeF(250f, 180f) to medium, SizeF(250f, 260f) to large))
    }

    private fun build(ctx: Context, layout: Int, s: Summary, fs: FixedStat, cats: List<Cat>, today: Long, next: NextDue?): RemoteViews {
        val v = RemoteViews(ctx.packageName, layout)
        val fixedPct = if (fs.total > 0) (fs.paid * 100 / fs.total).toInt().coerceIn(0, 100) else 0
        v.setTextViewText(R.id.widget_title, "Dinero disponible")
        v.setTextViewText(R.id.widget_available, money(s.free))
        v.setTextViewText(R.id.widget_daily, "Hoy puedes gastar " + money(s.daily) + " · Semana " + money(s.weekly))
        v.setTextViewText(R.id.widget_info, "Fijos pendientes " + money(s.pendingFixed) + " · Cuentas " + money(s.total))
        v.setTextViewText(R.id.widget_next, if (next != null) "Próximo pago: ${next.name} ${money(next.amount)} ${dueText(next)}" else "Sin pagos próximos")
        v.setTextViewText(R.id.widget_days, "${s.daysLeft} días")
        v.setProgressBar(R.id.widget_progress, 100, fixedPct, false)
        v.setTextViewText(R.id.widget_budget, "Hoy gastaste ${money(today)} · Fijos pagados ${fs.paidCount} de ${fs.count}")

        val rows = intArrayOf(R.id.cat1_row, R.id.cat2_row, R.id.cat3_row)
        val names = intArrayOf(R.id.cat1_name, R.id.cat2_name, R.id.cat3_name)
        val vals = intArrayOf(R.id.cat1_val, R.id.cat2_val, R.id.cat3_val)
        val bars = intArrayOf(R.id.cat1_bar, R.id.cat2_bar, R.id.cat3_bar)
        for (i in 0..2) {
            if (i < cats.size) {
                val c = cats[i]
                val p = (c.spent * 100 / c.target).toInt().coerceIn(0, 100)
                v.setViewVisibility(rows[i], View.VISIBLE)
                v.setTextViewText(names[i], c.name)
                v.setTextViewText(vals[i], "${money(c.spent)} · $p%")
                v.setProgressBar(bars[i], 100, p, false)
            } else v.setViewVisibility(rows[i], View.GONE)
        }

        val open = PendingIntent.getActivity(ctx, 3, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        v.setOnClickPendingIntent(R.id.widget_root, open)
        v.setOnClickPendingIntent(R.id.widget_btn_expense, quick(ctx, "EXPENSE", 1))
        v.setOnClickPendingIntent(R.id.widget_btn_income, quick(ctx, "INCOME", 2))
        v.setOnClickPendingIntent(R.id.widget_btn_scan, PendingIntent.getActivity(ctx, 4,
            Intent(ctx, ScanActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return v
    }

    private fun quick(ctx: Context, type: String, code: Int): PendingIntent =
        PendingIntent.getActivity(ctx, code,
            Intent(ctx, QuickAddActivity::class.java).putExtra("type", type),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    companion object {
        fun refreshAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, FinanzasWidget::class.java))
            if (ids.isEmpty()) return
            ctx.sendBroadcast(
                Intent(ctx, FinanzasWidget::class.java)
                    .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            )
        }
    }
}
