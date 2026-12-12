package com.finanzas.app

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

/** Todos los valores monetarios son pesos enteros (Long). Nunca Double. */
@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val initialBalance: Long
)

/** type: INCOME, EXPENSE o TRANSFER (las transferencias no cuentan como ingreso/gasto). */
@Entity(tableName = "transactions")
data class Tx(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val amount: Long,
    val category: String,
    val accountId: Long,
    val toAccountId: Long? = null,
    val description: String = "",
    val dateMillis: Long,
    val pocketId: Long? = null,
    val debtId: Long? = null,
    val attachment: String? = null
)

/** kind: OBLIG (obligaciones), SPEND (gasto) o SAVE (ahorro). balance = dinero reservado en el bolsillo. */
@Entity(tableName = "pockets")
data class Pocket(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    val balance: Long = 0,
    val monthlyTarget: Long = 0
)

@Entity(tableName = "debts")
data class Debt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val total: Long,
    val remaining: Long,
    val installment: Long,
    val dueDay: Int
)

@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Long,
    val saved: Long = 0
)

/** Gasto o ingreso que se repite cada mes. lastKey = año*100+mes del último registro/omisión. */
@Entity(tableName = "recurrings")
data class Recurring(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val amount: Long,
    val category: String,
    val accountId: Long,
    val dayOfMonth: Int,
    val lastKey: Int = 0
)

/** Dinero que otra persona te debe. No es ingreso hasta que se cobra. */
@Entity(tableName = "receivables")
data class Receivable(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val person: String,
    val concept: String,
    val amount: Long,
    val settled: Boolean = false
)

@Dao
interface FinDao {
    @Query("SELECT * FROM recurrings ORDER BY dayOfMonth, id") fun recurrings(): Flow<List<Recurring>>
    @Query("SELECT * FROM recurrings ORDER BY id") suspend fun allRecurrings(): List<Recurring>
    @Query("SELECT * FROM receivables ORDER BY id") fun receivables(): Flow<List<Receivable>>
    @Query("SELECT * FROM receivables ORDER BY id") suspend fun allReceivables(): List<Receivable>
    @Insert suspend fun insertRecurring(r: Recurring): Long
    @Insert suspend fun insertReceivable(r: Receivable): Long
    @Update suspend fun updateRecurring(r: Recurring)
    @Update suspend fun updateReceivable(r: Receivable)
    @Delete suspend fun deleteRecurring(r: Recurring)
    @Delete suspend fun deleteReceivable(r: Receivable)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putRecurrings(l: List<Recurring>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putReceivables(l: List<Receivable>)
    @Query("DELETE FROM recurrings") suspend fun clearRecurrings()
    @Query("DELETE FROM receivables") suspend fun clearReceivables()

    @Query("SELECT * FROM accounts ORDER BY id") fun accounts(): Flow<List<Account>>
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC") fun txs(): Flow<List<Tx>>
    @Query("SELECT * FROM pockets ORDER BY id") fun pockets(): Flow<List<Pocket>>
    @Query("SELECT * FROM debts ORDER BY id") fun debts(): Flow<List<Debt>>
    @Query("SELECT * FROM goals ORDER BY id") fun goals(): Flow<List<Goal>>

    @Query("SELECT * FROM accounts ORDER BY id") suspend fun allAccounts(): List<Account>
    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC") suspend fun allTxs(): List<Tx>
    @Query("SELECT * FROM pockets ORDER BY id") suspend fun allPockets(): List<Pocket>
    @Query("SELECT * FROM debts ORDER BY id") suspend fun allDebts(): List<Debt>
    @Query("SELECT * FROM goals ORDER BY id") suspend fun allGoals(): List<Goal>

    @Query("SELECT * FROM pockets WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun pocketByName(name: String): Pocket?
    @Query("SELECT * FROM pockets WHERE id = :id") suspend fun pocketById(id: Long): Pocket?
    @Query("SELECT * FROM debts WHERE id = :id") suspend fun debtById(id: Long): Debt?
    @Query("SELECT * FROM goals WHERE id = :id") suspend fun goalById(id: Long): Goal?
    @Query("SELECT COUNT(*) FROM accounts") suspend fun accountCount(): Int

    @Insert suspend fun insertAccount(a: Account): Long
    @Insert suspend fun insertTx(t: Tx): Long
    @Insert suspend fun insertPocket(p: Pocket): Long
    @Insert suspend fun insertDebt(d: Debt): Long
    @Insert suspend fun insertGoal(g: Goal): Long

    @Update suspend fun updateTx(t: Tx)
    @Update suspend fun updateAccount(a: Account)
    @Delete suspend fun deleteAccount(a: Account)
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun txById(id: Long): Tx?
    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :id OR toAccountId = :id") suspend fun txCountForAccount(id: Long): Int
    @Query("SELECT COUNT(*) FROM recurrings WHERE accountId = :id") suspend fun recurringCountForAccount(id: Long): Int
    @Update suspend fun updatePocket(p: Pocket)
    @Update suspend fun updateDebt(d: Debt)
    @Update suspend fun updateGoal(g: Goal)

    @Delete suspend fun deleteTx(t: Tx)
    @Delete suspend fun deletePocket(p: Pocket)
    @Delete suspend fun deleteDebt(d: Debt)
    @Delete suspend fun deleteGoal(g: Goal)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putAccounts(l: List<Account>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTxs(l: List<Tx>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putPockets(l: List<Pocket>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDebts(l: List<Debt>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGoals(l: List<Goal>)

    @Query("DELETE FROM accounts") suspend fun clearAccounts()
    @Query("DELETE FROM transactions") suspend fun clearTxs()
    @Query("DELETE FROM pockets") suspend fun clearPockets()
    @Query("DELETE FROM debts") suspend fun clearDebts()
    @Query("DELETE FROM goals") suspend fun clearGoals()
}

@Database(entities = [Account::class, Tx::class, Pocket::class, Debt::class, Goal::class, Recurring::class, Receivable::class], version = 5, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): FinDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "finanzas.db")
                // Etapa de desarrollo: al cambiar el esquema se recrea la base. Cambiar por migraciones reales antes de uso diario.
                .fallbackToDestructiveMigration()
                .build().also { inst = it }
        }
    }
}
