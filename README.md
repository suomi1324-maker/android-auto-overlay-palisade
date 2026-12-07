# Android Auto Overlay for Palisade

**English** · [한국어](README.ko.md)

Shows your car's status as a small widget on top of Android Auto.

![Widget pages in English](docs/pages-en.png)

![Status widget example](docs/preview.png)

![Choosing the line for each item](docs/lines.png)

![Text colour, background colour, transparency and window size](docs/style.png)

![Warning popup](docs/alert.png)

![Settings in tabs with text size per line](docs/settings.png)

_Example images: the background is a simplified drawing of the Android Auto screen, and the box is this app's status widget. Numbers are sample values. The older images show the Korean interface; English can be chosen in the settings since 0.3.19._

A NEMESIS package for the Gen5W head unit (Android 4.4, Hyundai Palisade LX2 with NEMESIS installed) that draws a **small vehicle status window over the Android Auto screen**.

## Features

- **Vehicle values**: range, fuel (estimated from range), A/C set temperature, outside temperature, coolant temperature, engine RPM, 12V battery, gear P/R/N/D, speed, drive mode, parking brake, seat heating/ventilation, odometer, trip distance and times.
- **Warnings**: seat belt, low fuel, washer fluid, open windows, urea (DEF), tyre pressure, engine oil, DPF regeneration. A new warning also pops up in the middle of the screen for 5 seconds, and DPF regeneration can be announced by voice.
- **Optional Bluetooth OBD (ELM327, read-only)**: boost, fuel rate, intake temperature, instant economy, load, throttle, MAF, rail pressure, EGR, ECU voltage, torque, DPF and exhaust temperature, ATF temperature, tyre pressures and temperatures, 12V battery health/charge, DPF record (distance since regeneration, differential pressure, regeneration count), fuel temperature, crank torque, and the gear number from the engine ECU when the car provides it. Put the adapter's address in `palisade-obd.conf` (`mac=...`) on the USB stick.
- **Widget pages (1-3)**: give every item a page and a line (big line, line 2, line 3 or off; up to 3 values per line) and flip pages with the ◀ ▶ buttons under the widget. Warnings show on every page.
- **Themes**: Default, Glass, Ring gauge, One-line capsule, Cluster, Tiles and Stock, plus text and background colour, transparency (0-100%), window size (60-140%), text size per line, a draggable position and small extra widgets.
- **Language**: 한국어 (default) or English, under Settings → Basic → Language. Spoken alerts stay in Korean.

Tap the widget to shrink/enlarge it, drag it to move it, and long-press it to open the settings.

The app only **reads** values from the stock vehicle services and the OBD adapter and never changes any vehicle setting. OBD commands are limited to an allowlist of adapter setup, Mode 01 current values and a few read-only manufacturer data requests (`22` reads). Vehicle values are exchanged only inside the head unit (127.0.0.1) and are never sent anywhere else. **No data is sent to the internet or to any server**: OBD check results, drive logs and diagnostic logs are stored only on the head unit and your USB stick, and the developer collects no user data. The one exception to read-only is the trouble-code clear, which runs only when you press it yourself in Settings → Advanced.

## Layout

| Folder | Contents |
| --- | --- |
| `collector/` | Collector running as root (app_process). Calls only argument-free getters and status callbacks of the stock binder services |
| `app/` | Widget app (API 19): overlay window and settings screen |
| `obd/` | Bluetooth OBD reader: one-off check report and live values, with a command allowlist |
| `package/` | NEMESIS 1.1 package definition and install/uninstall scripts |
| `hmgapi-shortcut/` | HMG-API mod adding a stock-menu and star (★) button shortcut. Ships inside the widget package and is installed with it when HMG-API is present |
| `aa-nav-recon/` | Read-only recon package for finding where Android Auto turn-by-turn guidance arrives inside the head unit. Records logs during guidance and copies the results, plus copies of related system files for analysis, to USB. Sends nothing to the cluster, HUD or vehicle modules |
| `test/` | Tests that run on a PC against fake vehicle services |

## Install

**Step-by-step installation, usage and Bluetooth OBD2 adapter setup: [docs/INSTALL.md](docs/INSTALL.md).**

Unzip `palisade-aawidget-usb-<version>.zip`, copy its contents to the root of a FAT32 USB stick and plug it in; NEMESIS installs it. `palisade.aawidget-<version>.zip` is the bare package for the NEMESIS package portal.

## Build

GitHub Actions builds every push. The APK signing key is not in the repository; Actions reads it from the `APK_SIGN_KEY_PEM` secret. To build yourself, make your own key, pass it with `SIGN_KEY=key.pem sh build.sh`, and replace `sign/release-cert.pem` with that key's certificate. (With a different key, uninstall the existing install before installing yours.)

## Disclaimer

This is an unofficial modification. Behaviour may differ between cars and head unit software versions, and you use it at your own risk. Do not operate it while driving.

## Version numbers

1.0.0 is the first public version. The last digit runs from 1 to 9; after 9 the middle digit goes up (1.0.9 is followed by 1.1.0). Changes are listed in [docs/release-notes.md](docs/release-notes.md).
