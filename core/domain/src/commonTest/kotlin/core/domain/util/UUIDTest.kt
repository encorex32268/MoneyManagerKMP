package core.domain.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class UUIDTest {

    @Test
    fun generateUUID_returnsDistinctValidUuidStringsOnSameInstance() {
        val generator = UUID()
        val first = generator.generateUUID()
        val second = generator.generateUUID()

        assertNotEquals(first, second)
        assertEquals(36, first.length)
        assertEquals(36, second.length)
        assertEquals(listOf(8, 4, 4, 4, 12), first.split("-").map { it.length })
    }
}
