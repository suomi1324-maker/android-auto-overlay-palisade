# 5W AA/CarPlay Widget — Hyundai Palisade OBD2 · DPF · TPMS widget for Android Auto & CarPlay

**Keywords:** Android Auto, CarPlay, OBD2, ELM327 Bluetooth, DPF soot / regeneration alert, TPMS tyre pressure, climate popup, drive mode, warning lights, diesel, Hyundai, Kia, Palisade LX2, Gen5W head unit, NEMESIS

**English** · [한국어](README.ko.md)

A NEMESIS package for the Gen5W head unit (Android 4.4) in the Hyundai Palisade LX2. It draws a **small vehicle status widget on top of Android Auto and CarPlay**, with values from the car's own services and, optionally, a Bluetooth OBD2 adapter.

> 🛒 **Bluetooth OBD2 adapter:** [buy on Coupang](https://coupa.ng/cr7KrS)  
> 🛒 **OBD Y-splitter cable:** [buy on Coupang](https://link.coupang.com/a/jKcc4qM3OK)  
> _These are Coupang Partners affiliate links; buying through them earns the developer a small commission, which goes toward equipment for developing this app. (이 포스팅은 쿠팡 파트너스 활동의 일환으로, 이에 따른 일정액의 수수료를 제공받습니다. 이 링크로 구매하시면 개발자에게 소정의 수익이 생기며, 이 수익은 앱 개발 장비 구입에 쓰입니다.)_

Current version: **1.4.9** · [Releases](../../releases) · [Installation guide](docs/INSTALL.md) · [Changes](docs/release-notes.md)

![Digital theme over Android Auto](docs/images/en/preview.png)

![Drive-mode colours](docs/images/en/drive-modes.png)

![Climate popup: strip, half screen, full screen](docs/images/en/climate-popup.png)

![Tyre pressure cell](docs/images/en/tpms.png)

![Warnings and DPF regeneration prediction](docs/images/en/alerts.png)

![Settings](docs/images/en/settings.png)

_The images are drawings of the real screens. The background stands in for Android Auto and the numbers are sample values._

## What it shows

### Vehicle values (no adapter needed)
Range, fuel level (estimated from range, with a "full tank" calibration), driver and passenger set temperature, outside temperature, coolant temperature, engine RPM, 12 V battery, gear P/R/N/D, speed, drive mode (Comfort / Eco / Sport / Smart), parking brake, recirculation or fresh air, A/C, AUTO, SYNC, odometer, trip distance and drive time.

### Warnings
Seat belt, low fuel, washer fluid, open windows, urea (DEF), tyre pressure, engine oil and DPF regeneration. A new warning also opens a popup in the middle of the screen; DPF regeneration can be announced by voice.

### Bluetooth OBD2 values (optional, read-only)
Boost, fuel rate, intake temperature, instant economy, engine load, throttle, air flow, rail pressure, EGR, ECU voltage, torque, exhaust and DPF temperatures, DPF soot load and differential pressure, distance since regeneration, regeneration count, transmission oil temperature, tyre pressures and temperatures, 12 V battery health and charge, fuel temperature and the engine ECU's gear number.

> 🛒 **Bluetooth OBD2 adapter:** [buy on Coupang](https://coupa.ng/cr7KrS)  
> 🛒 **OBD Y-splitter cable:** [buy on Coupang](https://link.coupang.com/a/jKcc4qM3OK)  
> _These are Coupang Partners affiliate links; buying through them earns the developer a small commission, which goes toward equipment for developing this app. (이 포스팅은 쿠팡 파트너스 활동의 일환으로, 이에 따른 일정액의 수수료를 제공받습니다. 이 링크로 구매하시면 개발자에게 소정의 수익이 생기며, 이 수익은 앱 개발 장비 구입에 쓰입니다.)_

- **Tyre pressure** differs between Hyundai and Kia models, so six read-only routes are tried in turn: data IDs `22 C00B` and `22 C002`, each at the BCM (7A0), the IBU (770) and broadcast (7DF). The first route that answers is remembered, so the next start reads it directly. Other manufacturer values (`22` reads) are found the same way; values the car never answers are hidden.
- **DPF regeneration prediction (diesel)**: the soot level at each of the last three regenerations is learned automatically. When the soot load gets close to that average, you get a voice message, a popup and a warning line ("DPF regeneration soon"). Each of the three can be switched off, and the average can be reset under *Check · Diagnose*.

## Layout and look

- **Up to five lines, four items per line**: a big line plus lines 2 to 5. Every item gets a page (up to three pages, flipped with ◀ ▶) and a line.
- **Drag to arrange**: in *Widget items*, long-press an item and drag it to change its order or move it to another line.
- **14 themes**, including **Digital**: very thin large numerals, labels above values, a glow line along the top, thin gauges (fuel, battery, coolant) and trend lines (economy), and two-row chips on lines 2 to 5.
- **Drive-mode colours**: the glow line, labels, gauges and trend lines take the colour of the current drive mode (Comfort blue, Eco green, Sport red, Smart purple by default). Each colour can be changed, or the feature turned off.
- Text and background colour, transparency (0–100 %), window size, text size per line, width to fit Android Auto's media card, and small extra widgets.
- **Language**: the settings screen and the widget text each have their own language (Korean or English). Spoken alerts are in Korean.

## Popups

- **Climate popup**: opens when the climate settings change and shows both temperatures, fan level, air direction, recirculation or fresh air, AUTO, A/C, SYNC and defrost. Choose strip, half screen or full screen. Tap it, or the climate or A/C cell, to open the **climate control panel**: driver temperature, fan, vent mode, AUTO, A/C, recirculation or fresh air, front defog and off.
- **Warning popup**, **DPF popup**, **section control and speed camera** (from the stock navigation) and **media popup**.
- Every popup's position and display time can be changed; time 0 keeps it on screen.

## Using it

| Action | Result |
| --- | --- |
| Tap the widget | Small / large |
| Drag the widget | Move it |
| Long-press the widget | Open settings |
| ◀ ▶ under the widget | Change page |

Settings has seven sections in a scrollable side menu: **Vehicle · OBD**, **Widget items**, **Popups**, **Small widgets**, **Look**, **General** and **Check · Diagnose**.

## Read-only and privacy

- The app only **reads** values from the stock vehicle services and the OBD adapter and does not change vehicle settings on its own. The one exception is **climate control**: a tap in the climate control panel sends that one command through the stock climate service. Turn it off in *Popups → 공조 조작* (Climate control). OBD commands are limited to an allowlist: adapter setup, Mode 01 current values and read-only manufacturer requests (`22`). The only exception is *clear trouble codes*, which runs only when you press it.
- Values are exchanged only inside the head unit (127.0.0.1). **The app sends nothing to the internet or to any server.** OBD reports and diagnostic logs are saved only on the head unit and your USB stick.
- **A log report is sent only if you send it yourself.** Scan the QR in Settings → Diagnostics → Log report with your phone: you see the contents first, and only pressing Send saves them to the developer's Google Drive. They are used only to fix bugs and deleted after 7 days. The VIN, OBD address and PIN, and location are removed when the QR is made.

## Vehicle status for other packages

The collector publishes everything it reads, so other NEMESIS packages can use it without reading the car themselves:

- File: `/data/local/tmp/nemesis/vstatus.json` (flat JSON, written atomically, readable by all)
- Socket: `127.0.0.1:47828` (connect and read the same JSON)

Field list: [docs/vstatus-bridge.md](docs/vstatus-bridge.md).

## Install

**Step by step, including the Bluetooth OBD2 adapter: [docs/INSTALL.md](docs/INSTALL.md).**

In short: unzip `palisade-aawidget-usb-<version>.zip` to the root of a FAT32 USB stick and plug it in; NEMESIS installs it. `palisade.aawidget-<version>.zip` is the bare package for the NEMESIS package portal. Updating keeps your settings.

## Repository layout

| Folder | Contents |
| --- | --- |
| `collector/` | Collector running as root (app_process). Calls only argument-free getters and status callbacks of the stock binder services, and publishes the vehicle status bridge |
| `app/` | Widget app (API 19): overlay, popups and settings |
| `obd/` | Bluetooth OBD reader: one-off check report and live values, with a command allowlist |
| `package/` | NEMESIS 1.1 package definition and install/uninstall scripts |
| `hmgapi-shortcut/` | HMG-API mod adding a stock-menu and star (★) button shortcut, installed with the widget when HMG-API is present |
| `test/` | Tests that run on a PC against fake vehicle services |

## Build

GitHub Actions builds and signs every push. The signing key is not in the repository; Actions reads it from the `APK_SIGN_KEY_PEM` secret. To build yourself, make your own key, run `SIGN_KEY=key.pem sh build.sh`, and replace `sign/release-cert.pem` with your key's certificate. An APK signed with a different key needs the existing install removed first.

## Version numbers

1.0.0 is the first public version. The last digit runs from 1 to 9; after 9 the middle digit goes up (1.2.9 → 1.3.0). Every change is listed in [docs/release-notes.md](docs/release-notes.md).

## Disclaimer

This is an unofficial modification. Behaviour may differ between cars and head unit software versions, and you use it at your own risk. Do not operate it while driving.
