package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/**
 * Zero-overhead static providers for backdrop and tilt locals.
 * Continuous 60fps background timers and accelerometer listeners are intentionally
 * disabled so scrolling stays locked at full frame rate on tablets and phones.
 */
@Stable
class ParallaxTiltState(initial: Offset = Offset.Zero) {
    private val _tilt = mutableStateOf(initial)
    val tilt: State<Offset> = _tilt
}

@Stable
class AuroraClockState(
    val phase: State<Float> = mutableFloatStateOf(0f)
) {
    @Volatile
    var screenSize: Size = Size(1080f, 2400f)
}

val LocalParallaxTilt = staticCompositionLocalOf { ParallaxTiltState() }
val LocalAuroraClock = staticCompositionLocalOf { AuroraClockState() }

@Composable
fun ParallaxTiltProvider(
    content: @Composable () -> Unit
) {
    val tiltState = remember { ParallaxTiltState() }
    val auroraClock = remember { AuroraClockState() }

    CompositionLocalProvider(
        LocalParallaxTilt provides tiltState,
        LocalAuroraClock provides auroraClock,
        content = content
    )
}
