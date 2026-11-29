package core.data.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import core.data.database.entity.ExpenseRoomEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {

    @Query("SELECT * FROM expenses WHERE timestamp <= :endTimeOfMonth AND timestamp >= :startTimeOfMonth")
    fun getExpenseByTime(
        startTimeOfMonth: Long,
        endTimeOfMonth: Long
    ): Flow<List<ExpenseRoomEntity>>

    @Query(
        """
        SELECT id, categoryId, typeId, description, isIncome, cost, timestamp, content
        FROM (
            SELECT *, ROW_NUMBER() OVER (PARTITION BY description ORDER BY timestamp DESC) AS rn
            FROM expenses
            WHERE categoryId != 0
        )
        WHERE rn = 1
        ORDER BY timestamp DESC
        LIMIT :limit
        """
    )
    fun getRecentDistinctExpenses(limit: Int = 8): Flow<List<ExpenseRoomEntity>>

    @Query("SELECT * FROM expenses WHERE isIncome = 0")
    fun getAllNonIncomeFlow(): Flow<List<ExpenseRoomEntity>>

    @Query("SELECT * FROM expenses WHERE typeId = :typeId")
    fun getExpenseByTypeId(typeId: Long): Flow<List<ExpenseRoomEntity>>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    fun getExpenseById(id: String): Flow<ExpenseRoomEntity?>

    @Query("SELECT * FROM expenses")
    fun getAllFlow(): Flow<List<ExpenseRoomEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllOnce(): List<ExpenseRoomEntity>

    @Upsert
    suspend fun upsert(expense: ExpenseRoomEntity)

    @Upsert
    suspend fun upsertAll(expenses: List<ExpenseRoomEntity>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM expenses WHERE typeId = :typeId")
    suspend fun deleteByTypeId(typeId: Long)
}
