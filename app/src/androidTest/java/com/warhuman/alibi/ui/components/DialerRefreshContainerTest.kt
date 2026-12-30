package com.warhuman.alibi.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.warhuman.alibi.ui.theme.AlibiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DialerRefreshContainerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun rememberMinimumHold_keepsValueTrueForMinimumDuration() {
        var active by mutableStateOf(true)
        var displayed = false
        var nowMs = 0L

        composeTestRule.setContent {
            displayed = rememberMinimumHold(
                active = active,
                minDurationMs = 500L,
                clockMs = { nowMs }
            )
        }

        composeTestRule.runOnIdle { assertTrue(displayed) }
        active = false
        nowMs += 200L
        composeTestRule.mainClock.advanceTimeBy(200L)
        composeTestRule.waitForIdle()
        assertTrue(displayed)

        nowMs += 400L
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.waitForIdle()
        assertFalse(displayed)
    }

    @Test
    fun dialerRefreshContainer_cancelledPartialPullResetsBeforeProgrammaticRefresh() {
        var isRefreshing by mutableStateOf(false)
        var refreshCount by mutableIntStateOf(0)

        composeTestRule.setContent {
            AlibiTheme {
                DialerRefreshContainer(
                    isRefreshing = isRefreshing,
                    onRefresh = { refreshCount++ },
                    refreshingLabel = "Refreshing...",
                    doneLabel = "Refresh done"
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                Text("Item 1")
                            }
                        }
                    }
                }
            }
        }

        // Perform a short pull that does not cross the refresh threshold and release.
        composeTestRule.onNodeWithText("Item 1").performTouchInput {
            swipeDown(startY = 100f, endY = 150f, durationMillis = 150L)
        }
        composeTestRule.waitForIdle()
        assertEquals(0, refreshCount)

        // Programmatic refresh must still start and complete cleanly.
        composeTestRule.runOnIdle { isRefreshing = true }
        composeTestRule.waitUntil(timeoutMillis = 1_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refreshing...").assertIsDisplayed()
            }.isSuccess
        }

        composeTestRule.runOnIdle { isRefreshing = false }
        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertIsDisplayed()
            }.isSuccess
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertDoesNotExist()
            }.isSuccess
        }
    }

    @Test
    fun dialerRefreshContainer_completesFullCycleAndReEnablesPull() {
        var isRefreshing by mutableStateOf(false)
        var refreshCount by mutableIntStateOf(0)

        composeTestRule.setContent {
            AlibiTheme {
                DialerRefreshContainer(
                    isRefreshing = isRefreshing,
                    onRefresh = {
                        refreshCount++
                        isRefreshing = true
                    },
                    refreshingLabel = "Refreshing...",
                    doneLabel = "Refresh done"
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                Text("Item 1")
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Item 1").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        assertEquals(1, refreshCount)
        composeTestRule.onNodeWithText("Refreshing...").assertIsDisplayed()

        isRefreshing = false
        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertIsDisplayed()
            }.isSuccess
        }

        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertDoesNotExist()
            }.isSuccess
        }

        composeTestRule.onNodeWithText("Item 1").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        assertEquals(2, refreshCount)
    }

    @Test
    fun dialerRefreshContainer_rapidReRefreshDuringDoneHoldCompletesCleanly() {
        var isRefreshing by mutableStateOf(true)

        composeTestRule.setContent {
            AlibiTheme {
                DialerRefreshContainer(
                    isRefreshing = isRefreshing,
                    onRefresh = { isRefreshing = true },
                    refreshingLabel = "Refreshing...",
                    doneLabel = "Refresh done"
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                Text("Item 1")
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Refreshing...").assertIsDisplayed()

        // Complete first refresh and wait for DONE hold to begin.
        isRefreshing = false
        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertIsDisplayed()
            }.isSuccess
        }

        // Trigger another refresh during the DONE hold.
        composeTestRule.runOnIdle { isRefreshing = true }
        composeTestRule.waitUntil(timeoutMillis = 1_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refreshing...").assertIsDisplayed()
            }.isSuccess
        }

        // Finish the second refresh and verify header collapses back to IDLE.
        composeTestRule.runOnIdle { isRefreshing = false }
        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertIsDisplayed()
            }.isSuccess
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertDoesNotExist()
            }.isSuccess
        }
    }

    @Test
    fun dialerRefreshContainer_recoversWhenOnRefreshDoesNotSetIsRefreshing() {
        var refreshCount by mutableIntStateOf(0)

        composeTestRule.setContent {
            AlibiTheme {
                DialerRefreshContainer(
                    isRefreshing = false,
                    onRefresh = { refreshCount++ },
                    refreshingLabel = "Refreshing...",
                    doneLabel = "Refresh done"
                ) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Box(modifier = Modifier.fillParentMaxSize()) {
                                Text("Item 1")
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Item 1").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        assertEquals(1, refreshCount)

        composeTestRule.waitUntil(timeoutMillis = 2_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertIsDisplayed()
            }.isSuccess
        }
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            runCatching {
                composeTestRule.onNodeWithText("Refresh done").assertDoesNotExist()
            }.isSuccess
        }

        // Pull must be re-enabled after recovery.
        composeTestRule.onNodeWithText("Item 1").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        assertEquals(2, refreshCount)
    }
}
