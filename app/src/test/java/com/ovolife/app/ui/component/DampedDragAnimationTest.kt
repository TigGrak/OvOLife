package com.ovolife.app.ui.component

import com.ovolife.app.ui.component.miuix.animation.DampedDragAnimation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test

class DampedDragAnimationTest {
    @Test
    fun deltasAccumulateBeforeTheFirstAnimationFrame() {
        val scope = CoroutineScope(StandardTestDispatcher())
        try {
            val indicator = DampedDragAnimation(
                animationScope = scope,
                initialValue = 0f,
                valueRange = 0f..2f,
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 1.4f,
                onDragStarted = {},
                onDragStopped = {},
                onDrag = { _, _ -> },
            )
            repeat(3) { indicator.updateValue(indicator.targetValue + 0.25f) }
            assertEquals(0.75f, indicator.targetValue, 0f)
            indicator.updateValue(3f)
            assertEquals(2f, indicator.targetValue, 0f)
            indicator.updateValue(indicator.targetValue - 0.5f)
            assertEquals(1.5f, indicator.targetValue, 0f)
        } finally {
            scope.cancel()
        }
    }
}
