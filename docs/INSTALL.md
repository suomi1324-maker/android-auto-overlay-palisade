# Installation and usage

**English** · [한국어](INSTALL.ko.md)

This guide is for 5W AA/CarPlay Widget **1.5.1**.

## 1. What you need

| Item | Notes |
| --- | --- |
| Car | Hyundai Palisade LX2 with a Gen5W head unit (Android 4.4). Diesel and petrol both work; some values (DPF, urea, rail pressure) exist only on the diesel. |
| NEMESIS | Must already be installed on the head unit. The widget installs as a NEMESIS package. |
| USB stick | Formatted FAT32. Leave it plugged in after installing: OBD reports and diagnostic files are saved to it. |
| Bluetooth OBD2 adapter (optional) | ELM327-compatible, **Bluetooth Classic (SPP)**, e.g. OBDLink, Vgate iCar or vLinker. Bluetooth LE-only and Wi-Fi adapters do not work. |

Without an adapter the widget still shows the car's own values (range, temperatures, gear, drive mode, warnings, climate popup). The adapter adds boost, DPF, tyre pressure and the other OBD values.

## 2. Install or update

1. Download `palisade-aawidget-usb-<version>.zip` from the [latest release](../../../releases/latest).
2. Unzip it to the **root of the USB stick**. The root must look like this:
   ```
   NEMESIS.data
   packages/palisade.aawidget.zip
   ```
3. Start the car and wait until the head unit has finished booting, then plug in the USB stick. NEMESIS finds the package and installs it; follow its prompts.
4. When it is done, a notice appears. If HMG-API is installed, a "5W AA/CarPlay Widget" shortcut is also added to the stock menu.
5. Start Android Auto or CarPlay. The widget appears on top.

Updating works the same way and keeps your settings (items, lines, theme, colours, positions).

`palisade.aawidget-<version>.zip` is the same package without the USB wrapper, for the NEMESIS package portal.

To remove it, uninstall "5W AA/CarPlay Widget" in the NEMESIS package manager.

## 3. Using the widget

| Action | Result |
| --- | --- |
| Tap the widget | Small / large |
| Tap the climate or A/C cell | Open the climate control panel (1.5.1, not yet confirmed in a car) |
| Drag the widget | Move it |
| Long-press the widget | Open settings |
| ◀ ▶ under the widget | Change page (with 2 or 3 pages) |

### Settings

The side menu scrolls; the last sections are further down.

| Section | What is there |
| --- | --- |
| **Vehicle · OBD** | Car and engine type, OBD connection on/off, adapter search and address, adapter sleep after engine off |
| **Widget items** | Pages, and the items on each line. Long-press an item and drag it to reorder or move it to another line (big line and lines 2–5, up to 4 per line). ✕ turns an item off |
| **Popups** | Climate popup (strip / half / full), climate control on/off (공조 조작), warning, DPF, speed camera and media popups: on/off, position and display time (0 = stay) |
| **Small widgets** | Extra small windows |
| **Look** | Theme (14, including Digital), text and background colour, transparency, size, width, text size per line, drive-mode colours, small value colour, widget text language |
| **General** | Settings language (언어 / Language), display mode, corner position, fuel 100 % calibration, voice alerts |
| **Check · Diagnose** | Collector status, live values, DPF regeneration average and reset, cluster value finder, OBD check, clear trouble codes, media diagnostics |

**Fitting the media card**: set *Look → Widget width* to the width of Android Auto's media card and drag the widget over the top of the card. The playback buttons stay visible.

**Languages**: *General → 언어 / Language* changes the settings screen. *Look → Drive-mode colours · labels → Widget text language* changes only the widget and popups.

## 4. Bluetooth OBD2 adapter

### 4-1. Choose the adapter

Easiest: **Settings → Vehicle · OBD → Search for adapter (about 20 s)**. Nearby devices are listed (★ = looks like an OBD adapter); tap yours. You can also type the address with *Enter address*.

Or put a file named `palisade-obd.conf` in the USB root:

```
mac=00:11:22:33:44:55
pin=1234
```

- `mac=`: the adapter's Bluetooth address (printed on it, or shown by a phone's Bluetooth scan).
- `pin=`: the pairing PIN, usually `1234` or `0000`. Left empty, both are tried.
- `widget=no` turns off only the widget's live OBD reading.

This file holds your adapter's address: do not share or upload it.

### 4-2. First connection

1. Park and **start the engine**.
2. Plug the adapter into the OBD2 port under the driver's side of the dashboard.
3. **Turn off Bluetooth on your phone** or disconnect it from the adapter. The adapter accepts one device at a time.
4. Check that the head unit's Bluetooth is on.
5. **Settings → Check · Diagnose → Run OBD check**. In 1 to 5 minutes the adapter is paired, the supported values and trouble codes are read once, and a notice appears.
6. The report is saved on the USB stick in `palisade-obd/obd-<date-time>/` (addresses partly masked).

### 4-3. Live values

1. In **Widget items**, add items from the OBD groups (for example Boost, DPF soot load, Tyre pressure, Transmission oil temperature) and place them on a line.
2. From then on the widget connects to the adapter by itself at every engine start.
3. Tyre pressure tries six routes on the first drive (`22 C00B` and `22 C002` at 7A0, 770 and 7DF) and remembers the one that answers; other manufacturer values do the same. Values your car never answers are hidden automatically.

| OBD status | Meaning and what to do |
| --- | --- |
| connected | Working |
| connecting to adapter | Wait a moment |
| can't reach the adapter | Check engine and adapter power, phone Bluetooth off, replug the adapter |
| adapter connected, no reply from the car | Engine off, or the adapter is not fully seated |
| the check package is using the adapter | An OBD check is running; live reading resumes by itself |
| off in settings | Turn it on in Vehicle · OBD, or remove `widget=no` |
| adapter unknown | Choose the adapter (4-1) and run the OBD check once |

### 4-4. DPF regeneration prediction (diesel)

Nothing to set up. Put *DPF soot load* on the widget if you want to see it. After three regenerations have been seen, you are warned when the soot load nears the learned average: voice, popup and warning line, each of which can be turned off. **Check · Diagnose → DPF regeneration timing** shows the average and the samples and has the reset button.

### 4-5. Clearing trouble codes (optional, manual only)

1. Park, **engine off, ignition on**. Leave the adapter and the USB stick plugged in.
2. **Check · Diagnose → Clear trouble codes**, then confirm.
3. The codes are saved to USB first, then cleared once. Nothing is cleared while the engine runs or the car moves. If the fault is still there, the warning light comes back.

### 4-6. Cautions

- An adapter left plugged in draws a little 12 V current with the engine off. Turn on *adapter sleep after engine off* (Vehicle · OBD), use an adapter with auto-sleep, or unplug it when the car stands for long.
- Make sure the adapter cannot catch your leg or the pedals.
- Do not use the settings while driving.

## 5. Read-only and privacy

- The widget only **reads** from the car's own services and the OBD adapter. The one exception is **climate control**: a tap in the climate control panel sends that one command through the stock services. Turn it off in *Popups → 공조 조작* (Climate control). OBD commands are limited to an allowlist (adapter setup, Mode 01 values, read-only `22` requests). The only OBD exception is the manual trouble-code clear in 4-5.
- **The app sends nothing to the internet or to any server.** Reports and logs stay on the head unit and your USB stick. Only if you scan the log report QR with your phone and press Send is that report saved to the developer's Google Drive, where it is deleted after 7 days.

## 6. Troubleshooting

| Problem | Check |
| --- | --- |
| Nothing installs from the USB stick | FAT32, and `NEMESIS.data` and `packages/` directly in the root |
| No widget over Android Auto | Restart the head unit once; check *General → Display mode* |
| A settings section is missing | Scroll the side menu down: Look, General and Check · Diagnose are below |
| Settings suddenly in English | *General → 언어 / Language → 한국어*. The widget's own language is under Look |
| Widget covers more than the media card | Lower *Look → Widget width* |
| Some OBD values show "--" or are missing | The car does not report that value, or the engine is off. Values the car never answers are hidden |
| Climate popup does not open | *Popups → Climate popup* is on, and the climate setting actually changed |

This is an unofficial modification. It may behave differently with other cars or head unit software. Use at your own risk.
