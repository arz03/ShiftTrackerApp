# Shift Hours

Track your working hours, see when you can leave and export a PDF timesheet. Manual tracking works offline on Android 8.0 and newer. No account required.

**[Download the latest Android app (.apk)](https://github.com/arz03/ShiftTrackerApp/releases/latest/download/ShiftHours.apk)** · [Release notes](https://github.com/arz03/ShiftTrackerApp/releases/latest)

![Shift Hours showing the daily timer, monthly timesheet and automatic workplace tracking with sample data](docs/preview.png)

## Get started

1. **Install.** Open the download on your phone and tap **Install**. If Android asks, allow installation from your browser for this download. You can turn that permission off afterwards.
2. **Start work.** Tap **Tap in** on Today. With the default 9-hour shift, a 9:00 am start gives you a 6:00 pm target. Tap **Tap out** when you finish to save your actual hours.
3. **Set your shift length.** Tap **9h** or the timer on Today. Enter hours and minutes, then tap **Save**. This updates your daily goal and target tap-out, even during a shift.
4. **Choose a widget.** Tap the widget icon on Today to preview **Classic**, **Focus**, **Twin Rings**, **Time Card** and **Compact**. Tap **Add**, or long-press your home screen and choose **Widgets → Shift Hours**.

<p align="center">
  <a href="https://raw.githubusercontent.com/arz03/ShiftTrackerApp/main/docs/widget.webp">
    <img src="docs/widget.webp" width="560" alt="Shift Hours home screen widget showing a 09:59 start, an 18:59 target tap-out, daily and weekly progress bars, and the Tap out button">
  </a>
</p>

## Your workweek

- **Today** shows progress toward your daily goal and 45 hours a week, Monday through Sunday. Breaks are included unless you tap out and back in.
- **Timesheet** lets you add missed shifts, tap a record to correct it and export completed hours as a PDF.
- **Auto tracking** is optional. Set your workplace and radius, then allow precise location and notifications. Check the recorded times if GPS is weak. You can always tap in and out manually.

## Choose a tracking mode

In **Auto tracking**, set your workplace, choose a mode and tap **Save & start monitoring**.

| Mode | How it works |
| --- | --- |
| **Balanced** (default) | Checks location briefly after a possible crossing. |
| **Battery Saver** | Relies on system arrivals and departures. Alerts can take a few minutes. |
| **High Accuracy** | Adjusts location checks based on distance and movement. Shows an ongoing notification. |

Balanced and Battery Saver use Google Play services. On Android 10 and newer, choose **Location → Allow all the time** for system geofences. If this is unavailable, the app can use adaptive foreground tracking.

**Work schedule** limits monitoring to selected days and hours. Overnight shifts are supported. An active shift keeps tracking awake until you tap out. **Motion detection** is optional and requires physical activity access on Android 10 and newer.

## Privacy and updates

Shifts and workplace settings stay on your phone. System geofences and optional motion detection use Google Play services. Shift Hours does not collect a route history. Opening Maps or sharing a PDF sends the selected information to the app you choose.

To update, install the latest APK over your current version. **Uninstalling clears your records.** Resume auto tracking after a restart or update if it shows as paused.

[Report a problem](https://github.com/arz03/ShiftTrackerApp/issues/new) · [Build and release guide](docs/BUILD.md)
