package com.dreamcheck.assistant.domain

import kotlin.random.Random

class MessageSelector(
    private val random: Random = Random.Default,
) {
    fun select(lastMessageIndex: Int?): Int {
        val priorIndex = lastMessageIndex?.takeIf { it in ReminderMessages.all.indices }
            ?: return ReminderMessages.all.indices.random(random)
        val selection = random.nextInt(ReminderMessages.all.size - 1)

        return if (selection >= priorIndex) selection + 1 else selection
    }
}
