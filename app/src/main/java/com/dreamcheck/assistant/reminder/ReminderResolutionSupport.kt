package com.dreamcheck.assistant.reminder

import com.dreamcheck.assistant.domain.ReminderMessages
import com.dreamcheck.assistant.domain.Resolution

object MessageIndexSafety {
    fun validIndex(candidate: Int, lastMessageIndex: Int?, size: Int = ReminderMessages.all.size): Int {
        require(size > 0)
        val last = lastMessageIndex?.takeIf { it in 0 until size }
        if (candidate in 0 until size && candidate != last) return candidate
        return if (last == 0 && size > 1) 1 else 0
    }
}

enum class ResolutionSource(val resolution: Resolution) {
    BUTTON(Resolution.BUTTON),
    SWIPE(Resolution.SWIPE),
    NOTIFICATION_ACTION(Resolution.BUTTON),
    NOTIFICATION_DELETE(Resolution.SWIPE),
}
