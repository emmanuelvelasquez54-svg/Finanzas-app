package com.finanzas.app

import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject

class Repo(val db: AppDb) {
    val dao = db.dao()

    suspend fun seedIfEmpty() {
        if (dao.accountCount() > 0) return
        db.withTransaction {
            dao.insertAccount(Account(name = "Efectivo", type = "EFECTIVO", initialBalance = 0))
            dao.insertPocket(Pocket(name = "Obligaciones", kind = "OBLIG"))
            dao.insertPocket(Pocket(name = "Alimentación", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Transporte", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Servicios públicos", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Salud", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Gastos personales", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Entretenimiento", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Otros", kind = "SPEND"))
            dao.insertPocket(Pocket(name = "Ahorro", kind = "SAVE"))
            dao.insertPocket(Pocket(name = "Fondo de emergencia", kind = "SAVE"))
        }
    }

    private suspend fun addTxInternal(type: String, amount: Long, category: String, accountId: Long, desc: String, debtId: Long? = null, attachment: String? = null, dateMillis: Long = System.currentTimeMillis()) {
        var pid: Long? = null
        if (type == "EXPENSE") {
            val p = dao.pocketByName(category)
            if (p != null) {
                pid = p.id
                dao.updatePocket(p.copy(balance = p.balance - amount))
            }
        }
        dao.insertTx(Tx(type = type, amount = amount, category = category.ifBlank { "Otros" },
            accountId = accountId, description = desc, dateMillis = dateMillis,
            pocketId = pid, debtId = debtId, attachment = attachment))
    }

    /** Registra el movimiento. Devuelve un aviso si el gasto hizo cruzar el 50, 75, 90 o 100% de un presupuesto. */
    suspend fun addTx(type: String, amount: Long, category: String, accountId: Long, desc: String, attachment: String? = null): String? {
        if (amount <= 0 || accountId == 0L) return null
        var alert: String? = null
        db.withTransaction {
            addTxInternal(type, amount, category, accountId, desc, null, attachment)
            if (type == "EXPENSE") {
                val p = dao.pocketByName(category.ifBlank { "Otros" })
                if (p != null && p.monthlyTarget > 0) {
                    val spent = dao.allTxs().filter { it.pocketId == p.id && it.type == "EXPENSE" && isThisMonth(it.dateMillis) }.sumOf { it.amount }
                    val before = (spent - amount) * 100 / p.monthlyTarget
                    val after = spent * 100 / p.monthlyTarget
                    val th = listOf(100, 90, 75, 50).firstOrNull { before < it && after >= it }
                    if (th != null) alert = if (th >= 100) "Presupuesto de ${p.name} agotado." else "Llegaste al $th% del presupuesto de ${p.name}."
                }
            }
        }
        return alert
    }

    suspend fun setPocketTarget(id: Long, target: Long) {
        dao.pocketById(id)?.let { dao.updatePocket(it.copy(monthlyTarget = target)) }
    }

    suspend fun deleteTx(t: Tx) = db.withTransaction {
        t.pocketId?.let { id -> dao.pocketById(id)?.let { dao.updatePocket(it.copy(balance = it.balance + t.amount)) } }
        t.debtId?.let { id -> dao.debtById(id)?.let { dao.updateDebt(it.copy(remaining = it.remaining + t.amount)) } }
        dao.deleteTx(t)
        // El archivo de la factura se conserva para poder deshacer; la pantalla lo borra al cerrar el aviso.
    }

    /** Deshacer una eliminación: vuelve a insertar el movimiento y reaplica su efecto en bolsillos y deudas. */
    suspend fun restoreTx(t: Tx) = db.withTransaction {
        t.pocketId?.let { id -> dao.pocketById(id)?.let { dao.updatePocket(it.copy(balance = it.balance - t.amount)) } }
        t.debtId?.let { id -> dao.debtById(id)?.let { dao.updateDebt(it.copy(remaining = maxOf(it.remaining - t.amount, 0L))) } }
        val keep = t.attachment?.takeIf { java.io.File(it).exists() }
        dao.insertTx(t.copy(attachment = keep))
    }

    suspend fun setAttachment(txId: Long, path: String?) {
        dao.txById(txId)?.let { dao.updateTx(it.copy(attachment = path)) }
    }

    suspend fun updateAccount(id: Long, name: String, initial: Long) {
        if (name.isBlank()) return
        dao.allAccounts().firstOrNull { it.id == id }?.let { dao.updateAccount(it.copy(name = name.trim(), initialBalance = initial)) }
    }

    /** Solo se elimina una cuenta sin movimientos ni recurrentes, y nunca la última. */
    suspend fun deleteAccount(a: Account): String {
        if (dao.allAccounts().size <= 1) return "Debes conservar al menos una cuenta."
        if (dao.txCountForAccount(a.id) > 0 || dao.recurringCountForAccount(a.id) > 0)
            return "Esa cuenta tiene movimientos o pagos recurrentes, así que no se puede eliminar. Puedes cambiarle el nombre."
        dao.deleteAccount(a)
        return "Cuenta eliminada."
    }

    /** Importa filas de un extracto. Devuelve (importadas, repetidas). */
    suspend fun importRows(accountId: Long, rows: List<Importer.Row>): Pair<Int, Int> = db.withTransaction {
        val day = 86_400_000L
        val seen = dao.allTxs().filter { it.accountId == accountId }
            .map { Triple(it.dateMillis / day, if (it.type == "EXPENSE") -it.amount else it.amount, it.description.lowercase().trim()) }
            .toMutableSet()
        var imported = 0
        var dups = 0
        for (r in rows) {
            val key = Triple(r.date / day, r.amount, r.desc.lowercase().trim())
            if (!seen.add(key)) { dups++; continue }
            val expense = r.amount < 0
            val cat = if (expense) Invoice.guessCategory(r.desc.lowercase()) else "Otros ingresos"
            addTxInternal(if (expense) "EXPENSE" else "INCOME", Math.abs(r.amount), cat, accountId, r.desc.take(60), null, null, r.date)
            imported++
        }
        Pair(imported, dups)
    }

    suspend fun addRecurring(name: String, type: String, amount: Long, category: String, accountId: Long, day: Int) {
        if (name.isBlank() || amount <= 0 || accountId == 0L) return
        dao.insertRecurring(Recurring(name = name.trim(), type = type, amount = amount,
            category = category.ifBlank { "Otros" }, accountId = accountId, dayOfMonth = day.coerceIn(1, 31)))
    }

    suspend fun editTx(old: Tx, type: String, amount: Long, category: String, accountId: Long, desc: String) {
        if (amount <= 0 || accountId == 0L || old.type == "TRANSFER" || old.debtId != null) return
        db.withTransaction {
            old.pocketId?.let { id -> dao.pocketById(id)?.let { dao.updatePocket(it.copy(balance = it.balance + old.amount)) } }
            dao.deleteTx(old)
            addTxInternal(type, amount, category, accountId, desc, null, old.attachment, old.dateMillis)
        }
    }

    suspend fun transfer(from: Long, to: Long, amount: Long) {
        if (amount <= 0 || from == to) return
        dao.insertTx(Tx(type = "TRANSFER", amount = amount, category = "Transferencia",
            accountId = from, toAccountId = to, dateMillis = System.currentTimeMillis()))
    }

    suspend fun addAccount(name: String, initial: Long) {
        if (name.isBlank()) return
        dao.insertAccount(Account(name = name.trim(), type = "CUENTA", initialBalance = initial))
    }

    suspend fun adjustPocket(id: Long, delta: Long) = db.withTransaction {
        dao.pocketById(id)?.let { dao.updatePocket(it.copy(balance = it.balance + delta)) }
    }

    suspend fun addPocket(name: String, kind: String, target: Long) {
        if (name.isBlank() || dao.pocketByName(name.trim()) != null) return
        dao.insertPocket(Pocket(name = name.trim(), kind = kind, monthlyTarget = target))
    }

    suspend fun addGoal(name: String, target: Long) {
        if (name.isBlank() || target <= 0) return
        dao.insertGoal(Goal(name = name.trim(), target = target))
    }

    suspend fun contribute(goalId: Long, delta: Long) = db.withTransaction {
        dao.goalById(goalId)?.let { dao.updateGoal(it.copy(saved = maxOf(it.saved + delta, 0L))) }
    }

    suspend fun addDebt(name: String, total: Long, installment: Long, dueDay: Int) {
        if (name.isBlank() || total <= 0) return
        dao.insertDebt(Debt(name = name.trim(), total = total, remaining = total,
            installment = installment, dueDay = dueDay.coerceIn(1, 31)))
    }

    suspend fun payDebt(debtId: Long, amount: Long, accountId: Long) = db.withTransaction {
        val d = dao.debtById(debtId) ?: return@withTransaction
        val pay = minOf(amount, d.remaining)
        if (pay <= 0 || accountId == 0L) return@withTransaction
        dao.updateDebt(d.copy(remaining = d.remaining - pay))
        addTxInternal("EXPENSE", pay, "Obligaciones", accountId, "Pago: ${d.name}", debtId)
    }

    suspend fun applyRecurring(r: Recurring) = db.withTransaction {
        addTxInternal(r.type, r.amount, r.category, r.accountId, r.name)
        dao.updateRecurring(r.copy(lastKey = currentYm()))
    }

    suspend fun skipRecurring(r: Recurring) = dao.updateRecurring(r.copy(lastKey = currentYm()))

    suspend fun addReceivable(person: String, concept: String, amount: Long) {
        if (person.isBlank() || amount <= 0) return
        dao.insertReceivable(Receivable(person = person.trim(), concept = concept.trim(), amount = amount))
    }

    suspend fun settleReceivable(rc: Receivable, accountId: Long) = db.withTransaction {
        if (accountId == 0L) return@withTransaction
        addTxInternal("INCOME", rc.amount, "Cobros", accountId, "Cobro: ${rc.person} ${rc.concept}".trim())
        dao.updateReceivable(rc.copy(settled = true))
    }

    suspend fun applyBudget(lines: List<BudgetLine>) = db.withTransaction {
        for (l in lines) {
            if (l.kind == "INFO") continue
            val p = dao.pocketByName(l.name)
            if (p != null) dao.updatePocket(p.copy(monthlyTarget = l.amount))
            else dao.insertPocket(Pocket(name = l.name, kind = l.kind, monthlyTarget = l.amount))
        }
    }

    suspend fun applyPlan(lines: List<PlanLine>) = db.withTransaction {
        for (l in lines) {
            if (l.amount <= 0) continue
            if (l.pocketName != null) {
                val p = dao.pocketByName(l.pocketName)
                if (p != null) dao.updatePocket(p.copy(balance = p.balance + l.amount))
                else dao.insertPocket(Pocket(name = l.pocketName,
                    kind = if (l.pocketName == "Obligaciones") "OBLIG" else "SPEND", balance = l.amount))
            } else if (l.goalId != null) {
                dao.goalById(l.goalId)?.let { dao.updateGoal(it.copy(saved = it.saved + l.amount)) }
            }
        }
    }

    // ---------- Respaldo ----------
    suspend fun exportJson(): String {
        val a = dao.allAccounts(); val t = dao.allTxs(); val p = dao.allPockets(); val d = dao.allDebts(); val g = dao.allGoals()
        val rc = dao.allRecurrings()
        val o = JSONObject()
        o.put("app", "Finanzas"); o.put("version", 1)
        o.put("accounts", JSONArray().also { arr -> a.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("type", it.type).put("initial", it.initialBalance)) } })
        o.put("txs", JSONArray().also { arr -> t.forEach { arr.put(JSONObject()
            .put("id", it.id).put("type", it.type).put("amount", it.amount).put("category", it.category)
            .put("account", it.accountId).put("to", it.toAccountId ?: JSONObject.NULL)
            .put("desc", it.description).put("date", it.dateMillis)
            .put("pocket", it.pocketId ?: JSONObject.NULL).put("debt", it.debtId ?: JSONObject.NULL)) } })
        o.put("pockets", JSONArray().also { arr -> p.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind).put("balance", it.balance).put("target", it.monthlyTarget)) } })
        o.put("debts", JSONArray().also { arr -> d.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("total", it.total).put("remaining", it.remaining).put("installment", it.installment).put("dueDay", it.dueDay)) } })
        o.put("goals", JSONArray().also { arr -> g.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("target", it.target).put("saved", it.saved)) } })
        o.put("recurrings", JSONArray().also { arr -> rc.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("type", it.type).put("amount", it.amount).put("category", it.category).put("account", it.accountId).put("day", it.dayOfMonth).put("lastKey", it.lastKey)) } })
        o.put("receivables", JSONArray().also { arr -> dao.allReceivables().forEach { arr.put(JSONObject().put("id", it.id).put("person", it.person).put("concept", it.concept).put("amount", it.amount).put("settled", it.settled)) } })
        return o.toString(2)
    }

    suspend fun restoreJson(s: String) {
        val o = JSONObject(s)
        require(o.optString("app") == "Finanzas" && o.optInt("version") == 1) { "Archivo de respaldo no válido" }
        val accounts = o.getJSONArray("accounts").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map { Account(it.getLong("id"), it.getString("name"), it.getString("type"), it.getLong("initial")) } }
        require(accounts.isNotEmpty()) { "El respaldo no tiene cuentas" }
        val txs = o.getJSONArray("txs").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map {
            Tx(it.getLong("id"), it.getString("type"), it.getLong("amount"), it.getString("category"), it.getLong("account"),
                if (it.isNull("to")) null else it.getLong("to"), it.getString("desc"), it.getLong("date"),
                if (it.isNull("pocket")) null else it.getLong("pocket"), if (it.isNull("debt")) null else it.getLong("debt")) } }
        val pockets = o.getJSONArray("pockets").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map { Pocket(it.getLong("id"), it.getString("name"), it.getString("kind"), it.getLong("balance"), it.getLong("target")) } }
        val debts = o.getJSONArray("debts").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map { Debt(it.getLong("id"), it.getString("name"), it.getLong("total"), it.getLong("remaining"), it.getLong("installment"), it.getInt("dueDay")) } }
        val goals = o.getJSONArray("goals").let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map { Goal(it.getLong("id"), it.getString("name"), it.getLong("target"), it.getLong("saved")) } }
        val recurrings = (o.optJSONArray("recurrings") ?: JSONArray()).let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map { Recurring(it.getLong("id"), it.getString("name"), it.getString("type"), it.getLong("amount"), it.getString("category"), it.getLong("account"), it.getInt("day"), it.getInt("lastKey")) } }
        val receivables = (o.optJSONArray("receivables") ?: JSONArray()).let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) }.map { Receivable(it.getLong("id"), it.getString("person"), it.getString("concept"), it.getLong("amount"), it.getBoolean("settled")) } }
        db.withTransaction {
            dao.clearRecurrings(); dao.clearReceivables(); dao.putRecurrings(recurrings); dao.putReceivables(receivables)
            dao.clearTxs(); dao.clearAccounts(); dao.clearPockets(); dao.clearDebts(); dao.clearGoals()
            dao.putAccounts(accounts); dao.putPockets(pockets); dao.putDebts(debts); dao.putGoals(goals); dao.putTxs(txs)
        }
    }

    suspend fun exportCsv(): String {
        val names = dao.allAccounts().associate { it.id to it.name }
        val sb = StringBuilder("fecha,tipo,categoria,descripcion,valor_cop,cuenta,cuenta_destino\n")
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
        fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        for (t in dao.allTxs()) {
            sb.append(fmt.format(java.util.Date(t.dateMillis))).append(',')
                .append(t.type).append(',').append(q(t.category)).append(',').append(q(t.description)).append(',')
                .append(t.amount).append(',').append(q(names[t.accountId] ?: "")).append(',')
                .append(q(t.toAccountId?.let { names[it] } ?: "")).append('\n')
        }
        return sb.toString()
    }
}
