package com.noop.ui

import com.noop.R
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import android.view.HapticFeedbackConstants
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// MARK: - LiquidPrimitives (the liquid VIEW WRAPPERS + shared components)
//
// Compose port of the "// MARK: - Views" and "// MARK: - Shared liquid components" sections of
// Strand/Liquid/LiquidPrimitives.swift. The three signature @Composables — the circular vessel
// gauge, the horizontal tube, and the live heart-rate thread — each own a LiquidSim, step it from a
// per-frame clock, read the one shared tilt source (LiquidMotion), and hand off the actual pixels to
// the LiquidRender.* draw routines (LiquidRender.kt) drawn onto a Compose Canvas DrawScope.
//
// This is a 1:1 behavioural port of the SwiftUI wrappers:
//   • animated && !reduce-motion  → a per-frame `withFrameNanos` clock advances the sim + redraws
//                                    live; LiquidMotion is acquired on enter / released on leave;
//                                    a tap splashes + fires a light haptic.
//   • otherwise (static / reduce)  → the primitive draws ONCE with a POSED sim, no clock, no motion.
// The physics (LiquidSim / LiquidMotion / liquidSeconds) live in LiquidSim.kt in this same package;
// the renderers (LiquidRender.vessel / .tube / .thread) live in LiquidRender.kt. Reduce-motion is the
// app's existing `rememberReduceMotion()` (NoopMotion.kt — reads Settings.Global.ANIMATOR_DURATION_SCALE).
//
// iOS drove the clock from a TimelineView.animation Date via liquidSeconds(date); here — exactly as
// LiquidSky.kt already does — a from-zero `withFrameNanos` accumulator gives the same motion because
// only the sinusoid PHASE of `now` matters to the sim.step / render (the absolute epoch is irrelevant).


// MARK: - LiquidVessel — a circular liquid gauge

/**
 * A circular liquid gauge. [value] is 0..1 (null = empty / no-data). Square (aspectRatio 1:1).
 *
 * When [animated] and Reduce Motion is off it runs a live 60fps-class `withFrameNanos` clock: each frame
 * it steps a remembered [LiquidSim] against the shared [LiquidMotion] tilt and the latest [value], then
 * draws via `LiquidRender.vessel`. LiquidMotion is acquired while on screen (ref-counted) and released on
 * leave. A tap splashes the liquid (`sim.splash(12)`) and fires a light haptic. Otherwise it poses ONCE
 * with `LiquidSim.posed(value)` — no clock, no motion — so the many small gauges cost nothing per frame.
 *
 * Mirrors the iOS `LiquidVessel` view.
 */
@Composable
fun LiquidVessel(
    value: Double?,
    tint: Color,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
    // Runs when the vessel itself is tapped. ANY caller that wraps a vessel in a clickable parent has to
    // hand that same action down here as well.
    //
    // On the animated render the vessel owns a `clickable` for its splash, and in Compose a child's
    // clickable CONSUMES the event, so the clickable parent never sees a touch that lands on the vessel.
    // The hero rings and the Coupled cards were wrapped rather than wired, so their taps went nowhere.
    // Passing the action IN, instead of wrapping, is what lets one tap both splash and act.
    //
    // `onTap` SUPPLEMENTS a clickable parent, it does not replace one. The still render (reduce-motion,
    // power-save, quiet motion, or `animated = false`) attaches no clickable at all, so there a tap
    // reaches the parent by itself. That is why the rings kept working for anyone with reduced motion,
    // and why this went unnoticed for so long.
    onTap: (() -> Unit)? = null,
) {
    val view = LocalView.current
    val still = !animated || rememberPoseStill()
    val shown by animateFloatAsState(
        targetValue = (value ?: 0.0).toFloat().coerceIn(0f, 1f),
        animationSpec = if (still) snap() else tween(Motion.durationSlow, easing = Motion.easeOut),
        label = "contour",
    )
    RexContourGauge(
        fraction = if (value == null) null else shown,
        color = tint,
        modifier = modifier
            .aspectRatio(1f)
            .then(
                if (onTap == null) Modifier else Modifier.clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                ) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onTap()
                },
            ),
    )
}

// MARK: - LiquidTube — a horizontal liquid tube

/**
 * A horizontal liquid tube filled to [frac] (0..1). Fixed [height] (default 14dp).
 *
 * When [animated] and Reduce Motion is off it runs a live `withFrameNanos` clock: each frame it steps a
 * remembered [LiquidSim] against the shared [LiquidMotion] tilt and [frac], then draws via
 * `LiquidRender.tube`; LiquidMotion is acquired on enter / released on leave. Otherwise it poses ONCE
 * with `LiquidSim.posed(frac)` — no clock, no motion — so the grid tubes / workout bars cost nothing per
 * frame. `frac` is clamped to 0..1 at the draw call, matching iOS.
 *
 * Mirrors the iOS `LiquidTube` view.
 */
@Composable
fun LiquidTube(
    frac: Double,
    tint: Color,
    height: Dp = 14.dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val still = !animated || rememberPoseStill()
    val shown by animateFloatAsState(
        targetValue = (if (frac.isFinite()) frac else 0.0).toFloat().coerceIn(0f, 1f),
        animationSpec = if (still) snap() else tween(Motion.durationSlow, easing = Motion.easeOut),
        label = "bar",
    )
    val track = Palette.hairline
    Canvas(modifier = modifier.height(height)) {
        val bar = size.height.coerceAtMost(6.dp.toPx())
        val y = (size.height - bar) / 2f
        val round = CornerRadius(bar / 2f)
        drawRoundRect(track, Offset(0f, y), Size(size.width, bar), round)
        if (shown > 0f) drawRoundRect(tint, Offset(0f, y), Size((size.width * shown).coerceAtLeast(bar), bar), round)
    }
}

// MARK: - LiquidThread — the live heart-rate thread

/**
 * The live heart-rate thread. [bpm] is the recent series (any length ≥ 2; below that the renderer no-ops).
 * Fixed [height] (default 96dp). [tint] defaults to the liquid heart pink ([liquidHeartPink] = #ff6b81),
 * matching the iOS default.
 *
 * When [animated] and Reduce Motion is off it runs a live `withFrameNanos` clock so the travelling glint +
 * endpoint pulse flow (`LiquidRender.thread` reads `now` for the dash phase + pulse). The thread carries NO
 * LiquidSim and no tilt — it is a pure function of `bpm` + `now` — so there is nothing to acquire/release.
 * Otherwise it draws ONCE (no glint / pulse) — the static form used until the first data load settles.
 *
 * Mirrors the iOS `LiquidThread` view.
 */
@Composable
fun LiquidThread(
    bpm: List<Double>,
    tint: Color = Palette.metricCyan,
    height: Dp = 96.dp,
    animated: Boolean = true,
    modifier: Modifier = Modifier,
) {
    // The trace advances when a new sample arrives. It never loops or drifts on its own.
    Canvas(modifier = modifier.height(height)) {
        val pad = 3.dp.toPx()
        val points = pointsFor(bpm, size.width - pad * 2f, size.height, pad, pad)
        if (points.isEmpty()) return@Canvas
        val path = Path().apply {
            points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x + pad, p.y) else lineTo(p.x + pad, p.y) }
        }
        drawPath(path, tint, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(tint, pad, Offset(points.last().x + pad, points.last().y))
    }
}

// MARK: - Shared liquid components (cross-platform: used by the Today AND the other liquid screens)

// MARK: - liquidPress — the tappable-liquid-card press response
//
// The Compose equivalent of the iOS `LiquidPressStyle` ButtonStyle. Compose has no ButtonStyle, so the
// idiomatic form is an InteractionSource-driven Modifier: a card wires its own `clickable`
// interactionSource into `Modifier.liquidPress(interactionSource)`, and while pressed it settles inward to
// 0.975 scale + dims to 0.86 alpha over a 160ms easeOut — cheap (a graphicsLayer transform), so it's free
// on static cards and makes every tap feel physical. Same numbers as the iOS style
// (scaleEffect 0.975 / opacity 0.86 / .easeOut(duration: 0.16)).

/**
 * Apply the "this liquid card was pressed" response, driven by the caller's [interactionSource]. Pass the
 * SAME `interactionSource` you gave the element's `clickable`, e.g.:
 *
 * ```
 * val interaction = remember { MutableInteractionSource() }
 * NoopCard(
 *     modifier = Modifier
 *         .clickable(interactionSource = interaction, indication = null) { onTap() }
 *         .liquidPress(interaction),
 * ) { ... }
 * ```
 *
 * While pressed the content settles to 0.975 scale + 0.86 alpha over a 160ms easeOut; on release it springs
 * back. Cheap (a `graphicsLayer` scale/alpha), so it's free on otherwise-static cards. Mirrors the iOS
 * `LiquidPressStyle` ButtonStyle. Honours Reduce Motion (snaps to the pressed/idle state with no easing).
 */
fun Modifier.liquidPress(interactionSource: InteractionSource): Modifier = composed {
    val reduced = rememberReduceMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = if (reduced) tween(0) else tween(durationMillis = 160, easing = Motion.easeOut),
        label = uiString(R.string.l10n_liquid_primitives_liquidpressscale_7520ddb3),
    )
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = if (reduced) tween(0) else tween(durationMillis = 160, easing = Motion.easeOut),
        label = uiString(R.string.l10n_liquid_primitives_liquidpressalpha_2c4048a8),
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

// MARK: - CountUpNumber — a bare numeric count-up (wraps the app's CountUpText)
//
// The iOS `CountUpNumber` is a tiny Animatable value that rolls an integer to its target inside a
// `withAnimation` block. The Android app ALREADY has `CountUpText` (NoopMotion.kt) — the same count-up
// behaviour, Reduce-Motion-aware — so this is a thin wrapper over it (NOT a re-implementation), formatting
// the rolled value as a plain rounded integer with monospaced/tabular figures. Reach for `CountUpText`
// directly when you need a custom format/units; use this only when a bare integer count-up is wanted.

/**
 * A bare integer count-up — the shown number rolls smoothly to [value] whenever it changes (and on first
 * appear). A thin wrapper over the app's [CountUpText] (NoopMotion.kt); it does NOT duplicate the count-up
 * logic. Renders the rounded integer in [style] / [color] (defaults to `NoopType.number(26f)`, tabular, and
 * `Palette.textPrimary`), matching the iOS `CountUpNumber(value:font:)` monospaced-digit numeral. Honours
 * Reduce Motion (via CountUpText).
 */
@Composable
fun CountUpNumber(
    value: Double,
    modifier: Modifier = Modifier,
    style: TextStyle = NoopType.number(26f),
    color: Color = Palette.textPrimary,
) {
    CountUpText(
        value = value,
        format = { "${Math.round(it)}" },
        style = style,
        color = color,
        modifier = modifier,
    )
}
