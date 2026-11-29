package core.domain.util

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class UUID {
    fun generateUUID(): String = Uuid.random().toString()

    fun generateUUIDInt(): Int = Uuid.random().toLongs { _, leastSignificantBits ->
        leastSignificantBits.toInt()
    }
}
