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
                val pockets by repo.dao.pockets().collectAsState(initial = emptyList())
                val txs by repo.dao.txs().collectAsState(initial = emptyList())
                val goals by repo.dao.goals().collectAsState(initial = emptyList())
                var distIncome by remember { mutableStateOf<Long?>(null) }
                val pending = distIncome
                if (pending != null) {
                    AllocateSheet("Reparte tu ingreso", pending, pockets, goals, Payday.freq(applicationContext),
                        onApply = { lines ->
                            lifecycleScope.launch {
                                repo.applyPlan(lines)
                                FinanzasWidget.refreshAll(applicationContext)
                                Toast.makeText(applicationContext, "Dinero repartido", Toast.LENGTH_SHORT).show()
                                finish()
                            }
                        },
                        onSkip = { finish() })
                } else if (accounts.isNotEmpty()) {
                    val s = summary(accounts, txs, pockets, goals, Payday.daysLeft(Payday.freq(applicationContext)))
                    AddDialog(accounts, pockets, startType, hint = spendHints(s, pockets, txs), onDismiss = { finish() }) { type, amount, cat, acc, desc ->
                        lifecycleScope.launch {
                            val msg = repo.addTx(type, amount, cat, acc, desc)
                            if (msg != null) Toast.makeText(applicationContext, msg, Toast.LENGTH_LONG).show()
                            FinanzasWidget.refreshAll(applicationContext)
                            if (type == "INCOME" && (pockets.isNotEmpty() || goals.isNotEmpty())) {
                                distIncome = amount
                                return@launch
                            }
                            Reminders.budgetAlerts(applicationContext)
                            finish()
                        }
                    }
                }
            }
        }
    }
}
