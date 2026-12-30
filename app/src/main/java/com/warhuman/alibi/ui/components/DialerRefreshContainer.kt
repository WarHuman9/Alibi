package com.warhuman.alibi.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.warhuman.alibi.ui.theme.AlibiTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private enum class RefreshHeaderPhase {
    IDLE,
    REFRESHING,
    DONE
}

private const val PULL_MAX_HEIGHT_DP = 56f
private const val SETTLED_HEIGHT_DP = 48f
private const val REFRESHING_MIN_HOLD_MS = 450L
private const val DONE_HOLD_MS = 1_000L

/**
 * Holds a transient loading/detecting placeholder visible for at least [minDurationMs]
 * once shown, avoiding jarring flashes when system lookups resolve almost instantaneously.
 * Uses a monotonic clock so wall-clock adjustments cannot stall the placeholder.
 */
@Composable
internal fun rememberMinimumHold(
    active: Boolean,
    minDurationMs: Long = 450L,
    clockMs: () -> Long = SystemClock::elapsedRealtime,
): Boolean {
    var displayed by remember { mutableStateOf(active) }
    var shownAtMs by remember { mutableLongStateOf(if (active) clockMs() else 0L) }

    LaunchedEffect(active, minDurationMs) {
        if (active) {
            if (!displayed) {
                shownAtMs = clockMs()
                displayed = true
            }
        } else if (displayed) {
            val elapsed = clockMs() - shownAtMs
            val remaining = minDurationMs - elapsed
            if (remaining > 0L) {
                delay(remaining.milliseconds)
            }
            displayed = false
        }
    }
    return active || displayed
}

/**
 * Reusable pull-to-refresh container for dialer lists that keeps the header open seamlessly
 * through pull -> release -> refreshing -> done before smoothly collapsing.
 */
@Composable
fun DialerRefreshContainer(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    pullLabel: String = "Pull down to refresh",
    releaseLabel: String = "Release to refresh",
    refreshingLabel: String = "Refreshing...",
    doneLabel: String = "Refresh done",
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(RefreshHeaderPhase.IDLE) }
    val lastPullHeightDp = remember { floatArrayOf(0f) }
    var refreshStartedAtMs by remember { mutableLongStateOf(0L) }
    var pullTriggerCount by remember { mutableIntStateOf(0) }
    val headerHeightDp = remember { Animatable(0f) }

    LaunchedEffect(isRefreshing, pullTriggerCount) {
        when {
            isRefreshing -> {
                if (phase != RefreshHeaderPhase.REFRESHING) {
                    val startDp = maxOf(
                        headerHeightDp.value,
                        lastPullHeightDp[0],
                        state.distanceFraction.coerceIn(0f, 1f) * PULL_MAX_HEIGHT_DP
                    )
                    refreshStartedAtMs = SystemClock.elapsedRealtime()
                    headerHeightDp.snapTo(startDp)
                    phase = RefreshHeaderPhase.REFRESHING
                }
                headerHeightDp.animateTo(SETTLED_HEIGHT_DP)
            }
            phase == RefreshHeaderPhase.REFRESHING -> {
                headerHeightDp.animateTo(SETTLED_HEIGHT_DP)
                val elapsed = SystemClock.elapsedRealtime() - refreshStartedAtMs
                val remaining = REFRESHING_MIN_HOLD_MS - elapsed
                if (remaining > 0L) {
                    delay(remaining.milliseconds)
                }
                phase = RefreshHeaderPhase.DONE
                headerHeightDp.animateTo(SETTLED_HEIGHT_DP)
                delay(DONE_HOLD_MS.milliseconds)
                headerHeightDp.animateTo(0f)
                lastPullHeightDp[0] = 0f
                phase = RefreshHeaderPhase.IDLE
            }
        }
    }

    val isReady by remember(state) {
        derivedStateOf { (phase == RefreshHeaderPhase.IDLE) && (state.distanceFraction >= 1f) }
    }
    val showHeader by remember(state) {
        derivedStateOf { (phase != RefreshHeaderPhase.IDLE) || (state.distanceFraction > 0f) }
    }
    LaunchedEffect(showHeader, phase) {
        if (!showHeader && phase == RefreshHeaderPhase.IDLE) {
            lastPullHeightDp[0] = 0f
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .pullToRefresh(
                isRefreshing = isRefreshing || (phase == RefreshHeaderPhase.REFRESHING),
                state = state,
                enabled = phase == RefreshHeaderPhase.IDLE,
                onRefresh = {
                    val startDp = maxOf(
                        headerHeightDp.value,
                        lastPullHeightDp[0],
                        state.distanceFraction.coerceIn(0f, 1f) * PULL_MAX_HEIGHT_DP,
                        SETTLED_HEIGHT_DP
                    )
                    refreshStartedAtMs = SystemClock.elapsedRealtime()
                    phase = RefreshHeaderPhase.REFRESHING
                    pullTriggerCount++
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        headerHeightDp.snapTo(startDp)
                    }
                    onRefresh()
                },
            )
    ) {
        DialerRefreshHeader(
            phase = phase,
            isReady = isReady,
            pullLabel = pullLabel,
            releaseLabel = releaseLabel,
            refreshingLabel = refreshingLabel,
            doneLabel = doneLabel,
            contentAlpha = {
                when (phase) {
                    RefreshHeaderPhase.REFRESHING -> 1f
                    RefreshHeaderPhase.DONE -> (headerHeightDp.value / SETTLED_HEIGHT_DP).coerceIn(0f, 1f)
                    RefreshHeaderPhase.IDLE -> state.distanceFraction.coerceIn(0f, 1f)
                }
            },
            visible = showHeader,
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val heightDp = when (phase) {
                        RefreshHeaderPhase.IDLE -> {
                            val pulled = state.distanceFraction.coerceIn(0f, 1f) * PULL_MAX_HEIGHT_DP
                            lastPullHeightDp[0] = pulled
                            pulled
                        }
                        RefreshHeaderPhase.REFRESHING,
                        RefreshHeaderPhase.DONE,
                        -> headerHeightDp.value
                    }
                    val heightPx = (heightDp * density).roundToInt().coerceAtLeast(0)
                    if (heightPx == 0) {
                        return@layout layout(constraints.maxWidth, 0) {}
                    }
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = heightPx, maxHeight = heightPx)
                    )
                    layout(placeable.width, heightPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .clipToBounds()
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun DialerRefreshHeader(
    phase: RefreshHeaderPhase,
    isReady: Boolean,
    pullLabel: String,
    releaseLabel: String,
    refreshingLabel: String,
    doneLabel: String,
    contentAlpha: () -> Float,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!visible) return

    val rotation by animateFloatAsState(
        targetValue = if (isReady) 180f else 0f,
        label = "refresh_icon_rotation"
    )
    val label = when (phase) {
        RefreshHeaderPhase.REFRESHING -> refreshingLabel
        RefreshHeaderPhase.DONE -> doneLabel
        RefreshHeaderPhase.IDLE -> if (isReady) releaseLabel else pullLabel
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha() }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            when (phase) {
                RefreshHeaderPhase.REFRESHING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                RefreshHeaderPhase.DONE -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                RefreshHeaderPhase.IDLE -> {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(rotation),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(name = "Pulling", showBackground = true)
@Composable
private fun DialerRefreshHeaderPullingPreview() {
    AlibiTheme {
        DialerRefreshHeader(
            phase = RefreshHeaderPhase.IDLE,
            isReady = false,
            pullLabel = "Pull down to refresh",
            releaseLabel = "Release to refresh",
            refreshingLabel = "Refreshing call history...",
            doneLabel = "Refresh done",
            contentAlpha = { 0.75f },
            visible = true,
            modifier = Modifier.fillMaxWidth().height(44.dp)
        )
    }
}

@Preview(name = "Ready to Release", showBackground = true)
@Composable
private fun DialerRefreshHeaderReadyPreview() {
    AlibiTheme {
        DialerRefreshHeader(
            phase = RefreshHeaderPhase.IDLE,
            isReady = true,
            pullLabel = "Pull down to refresh",
            releaseLabel = "Release to refresh",
            refreshingLabel = "Refreshing call history...",
            doneLabel = "Refresh done",
            contentAlpha = { 1f },
            visible = true,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        )
    }
}

@Preview(name = "Refreshing", showBackground = true)
@Composable
private fun DialerRefreshHeaderRefreshingPreview() {
    AlibiTheme {
        DialerRefreshHeader(
            phase = RefreshHeaderPhase.REFRESHING,
            isReady = false,
            pullLabel = "Pull down to refresh",
            releaseLabel = "Release to refresh",
            refreshingLabel = "Refreshing call history...",
            doneLabel = "Refresh done",
            contentAlpha = { 1f },
            visible = true,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        )
    }
}

@Preview(name = "Done", showBackground = true)
@Composable
private fun DialerRefreshHeaderDonePreview() {
    AlibiTheme {
        DialerRefreshHeader(
            phase = RefreshHeaderPhase.DONE,
            isReady = false,
            pullLabel = "Pull down to refresh",
            releaseLabel = "Release to refresh",
            refreshingLabel = "Refreshing call history...",
            doneLabel = "Refresh done",
            contentAlpha = { 1f },
            visible = true,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        )
    }
}
