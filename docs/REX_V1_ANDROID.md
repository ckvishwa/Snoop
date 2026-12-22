# REX v1.0 on Android: screen migration report

REX v1.0 is the product branding and visual design of the Android app. It changes how existing screens look.
It does not change what is measured, how a score is computed, or how anything is stored.

The Android package stays `com.noop.whoop`, and `versionName` / `versionCode` keep their own sequence
(12.1.0 / 558 at the time of this change). Backup folders, preference keys, database names and Kotlin package
names also keep the NOOP spelling, because renaming them would lose user data.

## What did not change

- No file under `com.noop.ble`, `data`, `analytics`, `protocol`, `oura`, `collect` or `ingest` was edited.
- The Room schema is still version 42, and the generated schema matches the committed one.
- No navigation route was added or removed.
- Android only. Apple targets keep the existing design.

## Foundations

| Part | Where |
|---|---|
| Colour, type and spacing tokens, light and dark | `ui/PaletteTokens.kt`, `ui/Theme.kt` |
| Geist (interface) and IBM Plex Mono (data) | `res/font/`, licences in `assets/licenses/` |
| Tabler outline icons and the Charge, Rest and Effort marks | `ui/RexIcons.kt` |
| Contour field, tick dial, scale ruler, readout, date bar | `ui/RexVisuals.kt` |
| Shared charts and bars | `ui/Charts.kt`, `ui/LiquidPrimitives.kt` |
| Home screen widgets | `widget/WidgetTokens.kt` |

## Screens

"Seen" means the screen was opened in an Android 16 emulator with the demo flavor's synthetic data. It is a
layout check, not evidence that a sensor works.

| Screen | Change | Seen |
|---|---|---|
| Today | New header, date bar, device strip, Charge card with driver contour, Rest and Effort cards | Light, dark, narrow, large text |
| Charge breakdown | Score, labelled contour and reading guide added above the existing driver rows | Light, dark |
| Sleep | Night date bar at the top, new Rest readout, edit controls moved to the stages section | Light, dark, narrow, large text |
| Workouts | Effort readout, outline sport icons | Light |
| Trends | Week date bar, flat charts | Light, dark, narrow |
| Health | Neutral numerals on vital tiles | Light |
| Coach | Provider setup restyled. The conversation view needs a provider key and was not opened | Light, dark |
| Live | Heart-rate readout, disconnected state. Streaming state needs a strap | Light, dark |
| Stress, Intelligence, Explore | Readouts, range control moved under the heading | Light, dark |
| Compare, Insights, What Moves You, Coupled view, Vital Signs, Your Data Fused | Restyled through shared components | Light, except Coupled view (not opened) |
| Lab Book, Breathe, Intervals, Rhythm consent | Restyled, 48 dp actions | Light |
| Automations, Alarms, Notifications, Test Centre, Power saving | Restyled | Light |
| Settings, Data Sources, Apple Health, Backup & Sync, Devices, REX Limitations | Restyled and renamed | Light |
| Terms gate and onboarding | Renamed, contour artwork on Welcome | Light, all steps |
| Hydration, Coach settings, device wizard, live workout, live session, workout and vital detail, widgets | Restyled through shared components | Not opened |

## States

Loading, empty, calibrating, disconnected and error states keep their existing conditions. A missing Charge
shows a bare dashed baseline with the reason, never a number. Blood oxygen keeps its existing rules: imported
values on WHOOP 4.0, and an experimental reading that is off by default on 5.0 and MG.

## Deliberate differences

- Design proposals with no implementation behind them were left out: the typical-day line and sleep shading in
  Stress, Periods and Days in Compare, and grouped zones in Workouts.
- The tilt and slosh animation of the old gauges is gone, with `LiquidRender`, `LiquidSim` and `LiquidMotion`.
- The Today wordmark, and the hidden animation behind tapping it, were removed.
- The day-cycle background and the overlay bottom bar are now off unless the user has already chosen them.
- The Sleep sections keep their existing default order, so Sleep marks still come before the stage breakdown.
- Older release notes keep the NOOP name, as does the liability statement, which names the NOOP project.
