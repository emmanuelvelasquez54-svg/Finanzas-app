package com.finanzas.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/** Registro rápido abierto desde el widget o los accesos rápidos del ícono. */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = Repo(AppDb.get(this))
        val startType = intent.getStringExtra("type") ?: "EXPENSE"
        setContent {
            FinanzasTheme {
                val accounts by repo.dao.accounts().collectAsState(initial = emptyList())
                val txs by repo.dao.txs().collectAsState(initial = emptyList())
                val goals by repo.dao.goals().collectAsState(initial = emptyList())
                val recurrings by repo.dao.recurrings().collectAsState(initial = emptyList())
                var incomeSaved by remember { mutableStateOf<Long?>(null) }
                val s = summary(accounts, txs, goals, recurrings, Payday.daysLeft(Payday.freq(applicationContext)))
                val pending = recurrings.filter { it.type == "EXPENSE" && !isPaid(it) }.sortedBy { it.dayOfMonth }
                val saved = incomeSaved
                if (saved != null) {
                    PayFixedSheet(saved, pending, s.free,
                        onPay = { items ->
                            lifecycleScope.launch {
                                repo.payFixed(items)
                                FinanzasWidget.refreshAll(applicationContext)
                                Toast.makeText(applicationContext, "Gastos fijos pagados", Toast.LENGTH_SHORT).show()
                                finish()
                            }
                        },
                        onSkip = { finish() })
                } else if (accounts.isNotEmpty()) {
                    AddDialog(accounts, expenseCategories(txs, recurrings), incomeCategories(txs), startType,
                        hint = spendHints(s, Limits.get(applicationContext), txs), onDismiss = { finish() }) { type, amount, cat, acc, desc ->
                        lifecycleScope.launch {
                            repo.addTx(type, amount, cat, acc, desc)
                            if (type == "EXPENSE") limitAlert(Limits.get(applicationContext), txs, cat.trim().ifBlank { "Otros" }, amount)?.let { Toast.makeText(applicationContext, it, Toast.LENGTH_LONG).show() }
                            FinanzasWidget.refreshAll(applicationContext)
                            if (type == "INCOME" && pending.isNotEmpty()) {
                                incomeSaved = amount
                                return@launch
                            }
                            finish()
                        }
                    }
                }
            }
        }
    }
}
