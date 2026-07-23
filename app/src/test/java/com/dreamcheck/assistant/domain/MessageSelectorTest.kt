package com.dreamcheck.assistant.domain

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSelectorTest {
    @Test
    fun `approved messages contain exactly 50 unique title and body pairs`() {
        assertEquals(50, ReminderMessages.all.size)
        assertEquals(50, ReminderMessages.all.toSet().size)
        assertTrue(ReminderMessages.all.all { it.title.isNotBlank() && it.body.isNotBlank() })
        assertEquals("刚醒先别急", ReminderMessages.all.first().title)
        assertEquals(
            "你刚从床上醒来吗？先捏住鼻子轻轻吸气；仍能呼吸就继续检查环境。",
            ReminderMessages.all.first().body,
        )
        assertEquals("做最后一次复核", ReminderMessages.all.last().title)
        assertEquals(
            "即使前面都正常，也捏住鼻子轻轻吸气，给结论最后一次复核。",
            ReminderMessages.all.last().body,
        )
    }

    @Test
    fun `selection is always a valid message index`() {
        val selector = MessageSelector(Random(1))

        repeat(100) {
            assertTrue(selector.select(lastMessageIndex = null) in ReminderMessages.all.indices)
        }
    }

    @Test
    fun `selection never repeats a valid immediate prior index`() {
        val selector = MessageSelector(Random(2))

        ReminderMessages.all.indices.forEach { previousIndex ->
            repeat(10) {
                assertFalse(selector.select(previousIndex) == previousIndex)
            }
        }
    }

    @Test
    fun `invalid stored prior index is safely ignored`() {
        val selector = MessageSelector(Random(3))

        assertTrue(selector.select(lastMessageIndex = -1) in ReminderMessages.all.indices)
        assertTrue(selector.select(lastMessageIndex = ReminderMessages.all.size) in ReminderMessages.all.indices)
    }
}
