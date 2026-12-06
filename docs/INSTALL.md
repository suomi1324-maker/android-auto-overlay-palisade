# Installation and usage

**English** · [한국어](INSTALL.ko.md)

This guide is for Android Auto Overlay for Palisade 1.0.0 (the 1.0.1 beta option is in 4-6).

## 1. What you need

| Item | Notes |
| --- | --- |
| Car | Hyundai Palisade LX2 with a Gen5W head unit (Android 4.4) |
| NEMESIS | NEMESIS must already be installed on the head unit. This app installs as a NEMESIS package. |
| USB stick | Formatted FAT32. Leave it plugged in after installing: OBD check results are saved to it. |
| Bluetooth OBD2 adapter (optional) | ELM327-compatible, **Bluetooth Classic (SPP)**. For example OBDLink, Vgate iCar or vLinker: names containing OBD, ELM, Vgate or vLinker. Bluetooth LE-only and Wi-Fi adapters do not work for the widget's live values. |

Without an OBD adapter the overlay still works with the car's own values (range, outside temperature, gear, warnings and so on). The adapter is needed only for extra values such as boost, DPF and tyre pressure.

## 2. Installing the overlay

1. Download `palisade-aawidget-usb-<version>.zip` from the GitHub release.
2. Unzip it to the **root of the USB stick**. The root must look like this:
   ```
   NEMESIS.data
   packages/palisade.aawidget.zip
   ```
3. Start the car (or switch to IGN ON) and wait for the head unit to finish booting, then plug in the USB stick. NEMESIS finds the package and installs it. Follow the NEMESIS prompts on screen.
4. When it is done, a "안드로이드 오토 상태 창 설치됨" (installed) notice appears. If HMG-API is installed, an "AA 차량 상태 창" shortcut is also added to the stock menu.
5. Start Android Auto. The overlay appears on top of it.

Updating works the same way. Your settings (items, lines, size, position) are kept.

Removing: remove "Palisade 안드로이드 오토 상태 창" in the NEMESIS package manager.

## 3. Using the overlay

| Action | Result |
| --- | --- |
| Tap the widget | Small / large |
| Drag the widget | Move it |
| Long-press the widget | Open settings |
| ◀ ▶ under the widget | Change page (when you use 2 or 3 pages) |

Settings has four tabs. Switch the language to English in the first tab under "언어 / Language".

- **Default**: language (한국어/English), display mode, theme, widget width (fit to media panel), number of pages, fuel settings.
- **Items**: only the items that are on, page by page. Pick a line (large, second, third) for each, or ✕ to turn it off. "+ Add item" adds items; "Turn all items off" clears everything so you can turn on just the ones you want.
- **Look**: text colour, background colour, transparency, window size, text size per line.
- **Advanced**: OBD check, clear trouble codes, event recording, voice alerts.

To fit the widget over Android Auto's media panel, set "Widget width" in the Default tab to the panel's width and drag the widget over the top of the media card. The playback controls below stay visible.

## 4. Connecting a Bluetooth OBD2 adapter

### 4-1. Find the adapter's address

You need the adapter's Bluetooth address (MAC, in the form `00:11:22:33:44:55`). Use whichever is easiest:

- The address printed on the adapter or its box.
- On an Android phone, with the adapter plugged into the car: Bluetooth scan, then tap the adapter's name to see its address (or use the device list of an app such as "Serial Bluetooth Terminal").
- The device information screen in the adapter maker's app.

If the adapter's name contains OBD, ELM, Vgate, vLinker or iCar, it can be found without the address, but writing the address is more reliable.

> **From 1.0.1 beta**: instead of the USB file you can use Settings → Advanced → **OBD adapter (Bluetooth)**. "Search for adapter (~20 s)" lists nearby devices (★ = looks like an OBD adapter); tap one to choose it, or use "Enter address" to type the MAC. The chosen address is used before the USB config file. Then press "Run OBD check" once (4-3) to pair. With this, 4-2 is only needed when the PIN is not 1234 or 0000.

### 4-2. Create the config file

Create a text file named `palisade-obd.conf` in the root of the USB stick:

```
mac=00:11:22:33:44:55
pin=1234
```

- `mac=`: the adapter address from 4-1.
- `pin=`: the adapter's pairing PIN. Most use `1234` or `0000`. If left empty, 1234 and then 0000 are tried.
- The other keys (`scan`, `ble`, `pair`, `way`, `widget`) are normally not needed. `widget=no` turns off only the widget's live OBD reading. A commented example is in the package at `obd/conf/palisade-obd.conf.sample`.

This file contains your adapter's address: do not share the USB stick's contents or upload the file.

### 4-3. First connection (pairing)

1. Park and **start the engine** (values such as DPF and tyres need the engine running).
2. Plug the adapter into the OBD2 port under the driver's side of the dashboard. Check that its light comes on.
3. **Turn off Bluetooth on your phone, or disconnect the phone from the adapter.** The adapter accepts only one device at a time; if a phone OBD app is connected, the head unit cannot connect.
4. Make sure the head unit's Bluetooth is on.
5. With the USB stick holding `palisade-obd.conf` plugged in, long-press the widget to open settings, then **Advanced → Run OBD check**.
6. Wait 1 to 5 minutes. The checker finds the adapter, pairs with the PIN, and reads supported PIDs, current values and fault codes once. A "OBD 점검: …" notice appears when it is done.
7. Results are saved on the USB stick in `palisade-obd/obd-<date-time>/`. Addresses are partly masked.

### 4-4. Live values in the widget

1. In settings → **Items → + Add item**, turn on items from the "OBD engine", "Tyres · battery" and "DPF · DEF" groups (for example boost, DPF soot load, tyre pressure, transmission oil temperature).
2. After pairing, the overlay connects to the adapter by itself every time you start the car. No button is needed.
3. The widget's OBD status text tells you the connection state:

| Status | Meaning and what to do |
| --- | --- |
| OBD: connected | Working |
| OBD: connecting to adapter | Wait a moment |
| OBD: can't reach the adapter | Check the engine and adapter power, turn off phone Bluetooth, unplug and replug the adapter |
| OBD: adapter connected, no reply from the car | Engine off, or the adapter is not fully seated |
| OBD: the check package is using the adapter | An OBD check is running; live reading resumes by itself |
| OBD: off in settings | Remove `widget=no` from `palisade-obd.conf` |
| OBD: adapter unknown | Put `mac=` in `palisade-obd.conf` on the USB stick and run the OBD check once |

### 4-5. Clearing trouble codes (optional, manual only)

Clearing trouble codes is the only clear command this app ever sends to the car, and only when you press it yourself.

1. Park, **switch the engine off and turn the ignition on (IGN ON)**. Leave the adapter plugged in. With the USB stick plugged in, the codes are saved to it before clearing.
2. Long-press the widget to open settings → **Advanced → Clear trouble codes**, then press "Clear" in the confirmation.
3. The trouble codes are recorded first, then cleared once. Nothing is cleared while the engine runs or the car moves. A "OBD 고장코드 지우기: …" notice appears after 1 to 5 minutes.
4. If the fault has not been fixed, the warning light comes back.

Putting `palisade-obd-clear.txt` with a single `CLEAR` line in the USB root and pressing "Run OBD check" does the same clear (the older way; the file is renamed after use).

### 4-6. Cautions

- An adapter left plugged in draws a little 12 V battery power with the engine off (the OBD port is always powered). Unplug it or use an extension cable with a switch if the car will stand for a long time. Adapters with automatic sleep are fine.
- **Adapter sleep when engine off (beta, 1.0.1)**: turn it on in Settings → Advanced. Once the car stops answering after the engine is switched off, the adapter gets the sleep command (`AT LP`) and is not reconnected until the engine starts again. The command goes to the adapter only; nothing is sent to the car. Cheap clones may ignore it, so check that the adapter's light goes out after switching off.
- Make sure it cannot catch your leg or the pedals.
- Do not use the settings while driving.

## 5. Read-only and privacy

- The overlay only **reads** values from the car's own services and the OBD adapter. OBD commands are limited to an allowlist (adapter setup, Mode 01 current values, a few read-only manufacturer requests `22`). The only exception is the manual trouble-code clear in 4-5.
- **No data is sent to the internet or to any server.** OBD check results, drive logs and diagnostic logs are stored only on the head unit and on your USB stick. The developer does not collect any user data.
- Logs saved to USB have Bluetooth addresses partly masked.

## 6. Troubleshooting

| Problem | Check |
| --- | --- |
| Nothing installs when the USB stick is plugged in | The stick is FAT32, and `NEMESIS.data` and `packages/` are directly in the root (not inside another folder) |
| Widget not shown in Android Auto | Restart the head unit once; check that Display mode in the Default tab is AA/CARPLAY |
| Widget covers more than the media panel | Lower "Widget width" in the Default tab |
| OBD check says it could not connect | Step 3 of 4-3 (phone Bluetooth off), replug the adapter, typo in `mac=`, check `pin=` |
| Some OBD values show "--" | The car does not report that value, or the engine is off. Start the engine and wait 1–2 minutes |

This is an unofficial modification. It may behave differently with other car or head unit software versions. Use at your own risk.
