# Android Auto Overlay for Palisade

Shows your car's status as a small widget on top of Android Auto.

![Status widget example](docs/preview.png)

![Choosing the line for each item](docs/lines.png)

![Text colour, background colour, transparency and window size](docs/style.png)

![Warning popup](docs/alert.png)

![Settings in tabs with text size per line](docs/settings.png)

_Example images: the background is a simplified drawing of the Android Auto screen, and the box in the top-right corner is this app's status widget. On-screen labels are in Korean because the app's interface is Korean._

A NEMESIS package for the Gen5W head unit (Android 4.4, Hyundai Palisade LX2 with NEMESIS installed) that draws a **small vehicle status window over the Android Auto screen**.

- Range, fuel (estimated from range), A/C set temperature, outside temperature, coolant temperature, engine RPM, 12V battery, gear P/R/N/D, speed, parking brake, seat heating/ventilation, odometer.
- Warnings: seat belt, low fuel, washer fluid, open windows, urea (DEF), tyre pressure, engine oil. A new warning also pops up in the middle of the screen for 5 seconds.
- Optional Bluetooth OBD values from an ELM327 adapter (read-only): boost, fuel flow, intake temperature, instant fuel economy, engine load, throttle, MAF, fuel rail pressure, EGR, ECU voltage, torque, DPF and exhaust temperature. Put the adapter's address in `palisade-obd.conf` (`mac=...`) on the USB stick.
- Pick the line for every item (big line, line 2, line 3 or off; at most 3 items per line).
- Text and background colour, background transparency (0–100%), window size presets (60–140%), text size per line, and a position you can drag. Long-press the widget to open the settings.

The app only **reads** values from the stock vehicle services and the OBD adapter and never changes any vehicle setting. OBD commands are limited to an allowlist of adapter setup and Mode 01 current-value requests. Vehicle values are exchanged only inside the head unit (127.0.0.1) and are never sent anywhere else.

## Layout

| Folder | Contents |
| --- | --- |
| `collector/` | Collector running as root (app_process). Calls only argument-free getters and status callbacks of the stock binder services |
| `app/` | Widget app (API 19): overlay window and settings screen |
| `package/` | NEMESIS 1.1 package definition and install/uninstall scripts |
| `hmgapi-shortcut/` | HMG-API mod adding a stock-menu and star (★) button shortcut. Ships inside the widget package and is installed with it when HMG-API is present |
| `test/` | Tests that run on a PC against fake vehicle services |

## Build

GitHub Actions builds every push. Unzip `palisade-aawidget-usb.zip`, copy its contents to the root of a FAT32 USB stick, and NEMESIS installs it. `palisade.aawidget-<version>.zip` is the bare package for uploading to the NEMESIS package portal.

The APK signing key is not in the repository; Actions reads it from the `APK_SIGN_KEY_PEM` secret. To build yourself, make your own key, pass it with `SIGN_KEY=key.pem sh build.sh`, and replace `sign/release-cert.pem` with that key's certificate. (With a different key, uninstall the existing install before installing yours.)

## Disclaimer

This is an unofficial modification. Behaviour may differ between cars and head unit software versions, and you use it at your own risk. Do not operate it while driving.

## Version numbers

The last digit of `0.x.y` runs from 1 to 9; after 0.2.9 comes 0.3.0.
