package com.swordfish.lemuroid.app.mobile.feature.home.xmb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import android.os.Build
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.swordfish.lemuroid.R
import kotlin.math.sin
import kotlin.random.Random

private val IntroNavy = Color(0xFF0C1B33)
private val IntroText = Color(0xFFEEF1F6)
private val IntroAccent = Color(0xFF8FB4E3)
private val IntroMuted = Color(0xFF8793A8)

private const val INTRO_TOTAL_SECONDS = 1.8f

// Disc spin-up: the disc starts rotating at the moment it fades in and
// its angular velocity ramps linearly from 0 to
// DISC_SPIN_MAX_DEGREES_PER_SECOND over DISC_SPIN_RAMP_SECONDS, like a
// real disc spinning up. The ramp ends exactly at the end of the intro
// (0.2 + 1.6 = 1.8 s), so the total rotation over the intro is
// 0.5 * 300 * 1.6 = 240 degrees.
private const val DISC_SPIN_START_SECONDS = 0.2f
private const val DISC_SPIN_MAX_DEGREES_PER_SECOND = 300f
private const val DISC_SPIN_RAMP_SECONDS = 1.6f

// Disc blur-out during the outro window (1.5..1.8 s).
private const val DISC_BLUR_MAX_DP = 18f

/**
 * Process-level "intro already played" flag. It lives in a plain object
 * (not in any Activity/ViewModel state), so it survives Activity
 * recreation (e.g. a language switch) but is reset when the process
 * dies: the intro plays exactly once per cold start.
 */
private object BootIntroState {
    @Volatile
    var hasPlayed: Boolean = false
}

/**
 * PS3-style boot intro overlay for the mobile UI root. Shows only on a
 * cold start (once per process); the XMB home loads underneath it as
 * usual. Tapping anywhere skips it, and it removes itself after
 * [INTRO_TOTAL_SECONDS] at the latest, so it can never block the home.
 */
@Composable
fun BootIntroOverlay() {
    var show by remember { mutableStateOf(!BootIntroState.hasPlayed) }

    if (show) {
        LaunchedEffect(Unit) {
            // Mark as played the moment the intro starts, so an Activity
            // recreation mid-intro does not replay it.
            BootIntroState.hasPlayed = true
        }
        BootIntro(onFinished = { show = false })
    }
}

@Composable
private fun BootIntro(onFinished: () -> Unit) {
    var elapsedSeconds by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) {
                    startNanos = frameNanos
                }
                elapsedSeconds = (frameNanos - startNanos) / 1_000_000_000f
            }
            if (elapsedSeconds >= INTRO_TOTAL_SECONDS) {
                onFinished()
                break
            }
        }
    }

    val elapsed = elapsedSeconds
    // Whole-intro fade-out in the last 0.3 s of the timeline.
    val outroProgress = fadeProgress(elapsed, 1.5f, INTRO_TOTAL_SECONDS)
    val masterAlpha = 1f - outroProgress
    val wavesAlpha = fadeProgress(elapsed, 0f, 0.45f) * masterAlpha
    val discAlpha = fadeProgress(elapsed, 0.2f, 0.75f) * masterAlpha
    val discScale = 0.92f + 0.08f * fadeProgress(elapsed, 0.2f, 0.75f)
    val discRotation = discRotationDegrees(elapsed)
    // The disc additionally blurs out over the outro window, dissolving
    // into the home instead of only fading. Modifier.blur is backed by
    // RenderEffect, so it is applied on API 31+ only; older APIs keep
    // the plain fade.
    val discBlurModifier =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && outroProgress > 0f) {
            Modifier.blur((DISC_BLUR_MAX_DP * outroProgress).dp)
        } else {
            Modifier
        }
    val titleAlpha = fadeProgress(elapsed, 0.55f, 0.95f) * masterAlpha
    val subtitleAlpha = fadeProgress(elapsed, 0.8f, 1.2f) * masterAlpha

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(IntroNavy)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onFinished() },
    ) {
        // Waves sweep in over the navy backdrop.
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = wavesAlpha },
        ) {
            WavesBackground(modifier = Modifier.fillMaxSize())
        }

        // Soft sparkles drifting upward, PS3-boot style.
        Sparkles(
            elapsedSeconds = elapsed,
            alpha = fadeProgress(elapsed, 0.1f, 0.6f) * masterAlpha,
            modifier = Modifier.fillMaxSize(),
        )

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.nostalgia_launcher_foreground),
                contentDescription = null,
                modifier =
                    Modifier
                        .size(176.dp)
                        .graphicsLayer {
                            alpha = discAlpha
                            scaleX = discScale
                            scaleY = discScale
                            rotationZ = discRotation
                        }.then(discBlurModifier),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(id = R.string.xmb_app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = IntroText.copy(alpha = titleAlpha),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(id = R.string.xmb_app_subtitle),
                style = MaterialTheme.typography.labelLarge,
                color = IntroMuted.copy(alpha = subtitleAlpha),
            )
        }
    }
}

private data class Sparkle(
    val xFraction: Float,
    val yFraction: Float,
    val risePerSecond: Float,
    val radiusDp: Float,
    val twinkleSpeed: Float,
    val phase: Float,
    val accent: Boolean,
)

@Composable
private fun Sparkles(
    elapsedSeconds: Float,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    // Fixed seed: the particle field is stable across recompositions.
    val sparkles =
        remember {
            val random = Random(20261209)
            List(24) {
                Sparkle(
                    xFraction = random.nextFloat(),
                    yFraction = random.nextFloat(),
                    risePerSecond = 0.020f + random.nextFloat() * 0.030f,
                    radiusDp = 1.1f + random.nextFloat() * 1.6f,
                    twinkleSpeed = 1.1f + random.nextFloat() * 1.3f,
                    phase = random.nextFloat() * 6.283f,
                    accent = it % 3 == 0,
                )
            }
        }

    Canvas(modifier = modifier) {
        if (alpha <= 0f) return@Canvas
        val t = elapsedSeconds
        for (sparkle in sparkles) {
            val yFraction = (sparkle.yFraction - t * sparkle.risePerSecond).mod(1f)
            val xPx =
                sparkle.xFraction * size.width +
                    sin(t * 0.5f + sparkle.phase) * 6.dp.toPx()
            val twinkle = 0.30f + 0.55f * (0.5f + 0.5f * sin(t * sparkle.twinkleSpeed + sparkle.phase))
            drawCircle(
                color = if (sparkle.accent) IntroAccent else Color.White,
                radius = sparkle.radiusDp.dp.toPx(),
                center =
                    Offset(
                        x = xPx,
                        y = yFraction * size.height,
                    ),
                alpha = (twinkle * alpha).coerceIn(0f, 1f),
            )
        }
    }
}

/**
 * Disc rotation in degrees at [elapsed] seconds: the closed-form
 * integral of an angular velocity that ramps linearly from 0 to
 * [DISC_SPIN_MAX_DEGREES_PER_SECOND] over [DISC_SPIN_RAMP_SECONDS]
 * (constant angular acceleration, then constant top speed). Evaluated
 * from the same frame clock as everything else, so the spin-up is as
 * smooth as the display allows.
 */
private fun discRotationDegrees(elapsed: Float): Float {
    val u = (elapsed - DISC_SPIN_START_SECONDS).coerceAtLeast(0f)
    val acceleration = DISC_SPIN_MAX_DEGREES_PER_SECOND / DISC_SPIN_RAMP_SECONDS
    return if (u <= DISC_SPIN_RAMP_SECONDS) {
        0.5f * acceleration * u * u
    } else {
        0.5f * DISC_SPIN_MAX_DEGREES_PER_SECOND * DISC_SPIN_RAMP_SECONDS +
            DISC_SPIN_MAX_DEGREES_PER_SECOND * (u - DISC_SPIN_RAMP_SECONDS)
    }
}

/** Smoothstepped 0..1 progress of [elapsed] through the [start]..[end] window. */
private fun fadeProgress(
    elapsed: Float,
    start: Float,
    end: Float,
): Float {
    if (elapsed <= start) return 0f
    if (elapsed >= end) return 1f
    val t = (elapsed - start) / (end - start)
    return t * t * (3f - 2f * t)
}
