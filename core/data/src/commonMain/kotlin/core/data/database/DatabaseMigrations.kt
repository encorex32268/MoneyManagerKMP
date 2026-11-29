package core.data.database

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            DELETE FROM spending_limits
            WHERE rowid NOT IN (
                SELECT MAX(rowid)
                FROM spending_limits
                GROUP BY year, month
            )
            """.trimIndent()
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_timestamp` ON `expenses` (`timestamp`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_categoryId_timestamp` ON `expenses` (`categoryId`, `timestamp`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_typeId` ON `expenses` (`typeId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_types_order` ON `types` (`order`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_types_typeIdTimestamp` ON `types` (`typeIdTimestamp`)")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_spending_limits_year_month` ON `spending_limits` (`year`, `month`)")
    }
}
