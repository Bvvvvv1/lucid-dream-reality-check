package com.dreamcheck.assistant.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

object NavigationMotion {
    fun preloadPageCount(pageCount: Int): Int = (pageCount - 1).coerceAtLeast(0)
}

internal class NavigationJobController(
    private val scope: CoroutineScope,
) {
    private var activeJob: Job? = null

    fun navigateTo(
        page: Int,
        snapToPage: suspend (Int) -> Unit,
    ) {
        activeJob?.cancel()
        activeJob = scope.launch {
            snapToPage(page)
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
    }
}
