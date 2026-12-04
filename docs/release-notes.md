## Android Auto Overlay for Palisade 0.2.9

- The small labels under the big values on the first line are bold too.
- Text size can be set for each line separately (big line, line 2, line 3, warning line), 60–200% in 10% steps, on top of the overall window size.
- The settings screen is split into tabs (Basic, Items, Text & colour, Fuel, Check), so only one group of options is shown at a time. The old media diagnostic button is gone.

### Recent changes
- 0.2.8: Lines 2 and 3 are bold.
- 0.2.7: The warning popup icon is drawn as a yellow triangle, so it shows on the head unit.
- 0.2.6: Window sizing back to the 0.1.24 presets (60–140%); resize handle and size lock removed.
- 0.2.5: Second attempt at the narrow-window fix; settings title shows the version.
- 0.2.4: First attempt at the narrow-window fix.
- 0.2.3: Warning popup: the ⚠ icon is three times larger and shown in yellow with white text on a black panel with a yellow border, so it stands out on the map. Its size follows the screen, not the widget size setting.
- 0.2.2: A new warning shows a large ⚠ and the warning name in the middle of the screen for 5 seconds. It doesn't block touches and can be turned off with "경고 팝업" (warning popup) in the settings. Sunroof open is no longer a warning.
- 0.2.1: Version scheme changed (after 0.2.9 comes 0.3.0). Text colour and background colour choices, background transparency 0–100% (100% = fully transparent, with text shadows), free window size 40–250% with a resize handle and a size lock.
- 0.1.27: Settings (fuel maximum, line choices, size, position, transparency) survive updates.
- 0.1.26: "Instant fuel economy" renamed to "fuel economy".
- 0.1.25: Each item's line is picked with [big] [2] [3] [off] buttons. The fuel maximum now follows the largest range seen.
- 0.1.24: Choose the line for each item. The music line was removed.
- 0.1.23: Play/previous/next buttons removed (Android Auto music on this head unit ignores media keys).
- 0.1.22: The shortcut ships inside the widget package; one USB file installs both.
- 0.1.21: At most three items per line.
- 0.1.20: Engine RPM, tyre pressure and engine oil warnings.
- 0.1.19: Real outside temperature and coolant temperature.

### Install
1. Unzip `palisade-aawidget-usb-0.2.9.zip` and copy `NEMESIS.data` and `packages/` to the root of a FAT32 USB stick.
2. Plug the stick in with the ignition on; NEMESIS installs it, updating any earlier version in place.
3. If HMG-API is installed, the stock-menu and star (★) button shortcut is installed too. No separate file is needed.
4. For the NEMESIS package portal, upload `palisade.aawidget-0.2.9.zip`.

### Known limitations
- Gear number, trunk open, tyre pressure values (kPa), engine oil temperature and urea level are not available from this car's head unit, so they are not shown.
