package core.data.database

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import core.domain.DatabaseTransactionRunner

class RoomTransactionRunner(
    private val database: MoneyManagerDatabase,
) : DatabaseTransactionRunner {
    override suspend fun <T> runInTransaction(block: suspend () -> T): T {
        return database.useWriterConnection { transactor ->
            transactor.immediateTransaction {
                block()
            }
        }
    }
}
