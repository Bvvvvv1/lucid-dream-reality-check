package com.dreamcheck.assistant.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationMotionTest {
    @Test
    fun bottomNavigationRequestsAnImmediateSnapToTheTargetPage() = runTest {
        val requestedPages = mutableListOf<Int>()
        val controller = NavigationJobController(this)

        controller.navigateTo(page = 3) { requestedPages += it }
        runCurrent()

        assertEquals(listOf(3), requestedPages)
    }

    @Test
    fun pagerPreloadsEveryOtherDestination() {
        assertEquals(3, NavigationMotion.preloadPageCount(pageCount = 4))
        assertEquals(0, NavigationMotion.preloadPageCount(pageCount = 1))
        assertEquals(0, NavigationMotion.preloadPageCount(pageCount = 0))
    }

    @Test
    fun aNewNavigationRequestCancelsThePreviousSnapRequest() = runTest {
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        val controller = NavigationJobController(this)

        controller.navigateTo(page = 1) {
            firstStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                firstCancelled.complete(Unit)
            }
        }
        runCurrent()
        assertTrue(firstStarted.isCompleted)

        controller.navigateTo(page = 2) { }
        runCurrent()

        assertTrue(firstCancelled.isCompleted)
    }
}
