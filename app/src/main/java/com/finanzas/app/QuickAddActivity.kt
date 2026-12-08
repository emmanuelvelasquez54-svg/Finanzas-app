package com.finanzas.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/** Registro rápido abierto desde el widget. */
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
                if (accounts.isNotEmpty()) {
                    val s = summary(accounts, txs, pockets, goals)
                    AddDialog(accounts, pockets, startType, hint = spendHints(s, pockets, txs), onDismiss = { finish() }) { type, amount, cat, acc, desc ->
                        lifecycleScope.launch {
                            val msg = repo.addTx(type, amount, cat, acc, desc)
                            FinanzasWidget.refreshAll(applicationContext)
                            if (msg != null) android.widget.Toast.makeText(applicationContext, msg, android.widget.Toast.LENGTH_LONG).show()
                            Reminders.budgetAlerts(applicationContext)
                            finish()
                        }
                    }
                }
            }
        }
    }
}
