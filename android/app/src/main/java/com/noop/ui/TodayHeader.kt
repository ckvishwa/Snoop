package com.noop.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.BatteryUnknown
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noop.R
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * The top of Today: the day title with its actions, the date bar, and the device strip.
 *
 * Every control the previous header carried is still here. The title row holds quick add, customize and the
 * profile photo (settings). The date bar steps days and opens the picker. The strip carries the connection,
 * sync and battery states, opens Devices on a tap, and offers a scan only while the device is away.
 */
@Composable
internal fun TodayHeader(
    dayTitle: String,
    humanDate: String,
    selectedDay: LocalDate,
    selectedDayOffset: Int,
    deviceName: String?,
    connected: Boolean,
    battery: HeaderBatteryDisplay.State,
    sync: SyncChipState,
    scanning: Boolean,
    onRescan: (() -> Unit)?,
    onPickDay: (Int) -> Unit,
    onQuickActions: () -> Unit,
    onCustomize: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDevices: () -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    if (showPicker) TodayDatePicker(selectedDay, onPickDay) { showPicker = false }

    Column(verticalArrangement = Arrangement.spacedBy(Metrics.space12)) {
        val config = LocalConfiguration.current
        // The title takes its own line when the three actions would cut it.
        val titleAbove = config.screenWidthDp / config.fontScale < 270f
        val title: @Composable (Modifier) -> Unit = { m ->
            Text(
                dayTitle,
                style = NoopType.title1,
                color = Palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = m,
            )
        }
        if (titleAbove) title(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (titleAbove) Spacer(Modifier.weight(1f)) else title(Modifier.weight(1f))
            RexIconButton(RexIcons.Add, uiString(R.string.l10n_today_screen_quick_actions_e47e8042), onClick = onQuickActions)
            RexIconButton(RexIcons.Adjust, uiString(R.string.today_customize_title), onClick = onCustomize)
            val settings = uiString(R.string.l10n_today_screen_profile_and_settings_9b3d12f2)
            Box(
                Modifier
                    .size(Metrics.touchTarget)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenSettings)
                    .semantics { contentDescription = settings },
                contentAlignment = Alignment.Center,
            ) { ProfileAvatar(size = 32.dp) }
        }
        RexDateBar(
            label = humanDate,
            previousLabel = uiString(R.string.l10n_strand_components_previous_day_e2b6b0a1),
            nextLabel = uiString(R.string.l10n_strand_components_next_day_38f859dd),
            pickLabel = uiString(R.string.today_action_change_day),
            canGoNewer = selectedDayOffset > 0,
            onPrevious = { onPickDay(selectedDayOffset + 1) },
            onNext = { onPickDay((selectedDayOffset - 1).coerceAtLeast(0)) },
            onPick = { showPicker = true },
        )
        DeviceStrip(deviceName, connected, battery, sync, scanning, onRescan, onOpenDevices)
    }
}

@Composable
private fun DeviceStrip(
    deviceName: String?,
    connected: Boolean,
    battery: HeaderBatteryDisplay.State,
    sync: SyncChipState,
    scanning: Boolean,
    onRescan: (() -> Unit)?,
    onOpenDevices: () -> Unit,
) {
    val state = uiString(if (connected) R.string.recording_chip_title_connected else R.string.today_not_connected)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(Metrics.cornerSm))
                .clickable(role = Role.Button, onClick = onOpenDevices)
                .heightIn(min = Metrics.touchTarget)
                .padding(vertical = Metrics.space4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Metrics.space12),
        ) {
            Box(
                Modifier.size(8.dp).clip(CircleShape)
                    .background(if (connected) Palette.statusPositive else Palette.textTertiary),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(deviceName?.takeIf { it.isNotBlank() }, state).joinToString(" · "),
                    style = NoopType.labelStrong,
                    color = Palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                syncText(sync)?.let {
                    Text(it, style = NoopType.caption, color = Palette.textSecondary)
                }
            }
            BatteryReadout(battery)
        }
        if (onRescan != null) {
            val label = uiString(R.string.l10n_today_screen_scan_and_connect_40157030)
            Box(
                Modifier
                    .size(Metrics.touchTarget)
                    .clip(CircleShape)
                    .clickable(enabled = !scanning, role = Role.Button, onClick = onRescan)
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (scanning) Icons.Outlined.BluetoothSearching else Icons.Outlined.Bluetooth,
                    contentDescription = null,
                    tint = if (scanning) Palette.textTertiary else Palette.accent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** The sync state in words. Nothing on a true cold start, as before (#245). */
@Composable
private fun syncText(sync: SyncChipState): String? = when (sync) {
    is SyncChipState.Syncing -> {
        val chunks = uiPlural(R.plurals.sync_chip_chunks_count, sync.chunks, sync.chunks)
        val pages = sync.pagesBehind?.let { uiPlural(R.plurals.sync_chip_pages_behind_count, it, it) }
        if (pages != null) {
            uiString(R.string.l10n_today_screen_sync_chip_syncing_pages_desc_ad763b39, chunks, pages)
        } else {
            uiString(R.string.l10n_today_screen_sync_chip_syncing_desc_92daf60c, chunks)
        }
    }
    is SyncChipState.Synced ->
        uiString(R.string.l10n_today_screen_sync_chip_synced_desc_4d255944, sync.agoText)
    SyncChipState.ExperimentalLive ->
        uiString(R.string.l10n_today_screen_sync_chip_experimental_desc_3de06a70)
    SyncChipState.Hidden -> null
}

/** The active device's own battery, or an unknown glyph while it is offline or has not reported (#2208). */
@Composable
private fun BatteryReadout(battery: HeaderBatteryDisplay.State) {
    when (battery) {
        HeaderBatteryDisplay.State.NotActiveDevice -> Unit
        HeaderBatteryDisplay.State.Offline, HeaderBatteryDisplay.State.Pending -> Icon(
            Icons.AutoMirrored.Outlined.BatteryUnknown,
            contentDescription = uiString(R.string.today_strap_battery),
            tint = Palette.textTertiary,
            modifier = Modifier.size(20.dp),
        )
        is HeaderBatteryDisplay.State.Charge -> {
            val pct = battery.pct.coerceIn(0.0, 100.0).roundToInt()
            val label = uiString(
                if (battery.isRing) R.string.today_ring_battery_percent else R.string.today_strap_battery_percent, pct,
            )
            val tint = when {
                pct < 15 -> Palette.statusCritical
                pct < 35 -> Palette.statusWarning
                else -> Palette.textSecondary
            }
            Row(
                Modifier.semantics(mergeDescendants = true) { contentDescription = label },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Metrics.space4),
            ) {
                Icon(RexIcons.Battery, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Text(
                    uiString(R.string.l10n_today_screen_pct_ee63e247, pct.toString()),
                    style = NoopType.captionNumber,
                    color = Palette.textPrimary,
                )
            }
        }
    }
}

@Composable
private fun TodayDatePicker(selectedDay: LocalDate, onPickDay: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    DisposableEffect(selectedDay) {
        val cal = Calendar.getInstance().apply {
            set(selectedDay.year, selectedDay.monthValue - 1, selectedDay.dayOfMonth)
        }
        // Offsets count from the LOGICAL day (04:00 rollover), the anchor the Today resolver uses.
        val anchor = logicalDayNow()
        val dialog = DatePickerDialog(
            context,
            { _, year, month, day ->
                val picked = LocalDate.of(year, month + 1, day)
                onPickDay(ChronoUnit.DAYS.between(picked, anchor).toInt().coerceAtLeast(0))
                onDismiss()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH),
        ).apply {
            datePicker.maxDate = System.currentTimeMillis()
            setOnDismissListener { onDismiss() }
        }
        dialog.show()
        onDispose { runCatching { dialog.dismiss() } }
    }
}
