package com.noop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// MARK: - RexVisuals: the REX v1.0 biometric visuals
//
// Contour fields and scale rulers replace the rings and liquid gauges. Everything here is a pure function
// of values the app already has. Nothing in this file reads a sensor or computes a score.

// MARK: - Contour geometry

/** The shape maths behind the contour fields, kept free of Compose so it can be unit tested. */
internal object RexContour {
    /** How far a driver at full strength moves the outline off the baseline, as a share of its radius. */
    const val REACH = 0.34f

    /** Charge points that count as full strength for a driver. Larger effects are held at the edge. */
    const val FULL_POINTS = 20f

    /** Share of the field's half-size taken by the baseline circle, leaving room for [REACH]. */
    const val BASELINE = 0.68f

    /** A driver's signed Charge points as a -1..1 displacement. */
    fun displacement(deltaPoints: Int): Float = (deltaPoints / FULL_POINTS).coerceIn(-1f, 1f)

    /**
     * Outline radius at [turn] (0..1, clockwise from the top) as a multiple of the baseline radius.
     *
     * Each entry of [displacements] owns an equally spaced direction, and the outline passes through every
     * one exactly. Between two directions the radius eases from one to the other, so the outline never
     * bulges past the values it is drawn from. A driver at its baseline (0) sits on the baseline circle.
     */
    fun radius(turn: Float, displacements: List<Float>): Float {
        if (displacements.isEmpty()) return 1f
        val n = displacements.size
        val pos = (((turn % 1f) + 1f) % 1f) * n
        val i = pos.toInt() % n
        val t = pos - pos.toInt()
        val ease = (1f - cos(t * PI.toFloat())) / 2f
        val v = displacements[i] + (displacements[(i + 1) % n] - displacements[i]) * ease
        return 1f + REACH * v.coerceIn(-1f, 1f)
    }

    /** The fixed, gentle unevenness used where a field shows one value and has no drivers. */
    fun ambient(turn: Float): Float {
        val a = turn * 2f * PI.toFloat()
        return 1f + 0.035f * sin(2f * a + 0.6f) + 0.025f * sin(3f * a + 1.9f)
    }
}

private fun contourPath(center: Offset, base: Float, shape: (Float) -> Float): Path = Path().apply {
    val steps = 120
    for (s in 0 until steps) {
        val turn = s / steps.toFloat()
        val a = turn * 2f * PI.toFloat() - PI.toFloat() / 2f
        val r = base * shape(turn)
        val x = center.x + r * cos(a)
        val y = center.y + r * sin(a)
        if (s == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Inner contours fade towards the centre, as in the design (0.35, 0.60, 0.90). */
private fun contourAlpha(share: Float): Float = when {
    share < 0.34f -> 0.35f
    share < 0.67f -> 0.60f
    else -> 0.90f
}

/** The draw progress for a field: grows from the centre once per [key], or is complete at once. */
@Composable
private fun rememberDrawIn(key: Any?, enabled: Boolean): () -> Float {
    val still = rememberPoseStill()
    val progress = remember(key) { Animatable(if (enabled && !still) 0f else 1f) }
    LaunchedEffect(key, enabled, still) {
        if (enabled && !still) progress.animateTo(1f, tween(durationMillis = 600, easing = Motion.easeOut))
        else progress.snapTo(1f)
    }
    return { progress.value }
}

/** Remembers, for this process, which day's Charge field has already drawn itself in. */
internal object RexChargeReveal {
    private var shownFor: String? = null

    /** True the first time [day] is asked about, then false, so the reveal plays once a day. */
    fun consume(day: String?): Boolean {
        if (day == null || day == shownFor) return false
        shownFor = day
        return true
    }
}

// MARK: - Contour fields

/**
 * The Charge field. The dashed circle is the personal baseline and the solid outline is the night: a
 * driver that lifted Charge pushes its side out, one that lowered it pulls its side in.
 *
 * [displacements] come from the real drivers of the score (see [RexContour.displacement]). An empty list
 * draws only the dashed baseline, which is the "no data" state.
 */
@Composable
fun RexDriverField(
    displacements: List<Float>,
    modifier: Modifier = Modifier,
    color: Color = Palette.chargeColor,
    lines: Int = 14,
    revealKey: String? = null,
) {
    val reveal = remember(revealKey) { RexChargeReveal.consume(revealKey) }
    val progress = rememberDrawIn(revealKey, reveal)
    val baselineColor = Palette.textSecondary
    Box(
        modifier = modifier
            .graphicsLayer {
                val p = progress()
                scaleX = 0.4f + 0.6f * p
                scaleY = 0.4f + 0.6f * p
                alpha = p
            }
            .drawWithCache {
                val half = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                val base = half * RexContour.BASELINE
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
                val shape = { t: Float -> RexContour.radius(t, displacements) }
                val inner = if (displacements.isEmpty()) emptyList() else (1 until lines).map { i ->
                    val share = i / lines.toFloat()
                    share to contourPath(center, base * share, shape)
                }
                val outline = if (displacements.isEmpty()) null else contourPath(center, base, shape)
                val thin = Stroke(1.dp.toPx())
                val strong = Stroke(2.5.dp.toPx())
                onDrawBehind {
                    inner.forEach { (share, path) ->
                        drawPath(path, color.copy(alpha = contourAlpha(share) * 0.7f), style = thin)
                    }
                    drawCircle(
                        baselineColor.copy(alpha = 0.8f), base, center,
                        style = Stroke(1.25.dp.toPx(), pathEffect = dash),
                    )
                    outline?.let { drawPath(it, color, style = strong) }
                }
            },
    )
}

/**
 * A contour gauge for one value. The dashed outer line is the full scale and the solid outline reaches
 * [fraction] of the way to it, so the field grows with the value. A null [fraction] draws only the dashed
 * line. The middle stays clear so a number placed over it can be read.
 */
@Composable
fun RexContourGauge(
    fraction: Float?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val track = Palette.hairlineStrong
    Canvas(modifier = modifier) {
        val half = size.minDimension / 2f - 2.dp.toPx()
        if (half <= 0f) return@Canvas
        // The clear middle takes 60% of the radius so no line crosses a number; the value is read across the rest.
        val floor = half * 0.60f
        val dash = PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 3.5.dp.toPx()))
        val shape = RexContour::ambient
        drawPath(contourPath(center, half * 0.94f, shape), track, style = Stroke(1.dp.toPx(), pathEffect = dash))
        val f = fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: return@Canvas
        val reach = floor + (half * 0.94f - floor) * f
        val step = (half * 0.085f).coerceAtLeast(3.dp.toPx())
        var r = floor
        while (r < reach - step * 0.5f) {
            val share = (r - floor) / (half - floor)
            drawPath(contourPath(center, r, shape), color.copy(alpha = 0.3f + 0.5f * share), style = Stroke(1.dp.toPx()))
            r += step
        }
        drawPath(contourPath(center, reach, shape), color, style = Stroke(2.dp.toPx()))
    }
}

/** A quiet field of contours for the welcome screen, kept inside its bounds and faded out towards the text below. */
@Composable
fun RexAmbientField(modifier: Modifier = Modifier, color: Color = Palette.accent) {
    val ground = Palette.surfaceBase
    Box(
        modifier = modifier.clipToBounds().drawWithCache {
            val center = Offset(size.width * 0.66f, size.height * 0.46f)
            val outer = size.width * 0.86f
            val fade = Brush.verticalGradient(0.6f to ground.copy(alpha = 0f), 1f to ground)
            val paths = (1..20).map { i ->
                val share = i / 20f
                share to contourPath(center, outer * share) { t ->
                    val a = t * 2f * PI.toFloat()
                    1f + share * (0.10f * sin(2f * a + 0.8f) + 0.07f * sin(3f * a + 2.1f)) + 0.03f * sin(5f * a)
                }
            }
            onDrawBehind {
                paths.forEachIndexed { i, (share, path) ->
                    val strong = i % 5 == 4
                    drawPath(
                        path,
                        color.copy(alpha = if (strong) 0.85f else 0.45f - 0.2f * share),
                        style = Stroke(if (strong) 1.5.dp.toPx() else 1.dp.toPx()),
                    )
                }
                drawRect(fade)
            }
        },
    )
}

/** Radius of the brand mark's outline at [turn]. The launcher icon is drawn from the same curve. */
private fun markShape(turn: Float): Float {
    val a = turn * 2f * PI.toFloat()
    return 1f + 0.10f * sin(2f * a + 0.8f) + 0.07f * sin(3f * a + 2.1f)
}

/** The REX mark: three nested contours around a point. */
@Composable
fun RexMark(modifier: Modifier = Modifier, color: Color = Palette.accent) {
    Canvas(modifier) {
        val outer = size.minDimension / 2f * 0.80f
        for (share in floatArrayOf(1f, 0.68f, 0.38f)) {
            drawPath(contourPath(center, outer * share, ::markShape), color, style = Stroke(size.minDimension * 0.055f))
        }
        drawCircle(color, size.minDimension * 0.05f)
    }
}

// MARK: - Scales

/** How many of [ticks] marks a [fraction] lights. A value above zero always lights at least one. */
internal fun rexLitTicks(fraction: Float, ticks: Int): Int {
    if (!fraction.isFinite() || fraction <= 0f || ticks <= 0) return 0
    return ceil(fraction.coerceAtMost(1f) * ticks - 0.001f).roundToInt().coerceIn(1, ticks)
}

/** A round scale of tick marks, lit clockwise from [startDeg]. [target] marks a range on the outside. */
internal fun DrawScope.drawTickDial(
    fraction: Float,
    color: Color,
    track: Color,
    band: Float,
    ticks: Int = 60,
    startDeg: Float = -90f,
    spanDeg: Float = 360f,
    target: ClosedFloatingPointRange<Float>? = null,
    targetColor: Color = track,
) {
    val outer = size.minDimension / 2f - 1.dp.toPx()
    if (outer <= band) return
    val lit = rexLitTicks(fraction, ticks)
    val steps = if (spanDeg >= 360f) ticks else ticks - 1
    for (i in 0 until ticks) {
        val share = i / steps.toFloat()
        val a = Math.toRadians((startDeg + spanDeg * share).toDouble())
        val on = i < lit
        val length = if (i % 5 == 0) band else band * 0.68f
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        drawLine(
            color = if (on) color else track,
            start = Offset(center.x + dx * (outer - length), center.y + dy * (outer - length)),
            end = Offset(center.x + dx * outer, center.y + dy * outer),
            strokeWidth = if (on) 2.dp.toPx() else 1.dp.toPx(),
            cap = StrokeCap.Butt,
        )
    }
    if (target != null) {
        val inset = band + 4.dp.toPx()
        val r = outer - inset
        drawArc(
            color = targetColor,
            startAngle = startDeg + spanDeg * target.start,
            sweepAngle = spanDeg * (target.endInclusive - target.start),
            useCenter = false,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2f, r * 2f),
            style = Stroke(1.5.dp.toPx()),
        )
    }
}

/**
 * The straight scale ruler. Marks up to [fraction] take [color], the needle sits at the value, and
 * [target] draws a bracket over a range. [start] and [end] name the two ends of the scale.
 */
@Composable
fun RexScaleRuler(
    fraction: Float?,
    color: Color,
    modifier: Modifier = Modifier,
    start: String? = null,
    end: String? = null,
    target: ClosedFloatingPointRange<Float>? = null,
) {
    val track = Palette.hairlineStrong
    val needle = Palette.textPrimary
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(if (target != null) 28.dp else 22.dp)) {
            val ticks = 60
            val top = if (target != null) 8.dp.toPx() else 0f
            val f = fraction?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            val lit = rexLitTicks(f ?: 0f, ticks)
            val gap = size.width / (ticks - 1)
            for (i in 0 until ticks) {
                val x = gap * i
                val y0 = if (i % 10 == 0) top + 2.dp.toPx() else top + 7.dp.toPx()
                drawLine(
                    if (i < lit) color else track,
                    Offset(x, y0), Offset(x, size.height),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
            if (target != null) {
                val a = size.width * target.start
                val b = size.width * target.endInclusive
                val y = 1.dp.toPx()
                val foot = 6.dp.toPx()
                drawLine(needle, Offset(a, y), Offset(b, y), 1.dp.toPx())
                drawLine(needle, Offset(a, y), Offset(a, foot), 1.dp.toPx())
                drawLine(needle, Offset(b, y), Offset(b, foot), 1.dp.toPx())
            }
            if (f != null) {
                val x = (size.width * f).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
                drawLine(needle, Offset(x, top), Offset(x, size.height), 2.dp.toPx())
            }
        }
        if (start != null || end != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(start.orEmpty(), style = NoopType.telemetry, color = Palette.textSecondary)
                Text(end.orEmpty(), style = NoopType.telemetry, color = Palette.textSecondary)
            }
        }
    }
}

// MARK: - Source marks

/** Where a number comes from. The mark's shape carries the meaning, so it never relies on colour. */
enum class RexSource { MEASURED, CALCULATED, ESTIMATED, IMPORTED, UNAVAILABLE }

/** Circle measured, square calculated, dashed ring estimated, arrow imported, slash unavailable. */
@Composable
fun RexSourceMark(source: RexSource, modifier: Modifier = Modifier, color: Color = Palette.textSecondary) {
    Canvas(modifier.size(8.dp)) {
        val line = 1.25.dp.toPx()
        val r = size.minDimension / 2f
        when (source) {
            RexSource.MEASURED -> drawCircle(color, r * 0.85f)
            RexSource.CALCULATED -> drawRect(color, Offset(r * 0.2f, r * 0.2f), Size(r * 1.6f, r * 1.6f))
            RexSource.ESTIMATED -> drawCircle(
                color, r - line / 2f,
                style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 1.4.dp.toPx()))),
            )
            RexSource.IMPORTED -> {
                drawLine(color, Offset(r, 0f), Offset(r, r * 1.4f), line)
                drawLine(color, Offset(r * 0.4f, r * 0.8f), Offset(r, r * 1.4f), line)
                drawLine(color, Offset(r * 1.6f, r * 0.8f), Offset(r, r * 1.4f), line)
                drawLine(color, Offset(r * 0.2f, r * 2f), Offset(r * 1.8f, r * 2f), line)
            }
            RexSource.UNAVAILABLE -> {
                drawCircle(color, r - line / 2f, style = Stroke(line))
                drawLine(color, Offset(r * 0.35f, r * 1.65f), Offset(r * 1.65f, r * 0.35f), line)
            }
        }
    }
}

/** A source mark with its sentence, for example "Calculated on this phone". */
@Composable
fun RexSourceLine(source: RexSource, text: String, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(Metrics.space8), Alignment.CenterVertically) {
        RexSourceMark(source)
        Text(text, style = NoopType.footnote, color = Palette.textSecondary)
    }
}

/**
 * A value read against its scale: the number and unit, what it means, then a ruler with the value's place
 * on it. Used where a level on a known range is the point. [value] null shows a dash and an unlit ruler.
 */
@Composable
fun RexReadout(
    value: Double?,
    format: (Double) -> String,
    fraction: Float?,
    color: Color,
    modifier: Modifier = Modifier,
    unit: String? = null,
    meaning: String? = null,
    start: String? = null,
    end: String? = null,
    size: Float = 56f,
    live: Boolean = false,
) {
    val style = if (live) NoopType.live(size) else NoopType.number(size)
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Metrics.space8)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space8)) {
            if (value == null) {
                Text("—", style = style, color = Palette.textSecondary, modifier = Modifier.alignByBaseline())
            } else if (live) {
                Text(format(value), style = style, color = Palette.textPrimary, modifier = Modifier.alignByBaseline())
            } else {
                CountUpText(value, format, style = style, color = Palette.textPrimary, modifier = Modifier.alignByBaseline())
            }
            if (unit != null) {
                Text(unit, style = NoopType.subhead, color = Palette.textSecondary, modifier = Modifier.alignByBaseline())
            }
        }
        if (meaning != null) Text(meaning, style = NoopType.subhead, color = Palette.textSecondary)
        RexScaleRuler(fraction = if (value == null) null else fraction, color = color, start = start, end = end)
    }
}

// MARK: - Shared controls

/** A 48 dp icon button for headers, with no container. */
@Composable
fun RexIconButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .size(48.dp)
            .clip(RoundedCornerShape(Metrics.cornerSm))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Palette.textPrimary, modifier = Modifier.size(24.dp)) }
}

/** The date bar: previous day, the shown day, next day. The middle opens the caller's date picker. */
@Composable
fun RexDateBar(
    label: String,
    previousLabel: String,
    nextLabel: String,
    pickLabel: String,
    canGoNewer: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    canGoOlder: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Metrics.cornerSm))
            .background(Palette.surfaceInset)
            .border(Metrics.divider, Palette.hairline.copy(alpha = 0.5f), RoundedCornerShape(Metrics.cornerSm)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clickable(enabled = canGoOlder, role = Role.Button, onClick = onPrevious), Alignment.Center) {
            Icon(
                RexIcons.Back, previousLabel,
                tint = if (canGoOlder) Palette.textPrimary else Palette.textTertiary.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp),
            )
        }
        Box(
            Modifier
                .weight(1f)
                .height(48.dp)
                .then(if (onPick != null) Modifier.clickable(onClickLabel = pickLabel, role = Role.Button, onClick = onPick) else Modifier),
            Alignment.Center,
        ) {
            Text(label, style = NoopType.labelStrong, color = Palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(48.dp).clickable(enabled = canGoNewer, role = Role.Button, onClick = onNext),
            Alignment.Center,
        ) {
            Icon(
                RexIcons.Chevron, nextLabel,
                tint = if (canGoNewer) Palette.textPrimary else Palette.textTertiary.copy(alpha = 0.5f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** The filled accent card for the one thing to act on. */
@Composable
fun RexStatement(title: String, body: String?, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Metrics.cardRadius))
            .background(Palette.accent)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = NoopType.headline, color = Palette.onAccent)
        if (body != null) Text(body, style = NoopType.subhead, color = Palette.onAccent)
    }
}
