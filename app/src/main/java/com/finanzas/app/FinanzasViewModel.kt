package com.finanzas.app

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FinanzasViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(AppDb.get(app))
    private val dao = repo.dao

    val accounts = dao.accounts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val txs = dao.txs().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val pockets = dao.pockets().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val debts = dao.debts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val goals = dao.goals().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val recurrings = dao.recurrings().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val receivables = dao.receivables().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init { viewModelScope.launch { repo.seedIfEmpty() } }

    private fun run(block: suspend Repo.() -> Unit) {
        viewModelScope.launch {
            repo.block()
            FinanzasWidget.refreshAll(getApplication())
        }
    }

    fun addTx(type: String, amount: Long, category: String, accountId: Long, desc: String) {
        viewModelScope.launch {
            repo.addTx(type, amount, category, accountId, desc)
            FinanzasWidget.refreshAll(getApplication())
            Reminders.budgetAlerts(getApplication())
        }
    }
    fun editTx(old: Tx, type: String, amount: Long, category: String, accountId: Long, desc: String) {
        viewModelScope.launch {
            repo.editTx(old, type, amount, category, accountId, desc)
            FinanzasWidget.refreshAll(getApplication())
            Reminders.budgetAlerts(getApplication())
        }
    }
    fun deleteTx(t: Tx) = run { deleteTx(t) }
    fun restoreTx(t: Tx) = run { restoreTx(t) }
    fun purgeFile(t: Tx) { t.attachment?.let { try { java.io.File(it).delete() } catch (_: Exception) { } } }
    fun updateAccount(id: Long, name: String, initial: Long) = run { updateAccount(id, name, initial) }
    suspend fun deleteAccount(a: Account): String = repo.deleteAccount(a)

    suspend fun importCsv(uri: Uri, accountId: Long): String = withContext(Dispatchers.IO) {
        try {
            if (accountId == 0L) return@withContext "Elige una cuenta."
            val bytes = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes() }
            var text = String(bytes, Charsets.UTF_8)
            if (text.contains('\uFFFD')) text = String(bytes, Charsets.ISO_8859_1)
            val res = Importer.parse(text)
            if (res.error != null) return@withContext res.error
            val (ok, dups) = repo.importRows(accountId, res.rows)
            FinanzasWidget.refreshAll(getApplication())
            "Importados $ok movimientos" + (if (dups > 0) ", $dups repetidos omitidos" else "") + (if (res.invalid > 0) ", ${res.invalid} filas no válidas" else "") + "."
        } catch (e: Exception) { "No se pudo importar: ${e.message ?: e.javaClass.simpleName}" }
    }
    fun setPocketTarget(id: Long, target: Long) = run { setPocketTarget(id, target) }
    fun transfer(from: Long, to: Long, amount: Long) = run { transfer(from, to, amount) }
    fun addAccount(name: String, initial: Long) = run { addAccount(name, initial) }
    fun adjustPocket(id: Long, delta: Long) = run { adjustPocket(id, delta) }
    fun addPocket(name: String, kind: String, target: Long) = run { addPocket(name, kind, target) }
    fun deletePocket(p: Pocket) = run { dao.deletePocket(p) }
    fun addGoal(name: String, target: Long) = run { addGoal(name, target) }
    fun contribute(id: Long, delta: Long) = run { contribute(id, delta) }
    fun deleteGoal(g: Goal) = run { dao.deleteGoal(g) }
    fun addDebt(name: String, total: Long, installment: Long, dueDay: Int) = run { addDebt(name, total, installment, dueDay) }
    fun payDebt(id: Long, amount: Long, accountId: Long) = run { payDebt(id, amount, accountId) }
    fun deleteDebt(d: Debt) = run { dao.deleteDebt(d) }
    fun applyPlan(lines: List<PlanLine>) = run { applyPlan(lines) }
    fun applyBudget(lines: List<BudgetLine>) = run { applyBudget(lines) }
    fun addRecurring(name: String, type: String, amount: Long, category: String, accountId: Long, day: Int) = run { addRecurring(name, type, amount, category, accountId, day) }
    fun applyRecurring(r: Recurring) = run { applyRecurring(r) }
    fun skipRecurring(r: Recurring) = run { skipRecurring(r) }
    fun deleteRecurring(r: Recurring) = run { dao.deleteRecurring(r) }
    fun addReceivable(person: String, concept: String, amount: Long) = run { addReceivable(person, concept, amount) }
    fun settleReceivable(rc: Receivable, accountId: Long) = run { settleReceivable(rc, accountId) }
    fun deleteReceivable(rc: Receivable) = run { dao.deleteReceivable(rc) }

    suspend fun writeXlsx(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val bytes = Xlsx.build(dao.allTxs(), dao.allAccounts())
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
            "Excel guardado"
        } catch (e: Exception) { "Error: ${e.message}" }
    }

    suspend fun writePdf(uri: Uri, kind: String, offset: Int): String = withContext(Dispatchers.IO) {
        try {
            val bytes = Report.build(dao.allTxs(), dao.allPockets(), dao.allDebts(), kind, offset)
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
            "Informe PDF guardado"
        } catch (e: Exception) { "Error: ${e.message}" }
    }

    private suspend fun write(uri: Uri, text: String, ok: String): String = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) }
            ok
        } catch (e: Exception) { "Error: ${e.message}" }
    }

    suspend fun writeBackup(uri: Uri): String = withContext(Dispatchers.IO) { write(uri, repo.exportJson(), "Respaldo guardado") }
    suspend fun writeCsv(uri: Uri): String = withContext(Dispatchers.IO) { write(uri, repo.exportCsv(), "CSV exportado") }

    suspend fun restore(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val text = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
            repo.restoreJson(text)
            FinanzasWidget.refreshAll(getApplication())
            "Datos restaurados"
        } catch (e: Exception) { "No se pudo restaurar: ${e.message}" }
    }
}
