package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.sin

private val XmbNavy = Color(0xFF0C1B33)
private val XmbPanel = Color(0xFF16294A)
private val XmbAccent = Color(0xFF8FB4E3)

/**
 * PS3-XMB-style "Waves" background, drawn with Canvas so it is fully
 * resolution independent. The drift is driven by real frame timestamps
 * (withFrameNanos), never by a fixed frame step, so the motion stays
 * smooth at 60/90/120 Hz.
 *
 * The published time advances in ~33 ms steps rather than every frame:
 * the fastest wave phase moves at 0.22 rad/s, so ~30 Hz updates are
 * visually identical, while the full-screen canvas is redrawn half as
 * often at 60 Hz (a quarter as often at 120 Hz) — leaving GPU time
 * for the lists scrolling on top of it.
 */
@Composable
fun WavesBackground(modifier: Modifier = Modifier) {
    var timeSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var startNanos = -1L
        var lastPublishNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) {
                    startNanos = frameNanos
                    lastPublishNanos = frameNanos
                }
                if (frameNanos - lastPublishNanos >= 33_000_000L) {
                    lastPublishNanos = frameNanos
                    timeSeconds = (frameNanos - startNanos) / 1_000_000_000f
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        // Read inside the draw scope: redraws are scheduled per frame
        // without recomposing the whole screen.
        val t = timeSeconds

        drawRect(color = XmbNavy)

        drawWaveBand(
            baseYFraction = 0.52f,
            amplitude = size.height * 0.030f,
            wavelength = size.width * 1.15f,
            phase = t * 0.22f,
            color = XmbPanel.copy(alpha = 0.55f),
        )
        drawWaveBand(
            baseYFraction = 0.63f,
            amplitude = size.height * 0.038f,
            wavelength = size.width * 0.90f,
            phase = -t * 0.16f + 1.7f,
            color = XmbAccent.copy(alpha = 0.10f),
        )
        drawWaveBand(
            baseYFraction = 0.74f,
            amplitude = size.height * 0.034f,
            wavelength = size.width * 1.35f,
            phase = t * 0.12f + 3.9f,
            color = XmbAccent.copy(alpha = 0.16f),
        )
        drawWaveBand(
            baseYFraction = 0.86f,
            amplitude = size.height * 0.026f,
            wavelength = size.width * 0.75f,
            phase = -t * 0.09f + 5.3f,
            color = XmbAccent.copy(alpha = 0.22f),
        )
    }
}

private fun DrawScope.drawWaveBand(
    baseYFraction: Float,
    amplitude: Float,
    wavelength: Float,
    phase: Float,
    color: Color,
) {
    val baseY = size.height * baseYFraction
    val step = 14f
    val path = Path()
    path.moveTo(0f, size.height)
    var x = 0f
    while (x <= size.width + step) {
        val y =
            baseY +
                amplitude * sin((x / wavelength) * 2f * PI.toFloat() + phase) +
                amplitude * 0.45f *
                sin((x / (wavelength * 0.37f)) * 2f * PI.toFloat() + phase * 1.7f)
        path.lineTo(x, y)
        x += step
    }
    path.lineTo(size.width, size.height)
    path.close()
    drawPath(path = path, color = color)
}
