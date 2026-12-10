package com.sztu.life.campuscard

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback

/**
 * Fires haptic feedback once per gesture when the user drags past the top or bottom edge,
 * independent of fling velocity.
 */
@Composable
fun Modifier.scrollEdgeHaptic(state: ScrollState): Modifier {
    val haptic = LocalHapticFeedback.current
    var lastEdge by remember { mutableIntStateOf(0) }
    var lastHapticAt by remember { mutableLongStateOf(0L) }
    val connection = remember(state, haptic) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    if (available.y < -1f && state.value > 0) lastEdge = 0
                    if (available.y > 1f && state.value < state.maxValue) lastEdge = 0
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val now = System.currentTimeMillis()
                if (available.y > 1f && state.value == 0 && lastEdge != 1 && now - lastHapticAt > 450) {
                    lastEdge = 1
                    lastHapticAt = now
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                } else if (available.y < -1f && state.value >= state.maxValue && lastEdge != -1 && now - lastHapticAt > 450) {
                    lastEdge = -1
                    lastHapticAt = now
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}




