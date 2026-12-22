package com.noop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noop.R
import com.noop.analytics.Baselines
import com.noop.analytics.ChargeBaselines
import com.noop.analytics.ChargeDriver
import com.noop.analytics.ChargeDriverLabel
import com.noop.analytics.StrainScorer
import com.noop.data.DailyMetric
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Vital-detail keys the hero scores open (#1995). These are the keys `VitalDetailScreen`'s `when` accepts,
 * NOT the metricSeries keys: Rest's detail key is "rest" while the series underneath is "sleep_performance".
 * An unknown key renders an empty screen, so the pairing is pinned by `HeroRingMetricKeyTest`.
 */
internal const val HERO_CHARGE_METRIC_KEY = "recovery"
internal const val HERO_EFFORT_METRIC_KEY = "strain"
internal const val HERO_REST_METRIC_KEY = "rest"

/** The clockwise order of the Charge field, starting at the top. Fixed, so a shape means the same every day. */
private val CONTOUR_ORDER = listOf(
    ChargeDriverLabel.HEART_RATE_VARIABILITY,
    ChargeDriverLabel.RESTING_HEART_RATE,
    ChargeDriverLabel.SLEEP_QUALITY,
    ChargeDriverLabel.RESPIRATORY_RATE,
    ChargeDriverLabel.SKIN_TEMPERATURE,
)

/** The five side displacements for [drivers]. A driver the day does not have stays on the baseline. */
internal fun chargeContour(drivers: List<ChargeDriver>): List<Float> =
    if (drivers.isEmpty()) {
        emptyList()
    } else {
        CONTOUR_ORDER.map { label ->
            drivers.firstOrNull { it.label == label }?.let { RexContour.displacement(it.deltaPoints) } ?: 0f
        }
    }

/**
 * Today's three scores: Charge as the full-width card with its contour field, Rest and Effort beneath it.
 *
 * Only stored or live values are drawn. A day without a Charge keeps its reason: calibrating with the night
 * count, the last scored value with its date, or "No data" beside the bare dashed baseline.
 *
 * "Score visuals on Today" off swaps the contour and trend lines for plain scale rulers.
 */
@Composable
internal fun TodayScoreHero(
    day: DailyMetric?,
    restScore: Double?,
    chargeBaselines: ChargeBaselines.Resolved?,
    strainSpark: List<Double>,
    restSpark: List<Double>,
    recoveryCalibration: Int?,
    lastScoredCharge: LastCharge?,
    effortScale: EffortScale,
    liveTodayStrain: Double?,
    heroSourceLabel: String?,
    onScoreInfo: (ScoreSection) -> Unit,
    onChargeTap: () -> Unit,
    restPendingSync: Boolean,
    onOpenMetric: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visuals = remember { NoopPrefs.todayRingGauges(context) }
    // #1001: the shared rule, so this tile and the Key Metrics tile cannot disagree.
    val strain = StrainScorer.effectiveEffort(live = liveTodayStrain, stored = day?.strain)
    val outOf = if (effortScale == EffortScale.WHOOP) 21.0 else 100.0

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Metrics.space16)) {
        ChargeCard(
            day = day,
            drivers = remember(chargeBaselines, day) { recoveryChargeDrivers(chargeBaselines, day) },
            calibration = recoveryCalibration,
            carried = lastScoredCharge,
            visuals = visuals,
            sourceLabel = heroSourceLabel,
            onInfo = { onScoreInfo(ScoreSection.CHARGE) },
            onTap = onChargeTap,
        )
        val rest: @Composable (Modifier) -> Unit = { m ->
            ScoreTile(
                modifier = m,
                icon = RexIcons.MarkRest,
                label = uiString(R.string.today_metric_rest),
                color = Palette.restColor,
                value = restScore?.roundToInt()?.toString(),
                emptyText = if (day?.recovery != null) {
                    uiString(R.string.l10n_today_screen_needs_a_tracked_night_ccfd532a)
                } else {
                    null
                },
                caption = if (restPendingSync) uiString(R.string.l10n_today_screen_pending_sync_cbe01f9e) else null,
                fraction = restScore?.let { (it / 100.0).toFloat() },
                spark = restSpark,
                visuals = visuals,
                onInfo = { onScoreInfo(ScoreSection.REST) },
                section = ScoreSection.REST,
                onTap = onOpenMetric?.let { open -> { open(HERO_REST_METRIC_KEY) } },
            )
        }
        val effort: @Composable (Modifier) -> Unit = { m ->
            val target = optimalFractionRange(day?.recovery)
            ScoreTile(
                modifier = m,
                icon = RexIcons.MarkEffort,
                label = uiString(R.string.today_metric_effort),
                color = Palette.effortColor,
                value = strain?.let { UnitFormatter.effortValue(it, effortScale) }?.let { effortText(it, effortScale) },
                caption = target?.let {
                    uiString(
                        R.string.today_effort_target,
                        (it.start * outOf).roundToInt().toString(),
                        (it.endInclusive * outOf).roundToInt().toString(),
                    )
                },
                fraction = strain?.let { (UnitFormatter.effortValue(it, effortScale) / outOf).toFloat() },
                target = target,
                spark = strainSpark,
                visuals = visuals,
                onInfo = { onScoreInfo(ScoreSection.EFFORT) },
                section = ScoreSection.EFFORT,
                onTap = onOpenMetric?.let { open -> { open(HERO_EFFORT_METRIC_KEY) } },
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Two tiles only when each keeps at least 156 dp, otherwise a single column.
            if ((maxWidth - Metrics.space16) / 2 >= 156.dp) {
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(Metrics.space16),
                ) {
                    rest(Modifier.weight(1f).fillMaxHeight())
                    effort(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(Metrics.space16)) {
                    rest(Modifier)
                    effort(Modifier)
                }
            }
        }
    }
}

private fun effortText(value: Double, scale: EffortScale): String =
    if (scale == EffortScale.WHOOP) String.format(Locale.getDefault(), "%.1f", value) else value.toInt().toString()

/** Hero numerals follow the "Gauge numerals" setting. Only the weight may depend on it, never the size. */
@Composable
private fun heroNumeral(style: TextStyle): TextStyle =
    if (AppearancePrefs.gaugeNumerals == GaugeNumeralStyle.SOFT) style.copy(fontWeight = FontWeight.Medium) else style

@Composable
private fun ChargeCard(
    day: DailyMetric?,
    drivers: List<ChargeDriver>,
    calibration: Int?,
    carried: LastCharge?,
    visuals: Boolean,
    sourceLabel: String?,
    onInfo: () -> Unit,
    onTap: () -> Unit,
) {
    val recovery = day?.recovery
    val shownCarry = if (recovery == null && calibration == null) carried else null
    val value = recovery ?: shownCarry?.value
    val label = uiString(R.string.today_metric_charge)
    val tapLabel = uiString(R.string.today_action_see_what_shaped, label)
    NoopCard(
        modifier = Modifier
            .clip(RoundedCornerShape(Metrics.cardRadius))
            .clickable(onClickLabel = tapLabel, role = Role.Button, onClick = onTap),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space8)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val field = if (maxWidth < 296.dp) 112.dp else 148.dp
                // Beside the number while the text keeps 125 dp at the reader's text size, below it otherwise.
                val beside = (maxWidth - field) / LocalDensity.current.fontScale >= 125.dp
                val words: @Composable (Modifier) -> Unit = { m ->
                    Column(m, verticalArrangement = Arrangement.spacedBy(Metrics.space4)) {
                        ScoreHeading(RexIcons.MarkCharge, label, Palette.chargeColor, ScoreSection.CHARGE, onInfo)
                        if (value != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space8)) {
                                Text(
                                    value.roundToInt().toString(),
                                    style = heroNumeral(NoopType.display()),
                                    color = if (shownCarry != null) Palette.textSecondary else Palette.textPrimary,
                                    modifier = Modifier.alignByBaseline(),
                                )
                                Text(
                                    uiString(R.string.today_score_out_of, "100"),
                                    style = NoopType.subhead,
                                    color = Palette.textSecondary,
                                    modifier = Modifier.alignByBaseline(),
                                )
                            }
                            Text(
                                shownCarry?.caption ?: synthesisWord(value),
                                style = NoopType.subhead,
                                color = Palette.textSecondary,
                            )
                        } else {
                            Text(
                                if (calibration != null) {
                                    uiString(R.string.l10n_today_screen_calibrating_37c2c9bd)
                                } else {
                                    uiString(R.string.today_no_data)
                                },
                                style = NoopType.title2,
                                color = Palette.textPrimary,
                            )
                            if (calibration != null) {
                                Text(
                                    uiString(
                                        R.string.l10n_today_screen_calibratingnights_of_baselines_minnightsseed_3b76e55c,
                                        calibration, Baselines.minNightsSeed,
                                    ),
                                    style = NoopType.subhead,
                                    color = Palette.textSecondary,
                                )
                            }
                        }
                    }
                }
                val contour: @Composable () -> Unit = {
                    if (visuals) {
                        RexDriverField(
                            displacements = chargeContour(drivers),
                            revealKey = day?.day.takeIf { drivers.isNotEmpty() },
                            modifier = Modifier.size(field),
                        )
                    }
                }
                if (beside) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        words(Modifier.weight(1f))
                        contour()
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space12)) {
                        words(Modifier.fillMaxWidth())
                        contour()
                    }
                }
            }
            if (!visuals) {
                RexScaleRuler(
                    fraction = value?.let { (it / 100.0).toFloat() },
                    color = Palette.chargeColor,
                    start = "0",
                    end = "100",
                )
            }
            if (sourceLabel != null) {
                Text(
                    uiString(R.string.l10n_today_screen_source_herosourcelabel_d3363687, sourceLabel),
                    style = NoopType.caption,
                    color = Palette.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun ScoreHeading(icon: ImageVector, label: String, color: Color, section: ScoreSection, onInfo: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Metrics.space8))
        Text(
            label,
            style = NoopType.labelStrong,
            color = Palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        ScoreInfoButton(section, onInfo)
    }
}

@Composable
private fun ScoreTile(
    icon: ImageVector,
    label: String,
    color: Color,
    value: String?,
    fraction: Float?,
    spark: List<Double>,
    visuals: Boolean,
    section: ScoreSection,
    onInfo: () -> Unit,
    onTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    emptyText: String? = null,
    caption: String? = null,
    target: ClosedFloatingPointRange<Float>? = null,
) {
    val openLabel = uiString(R.string.today_action_open_detail, label)
    NoopCard(
        modifier = modifier.then(
            if (onTap != null) {
                Modifier
                    .clip(RoundedCornerShape(Metrics.cardRadius))
                    .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onTap)
            } else {
                Modifier
            },
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space4)) {
            ScoreHeading(icon, label, color, section, onInfo)
            if (value != null) {
                Text(value, style = heroNumeral(NoopType.display(36f)), color = Palette.textPrimary, maxLines = 1)
            } else {
                Text(
                    emptyText?.replaceFirstChar { it.titlecase(Locale.getDefault()) } ?: uiString(R.string.today_no_data),
                    style = NoopType.headline,
                    color = Palette.textSecondary,
                )
            }
            if (caption != null) Text(caption, style = NoopType.caption, color = Palette.textSecondary)
            if (!visuals) {
                RexScaleRuler(fraction = fraction, color = color, target = target)
            } else if (spark.size >= 2) {
                Box(Modifier.padding(top = Metrics.space8)) {
                    Sparkline(spark, Modifier.fillMaxWidth().height(32.dp), color)
                }
            }
        }
    }
}

/**
 * The head of the Charge breakdown: the score the reader tapped, then its contour field with every side
 * named, then how to read it. [value] and [drivers] come from the same stored row as the Today card, so the
 * two can never disagree. A day without a Charge renders nothing; the Today card already gives the reason.
 */
@Composable
internal fun ChargeBreakdownHero(value: Double?, caption: String?, drivers: List<ChargeDriver>) {
    if (value == null) return
    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space12)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Metrics.space8)) {
            Text(
                value.roundToInt().toString(),
                style = heroNumeral(NoopType.display()),
                color = if (caption != null) Palette.textSecondary else Palette.textPrimary,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                uiString(R.string.today_score_out_of, "100"),
                style = NoopType.subhead,
                color = Palette.textSecondary,
                modifier = Modifier.alignByBaseline(),
            )
        }
        Text(caption ?: synthesisWord(value), style = NoopType.subhead, color = Palette.textSecondary)
        if (drivers.isNotEmpty()) {
            LabelledChargeField(drivers)
            Column(verticalArrangement = Arrangement.spacedBy(Metrics.space4)) {
                Text(uiString(R.string.charge_field_how_to_title), style = NoopType.labelStrong, color = Palette.textPrimary)
                Text(uiString(R.string.charge_field_how_to_body), style = NoopType.footnote, color = Palette.textSecondary)
            }
        }
    }
}

/** The contour with its five sides named, in [CONTOUR_ORDER]: the first above it, two down each flank. */
@Composable
private fun LabelledChargeField(drivers: List<ChargeDriver>) {
    val field = 176.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        FieldLabel(uiString(R.string.today_metric_hrv))
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).height(field)) {
                FieldLabel(uiString(R.string.timeline_metric_skin_temp), Modifier.align(BiasAlignment(1f, -0.5f)), TextAlign.End)
                FieldLabel(uiString(R.string.l10n_today_screen_respiratory_1cd8c175), Modifier.align(BiasAlignment(1f, 0.9f)), TextAlign.End)
            }
            RexDriverField(displacements = chargeContour(drivers), modifier = Modifier.size(field))
            Box(Modifier.weight(1f).height(field)) {
                FieldLabel(uiString(R.string.l10n_today_screen_resting_hr_26677094), Modifier.align(BiasAlignment(-1f, -0.5f)))
                FieldLabel(uiString(R.string.l10n_today_screen_sleep_3cac34e6), Modifier.align(BiasAlignment(-1f, 0.9f)))
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    Text(text, style = NoopType.caption, color = Palette.textSecondary, textAlign = align, modifier = modifier)
}
