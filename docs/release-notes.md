## 5W AA/CarPlay Widget 1.5.1

**Climate control from the widget (위젯에서 공조 조작)**
- 위젯의 공조·에어컨 칸이나 공조 팝업을 누르면 조작 화면이 열립니다: 운전석 온도(15~30°, 0.5° 단위), 풍량 1~8단, 바람 방향 5가지, AUTO, A/C, 내기/외기, 앞유리 김서림, 공조 끄기. 설정 → 팝업 → 공조 조작에서 끌 수 있습니다.
- 순정 음성 명령과 같은 순정 함수로, 누를 때만 보냅니다. 보낸 뒤 차가 알려 주는 값이 실제로 바뀌었는지 확인해 "차에 적용됨" 또는 "차가 반응하지 않았습니다"로 알려 줍니다.
- "시트·핸들 자동" 버튼: 순정 설정의 "핸들 열선과 운전석 시트의 열선 및 통풍이 공조 설정에 맞춰 자동으로 작동"을 켜고 끕니다. 차가 이 기능의 상태를 알려 줄 때만 보냅니다.
- 핸들 열선이 켜졌는지 보여 줍니다 (보기만). 차가 켜짐을 한 번이라도 알려 주기 전에는 "--"로 둡니다.
- SYNC·동승석 온도는 보기만 합니다. 좌석 열선·통풍 단계는 헤드유닛 micom(V039)이 상태를 올려 주지도, 명령을 차로 보내지도 않아 넣지 않았습니다. 핸들 열선을 직접 켜는 명령도 같은 이유로 없습니다.
- 공조 조작은 순정 펌웨어 V039 분석과 에뮬레이터 시험까지 마쳤고, 실차 확인은 아직입니다. (Climate control is based on V039 firmware analysis and emulator tests; not yet confirmed in a car.)
- 풍량 숫자를 순정 공조 화면과 맞췄습니다. 전에는 한 단 크게 보였습니다.
- Tap the climate or A/C cell, or the climate popup, to open a control panel: driver temperature, fan 1-8, five vent modes, AUTO, A/C, recirculation/fresh, front defog and off. Commands are sent only when you tap, through the same stock function the voice assistant uses, and the panel tells you whether the car actually changed. The "시트·핸들 자동" button switches the stock option that runs the steering-wheel warmer and the driver seat warmer/ventilation automatically from the climate settings, and the panel shows whether the steering-wheel warmer is on. SYNC, passenger temperature, individual seat levels and direct steering-wheel warmer control are not possible because the head unit's micom does not forward them (it does not report seat levels either). Fan numbers now match the stock climate screen (they were one step too high).

## 5W AA/CarPlay Widget 1.5.0

**More vehicle values, read straight from the head unit's CAN (헤드유닛 CAN 에서 값 더 받기)**
- 순정 차량 서비스로는 안 들어오던 값들을 헤드유닛의 CAN 신호 통로(`hscan_mux`, 듣기 전용)에서 직접 받아 채웁니다. 새로 보이는 값: 요소수(DEF) 잔량과 잔여 주행거리, 요소수·DPF·타이어 공기압 경고등, 엔진 오일 온도, 주행가능거리, 연료·저연료, 드라이브 모드, 냉각수·외기온·속도·엔진 회전수, 기어(P·R·N·D·S·M), 문·트렁크·보닛 열림과 전조등·방향지시/비상등·안전벨트 상태, 그리고 크루즈(SCC)·차선유지(LFA/HDA·LKAS)·사각지대(BSD)·전방충돌(FCW) 같은 운전보조 상태입니다.
- 순정 서비스가 값을 주면 그대로 두고, 없거나 못 받던 값만 CAN 값으로 메웁니다. 기어는 순정 주차 서비스가 값을 안 줄 때 CAN 기어(S·M 포함)로 보여 줍니다. 요소수 잔량·잔여거리는 설정 → 항목에서 켤 수 있는 새 칸입니다.
- 읽기만 하며 아무 신호도 보내지 않습니다. 헤드유닛 보안 정책으로 이 통로가 안 열리는 차에서는 예전 동작 그대로입니다.
- 타이어 바퀴별 공기압(psi)은 이 통로에는 담겨 오지 않아, 예전처럼 OBD 어댑터나 순정 TPMS 값으로 채웁니다(이번 판은 TPMS 경고등만 CAN 에서 받습니다).
- Fills in values the stock vehicle services never returned by reading them straight from the head unit's CAN channel (`hscan_mux`, listen-only). Newly shown: DEF (urea) level and remaining distance; urea, DPF and tyre-pressure warning lamps; engine oil temperature; distance-to-empty; fuel level and low-fuel; drive mode; coolant, outside temp, speed and engine rpm; gear (P·R·N·D·S·M); door/trunk/hood-open and headlight, turn/hazard and seatbelt states; plus driver-assist states such as SCC, LFA/HDA, LKAS, BSD and FCW.
- Stock service values are kept when present; CAN only fills what was missing. Gear falls back to the CAN gear (including S·M) when the stock parking service gives nothing. DEF level and remaining distance are new cells you can enable in Settings → Items.
- Listen-only — it sends nothing. On cars where the head unit's security policy does not open this channel, behaviour is unchanged. Per-wheel tyre pressure (psi) is not carried on this channel, so it is still filled from the OBD adapter or the stock TPMS values (only the TPMS warning lamp comes from CAN in this release).

## 5W AA/CarPlay Widget 1.4.9

**Stretch the widget down, never wider than the media panel (위젯을 아래로 쭉 늘리기)**
- 위젯 아래 끝의 손잡이를 잡고 내리면 위젯이 화면 아래 끝까지 길어집니다. 폭은 "위젯 폭 (미디어 칸 맞추기)" 에서 정한 폭을 넘지 않고, 늘어난 만큼 글자와 칸이 커집니다. 한 줄에 4칸보다 2~3칸으로 나누는 편이 글자가 커지면 줄을 나눕니다.
- 설정 → 모양 → 크기에 "위젯 높이 (아래로 늘리기)" 가 생겼습니다: 자동(예전처럼 내용만큼), 화면 끝까지, 5%씩.
- 폭 "자동"과 한 줄 캡슐 테마도 이제 미디어 칸 폭 안에 머뭅니다. 캡슐이 한 줄에 안 들어가면 칸으로 나눕니다.
- Drag the handle at the bottom edge to extend the widget down to the bottom of the screen. The width stays within the media-panel width; the extra height makes the values larger, using 2-3 cells per line when that gives bigger text. Also in Settings → Look → Size: "Widget height" (Auto, To the bottom, 5% steps). "Auto" width and the one-line capsule theme now stay within the media-panel width too.

**Log report by QR (로그 리포트)**
- 설정 → 점검 · 진단 맨 위에 "로그 리포트" 가 생겼습니다. 문제가 생기면 QR 을 폰으로 찍고, 내용을 확인한 뒤 보내기를 누르면 개발자에게 전달됩니다. 차에는 인터넷이 없어도 되고, 보내기를 누르기 전에는 아무것도 전송되지 않습니다. 차대번호, OBD 주소와 PIN, 위치는 QR 을 만들 때 빼고, 받은 로그는 7일 뒤 지웁니다.
- 위젯이 꺼진 이유와 OBD 연결 상태가 바뀐 시각을 헤드유닛 안에 짧게 기록합니다.
- Settings → Diagnostics now has "Log report": scan the QR with your phone, check the contents and press Send. The car needs no internet and nothing is sent before you press Send. The VIN, OBD address and PIN, and location are removed when the QR is made, and reports are deleted after 7 days. The widget also keeps a short local record of crashes and OBD connection changes.

## 5W AA/CarPlay Widget 1.4.8

**Drive mode kept across engine restarts**
- 시동을 껐다 켜도 끄기 전 마지막 드라이브 모드를 그대로 보여 줍니다. 시동 직후 순정 서비스가 주는 초기값은 기준으로만 두고, 다이얼로 모드를 바꾸면 그때 바뀐 모드로 바뀝니다.
- The drive mode shown before the engine was switched off is kept after a restart. The stock service's start-up value is only used as a baseline; the display changes when the mode is actually changed.

## 5W AA/CarPlay Widget 1.4.7

**Drive mode after restarting the engine**
- 시동을 껐다 켜면 드라이브 모드가 안 뜨던 문제를 고쳤습니다. 시동 직후 순정 서비스가 늦게 답해 드라이브 모드 조회가 한 번 멈추면 다시 읽지 않던 것을 5초 뒤 다시 시도하게 했고, 시동이 켜지면 모든 조회를 다시 붙입니다. 마지막 모드는 기억해 두었다가 헤드유닛이 새로 켜진 직후에도 바로 보여 줍니다.
- Fixed the drive mode not showing after the engine is restarted. A drive-mode read that timed out while the head unit was still busy at start-up was never retried; it is now retried after 5 seconds, all reads are re-attached when the ignition comes back, and the last mode is remembered so it shows right after the head unit starts.

## 5W AA/CarPlay Widget 1.4.6

**Hazard light popup (test)**
- 비상등을 켜면 화면에 양쪽 화살표가 깜빡이는 팝업이 뜹니다. 순정 BCM 램프 알림(미등·전조등·안개등·비상등)을 받고, 원래 값은 설정 → 점검·진단에서 볼 수 있습니다. 좌·우 방향지시등은 헤드유닛에 신호가 오지 않아 지원하지 않습니다.
- Turning on the hazard lights shows a blinking popup. It uses the stock BCM lamp notification (tail, head, fog, hazard); the raw values are shown in Settings → Diagnostics. Left/right turn signals are not sent to the head unit, so they are not supported.

## 5W AA/CarPlay Widget 1.4.5

**TPMS from the head unit when OBD has none (순정 TPMS 사용).** On some cars no module answers the TPMS request over OBD (a gasoline Palisade log: 7A0, 770 and 7DF all answered NO DATA to 22 C00B and 22 C002). The widget now fills the tyre pressure cell from the head unit's own TPMS values (`getTpmsPress`, front-left / front-right / rear-left / rear-right) when OBD gives none. The unit is chosen from the size of the values (15–70 = psi, 100–483 = kPa); zeros and other values are ignored, and OBD values still win when present. The tyre items are no longer hidden on such cars once head-unit values arrive. Tyre temperature from the head unit is not used yet (unit unconfirmed).

OBD 로 TPMS 가 안 나오는 차(가솔린 팰리세이드 로그: 모든 경로 NO DATA)는 헤드유닛이 직접 받는 순정 TPMS 값으로 공기압 칸을 채웁니다. 값 크기로 psi·kPa 를 고르고, OBD 값이 있으면 OBD 를 먼저 씁니다.

**Faster reconnect and refresh**
- 순정 서비스(공조 등) 알림 연결이 끊기면 바로 알아채 다시 붙고, 2초마다도 확인합니다. 예전에는 위젯 화면을 안 볼 때 최대 25분 동안 공조가 안 뜰 수 있었습니다.
- 위젯 화면을 안 볼 때도 1초마다 값을 읽고(예전 5초), 시동 꺼짐 뒤 다시 켜짐도 3초 안에 알아챕니다(예전 10초).
- The collector now notices a dropped stock-service link at once (binder death) and re-attaches, with a 2-second check as backup. Before, it could take up to 25 minutes while idle and climate values stopped showing.
- Idle polling is now 1 s (was 5 s) and ignition-on is detected within 3 s (was 10 s).

## 5W AA/CarPlay Widget 1.4.3

**디지털 칩 글자 잘림 수정 / Digital chips no longer clip values**

- 디지털 테마 둘째~다섯째 줄 칩에서 이름표와 값을 옆으로 붙여 값이 잘리던 것을, 이름표 위·값 아래로 바꾸고 칩 여백만큼 글자 크기를 맞췄습니다. 칩 사이에 틈을 두었습니다.
- Digital theme chips now stack label over value and size the value to fit, with gaps between chips.

## 5W AA/CarPlay Widget 1.4.2

**위젯 글자 언어 따로 · 다섯째 줄까지 / Separate widget language, up to five lines**

- 위젯·팝업 글자 언어(한글/English)를 설정 화면 언어와 따로 고릅니다 (모양 → 드라이브 모드별 색 · 이름표 카드).
- 정보 칸을 다섯째 줄까지 놓을 수 있습니다. 넷째·다섯째 줄 글씨 크기는 셋째 줄 설정을 따릅니다.
- Widget/popup text language is now separate from the settings language. Items can go on lines 4 and 5 (sized like line 3).

## 5W AA/CarPlay Widget 1.4.1

**디지털 테마 겹침 수정 / Digital theme overlap fix**

- 디지털 테마의 위쪽 빛 줄이 위젯 폭을 화면 전체로 늘려 칸과 글자가 서로 겹치던 문제를 고쳤습니다. 게이지·그래프 폭도 칸 폭 안으로 줄였습니다.
- 영어로 볼 때 새 설정 문구가 반만 번역되던 것("작은 value Text colour" 등)과 "주행 가능"을 고쳤습니다.
- The Digital theme's glow line stretched the widget to full screen width and made cells overlap; fixed. Gauges and trend lines now fit their cell. Half-translated English setting labels fixed.

## 5W AA/CarPlay Widget 1.4.0

**새 "디지털" 테마 · 드라이브 모드별 색 · 한 줄 4개 / New Digital theme, drive-mode colours, four per line**

- 새 테마 "디지털": 위쪽 빛 줄, 아주 얇은 큰 숫자, 이름표는 값 위에, 칸 아래 가는 게이지(연료·배터리·냉각수 등)와 추이 그래프(연비 등), 둘째·셋째 줄은 알약 모양 칩.
- 드라이브 모드별 색(설정 → 모양): 컴포트 파랑, 에코 초록, 스포츠 빨강, 스마트 보라가 기본이고 모드마다 바꿀 수 있으며 끌 수 있습니다.
- 작은 값 글자색: 테마 따라감 / 흰색. 이름표 언어 한글 / English 를 모양 화면에서도 고를 수 있습니다.
- 정보는 한 줄에 4개까지 놓습니다 (예전 3개).
- New "Digital" theme: top glow line, very thin large numerals, labels above values, thin gauges and trend lines under cells, pill chips on lines 2–3.
- Drive-mode accent colours (Comfort blue, Eco green, Sport red, Smart purple by default), per-mode choice, can be turned off.
- Small value colour (theme / white) and label language (Korean / English) in Look settings. Up to four items per line (was three).

## 5W AA/CarPlay Widget 1.3.9

**작은 글씨도 테마 글자색 / Small text follows the main text colour**

- 작은 값과 이름표가 회색으로 고정되던 것을 고쳐, 큰 값과 같은 글자색을 씁니다 (이름표만 살짝 옅게).
- Small values and labels now use the main text colour instead of fixed greys (labels slightly dimmer).

## 5W AA/CarPlay Widget 1.3.8

**공조 팝업에서 시트·핸들 열선 제거 / Seats and steering heat removed from the climate popup**

- 공조 팝업에 운전석·동승석 열선/통풍 시트와 핸들 열선을 그리지 않고, 이 값이 바뀌어도 팝업이 뜨지 않습니다. 온도·풍량·바람 방향·내외기·AUTO·A/C·SYNC·김서림만 남습니다.
- The climate popup no longer shows seat heat/vent or steering-wheel heat, and changes to them no longer open it.

## 5W AA/CarPlay Widget 1.3.7

**드라이브 모드 즉시 반영 · 공조 팝업 조절 표시 제거 / Instant drive-mode update, no control marks on the climate popup**

- 순정 드라이브 모드 알림이 오면 수집기가 다음 주기를 기다리지 않고 바로 값을 내보냅니다. 알림과 조회값이 바뀐 시각을 로그에 남깁니다.
- 공조 팝업은 보기 전용이라 온도·시트 위아래 화살표와 닫기 버튼을 그리지 않습니다.
- The stock drive-mode notification now wakes the collector immediately; event and read times are logged.
- The view-only climate popup no longer draws temperature/seat arrows or a close button.

## 5W AA/CarPlay Widget 1.3.6

**TPMS 칸 글자 키움 · 굵게 · 테마 색 / Bigger, bold TPMS numbers in the theme colour**

- 바퀴별 공기압 숫자를 위젯 글자 크기 기준으로 크게, 굵게 그립니다. 글자와 차 그림 색은 위젯 테마 글자색을 따르고, 저압 바퀴만 주황으로 남습니다.
- Wheel pressures are now sized from the widget text size and drawn bold; numbers and the car outline use the theme's text colour, low wheels stay amber.

## 5W AA/CarPlay Widget 1.3.5

**Drive mode: correct and faster**
- KR: 드라이브 모드가 가끔 틀리게(예: 스포츠로 바꿨는데 에코) 뜨던 문제를 고쳤습니다. 순정 BCM 알림은 번호 체계가 달라서(1 NORMAL, 2 SPORT, 3 ECO) 조회값 체계(0 컴포트, 1 스포츠, 2 에코, 5 스마트)와 섞이면 엉뚱한 이름이 나왔습니다. 이제 같은 체계인 조회값과 순정 드라이브 모드 알림만 씁니다. 조회도 0.6초 → 0.2초마다로 빨라졌습니다.
- EN: Fixed the drive mode sometimes showing the wrong name (e.g. Eco after switching to Sport). The stock BCM notification uses a different numbering (1 NORMAL, 2 SPORT, 3 ECO) from the polled value (0 Comfort, 1 Sport, 2 Eco, 5 Smart), and mixing them picked the wrong name. Only the polled value and the stock drive-mode notification (same numbering) are used now, and the poll runs every 0.2 s instead of 0.6 s.

## 5W AA/CarPlay Widget 1.3.3

**Climate popup background fix**
- KR: 공조 팝업을 다시 그릴 때 배경이 투명해져 지도 위에 온도 글자만 뜨던 문제를 고쳤습니다 (그라디언트가 직전 색의 투명도를 물려받던 버그). 공조 팝업은 보기 전용이고 터치는 아래 화면으로 넘어갑니다.
- EN: Fixed the climate popup background turning transparent on redraw, which left only the temperatures floating over the map (gradients inherited the previous paint alpha). The climate popup is view-only and passes touches through.

## 5W AA/CarPlay Widget 1.3.1

**New climate popup (새 공조 팝업).** The climate popup is redrawn in a dark-glass style: large thin temperatures on both sides, line icons for the fan, airflow and intake, and AUTO · A/C · SYNC · defroster as text with a glowing bar when on. It can be a strip, half the screen (top or bottom) or the full screen, with a size setting.

**TPMS cell like the cluster (TPMS 칸).** The tyre pressure item is drawn as the car seen from above with each wheel's pressure beside it, in psi; wheels under 30 psi are amber with "저압".

**Move every popup where you want it (모든 팝업 위치 직접 조절).** Settings → Popups has a position section on each popup card (climate, media, warning/DPF). Pick one of nine anchor spots, then nudge it 20 px at a time; each change shows a five-second sample, and "기본값" puts it back. The speed camera popup keeps its drag-to-move.

**Popup time can be unlimited (팝업 시간 무제한).** The climate and warning/DPF popups can stay 1 to 60 seconds or "무제한"; unlimited popups stay open and refresh when values change.

공조 팝업을 새로 그렸습니다. 띠 / 반 화면(위·아래) / 전체 화면 중 고르고 크기도 조절합니다. 위젯의 타이어 공기압 칸은 차를 위에서 본 그림에 바퀴별 공기압을 표시하고, 30 psi 미만은 주황 "저압"으로 보입니다. 설정 → 팝업에서 공조, 미디어, 경고·DPF 팝업마다 위치(9칸 + 20px씩)와 보이는 시간(1~60초 또는 무제한)을 정합니다.

## 5W AA/CarPlay Widget 1.2.5

**Fix: drive mode sometimes did not follow mode changes (드라이브 모드 표시 끊김 수정).** The head unit reports the drive mode in two places: a body-module notification and a polled value. The widget always preferred the notification, so a mode change that only reached the polled value kept showing the old mode, and a notification of -1 made the item disappear. The collector now shows whichever source changed most recently, and keeps the last valid mode while both report "no value".

드라이브 모드를 바꿔도 위젯에 반영됐다 안 됐다 하던 문제를 고쳤습니다. 헤드유닛은 모드를 BCM 알림과 조회값 두 곳으로 알려 주는데, 위젯이 늘 알림을 먼저 써서 알림이 안 온 변경은 옛 모드가 남고, 알림이 -1 이면 표시가 사라졌습니다. 이제 둘 중 가장 최근에 바뀐 값을 쓰고, 둘 다 값이 없을 때는 마지막 모드를 유지합니다.

**Fix: small widgets did not grow with their text (작은 위젯 크기가 글자를 못 따라감 수정).** The head unit draws the widget font as fake bold and does not count the extra width, which grows with the number of characters, so larger or longer values were clipped. Each value now reserves that extra width. The padding, spacing and corners of a small widget now scale with its size setting, a small widget is rebuilt when the overall window size, theme or colours change, and a widget that grows past the screen edge is pulled back inside.

작은 위젯이 글자 크기를 못 따라가 끝이 잘리던 문제를 고쳤습니다. 헤드유닛이 가짜 굵게로 그린 글자의 늘어난 폭(글자 수에 비례)을 재지 않아 글자가 크거나 값이 길수록 잘렸습니다. 이제 그 폭을 미리 잡고, 여백·간격·모서리도 작은 창 크기에 맞춰 커지며, 전체 창 크기·테마·색을 바꿔도 작은 창을 다시 그리고, 화면 끝을 넘으면 안쪽으로 당깁니다.

**Checked against the stock firmware (순정 펌웨어 대조 점검).** Every head-unit call the widget makes was compared with the decompiled stock framework (`automotive.odex`, `com.hkmc.ext.hcan.odex`) and the stock climate, vehicle-settings and voice apps from the owner's diesel car. The widget only calls read (`get`/`is`) methods and registers listeners; it sends no control commands. Fixes:
- SYNC never showed: the field is `mSyncDisp` (the stock app uses `getSyncDisp`), not `mSync`.
- Seat heating/ventilation options read as 0: the stock voice app takes them from the `com.hkmc.vr` listener (`onDrvSeatHeatOption`, `onDrvSeatHeatState`, …). The widget now listens there and falls back to the BCM getters.
- Urea warning was never read: the stock `ITMUService.getUrealTankInfo()` takes no argument.
- Drive mode now also listens to the stock `onIndividualDriveModeChanged` notification.
- Fan level 10 is AUTO (stock `DatcBlowerLevel`), 11–15 are invalid; air direction 6, 7 and 9 now have names (stock `DatcModeDisp`).
- "Find cluster values" now also records listeners registered with a token argument (BCM, climate) and the VR and system services.
- Records the head unit's own TPMS values (`getTpmsPress`, `getTpmsTemp`, `getTpmsType`, `getTpmsWP`) as raw diagnostics, for cars whose OBD modules do not answer the TPMS request (a gasoline LX2 answered on none of 7A0, 770, 7DF with C00B or C002).

순정 펌웨어(디젤 차의 framework·공조·차량설정·음성 앱)를 디컴파일해 위젯이 부르는 호출을 전부 대조했습니다. 위젯은 조회(get/is)와 알림 등록만 하고 차에 제어 명령은 보내지 않습니다. 고친 것: SYNC 칸 이름(mSyncDisp), 좌석 열선·통풍 옵션을 순정 음성 앱처럼 VR 알림으로 받기, 요소수 경고 조회 인자, 드라이브 모드 순정 알림 추가, 풍량 10 = AUTO, 바람 방향 6·7·9 이름, 값 찾기 기록기에 BCM·공조·VR·시스템 알림 포함. OBD 로 TPMS 가 안 나오는 차를 위해 헤드유닛이 직접 받는 TPMS 원래 값(getTpmsPress 등)도 기록합니다.

## 5W AA/CarPlay Widget 1.2.4

**TPMS now finds its own path on every car (TPMS 자동 찾기).** Tyre pressure is not standard OBD, and Hyundai/Kia/Genesis cars answer it in different places. On the first connection the reader now tries, in order: 7A0 (body module) 22 C00B, 770 (IBU) 22 C00B, 7DF (broadcast) 22 C00B, then 22 C002 on the same three headers. The first path that answers with plausible pressures is remembered on the head unit and used from then on. If no path answers after three rounds, the car reports "no TPMS" and the tyre pressure / tyre temperature items are hidden from the widget and from the item list. All requests are read-only (service 22). The OBD check report now lists every path's raw answer and which one answered; the live reader writes `tpms-probe.txt` in its state folder.

**Every extended code now finds its own module too (확장 코드 자동 찾기).** The same approach applies to all manufacturer codes the widget reads (gear 01A0/01A4, DPF ED03, battery ED27, fuel/oil temperature ED01/ED07, soot ED94, sulfur ED29, exhaust flow E0F1, crank torque ED05, cluster B002, lights BC09). Each code is first asked on its usual module, then on alternatives (lights also on 7A0) and finally on 7DF; the module that answers is remembered (`did-paths`). When the car answers other values but no module answers a code three times, that code is dropped for the connection and its items are hidden in the widget and the item list. The OBD check report includes these records.

다른 확장 코드(기어, DPF, 배터리, 연료·오일 온도, 매연, 황, 배기 유량, 크랭크 토크, 계기판, 전조등)도 같은 방식입니다. 원래 모듈, 다른 후보 모듈, 7DF 순서로 묻고 답한 곳을 기억하며, 세 번 모두 답이 없으면 그 항목을 숨깁니다.

타이어 공기압은 표준 OBD 가 아니라 차마다 답하는 곳이 다릅니다. 처음 연결할 때 7A0·770·7DF 에 22 C00B, 이어서 22 C002 를 차례로 묻고, 공기압이 맞게 나온 경로를 기억해 계속 씁니다. 세 번 돌아도 답이 없으면 그 차에서는 타이어 공기압·온도 항목을 숨깁니다. 모두 읽기 요청만 보냅니다. OBD 점검 보고서에 경로별 답과 답한 경로가 나옵니다.

## 5W AA/CarPlay Widget 1.2.3

**Fix: recirculation and fresh air were swapped (내기·외기 뒤바뀜 수정).** Pressing recirculation showed a "fresh air" popup. The raw intake value is now read as 1 = recirculation, 2 = fresh air (confirmed in the car).

**Passenger temperature and SYNC (동승석 온도·SYNC).** The climate popup now shows the passenger set temperature next to the driver's ("23° | 22°") when they differ, and a SYNC chip when the temperatures are synced. SYNC is read from the same field the stock climate app uses (`mSync`: 1 = on); the value meaning is still to be confirmed in the car.

내기순환을 눌렀는데 외기 팝업이 뜨던 문제를 고쳤습니다(원래 값 1 = 내기, 2 = 외기, 실차 확인). 공조 팝업에 동승석 설정 온도(운전석과 다를 때 "23° | 22°")와 SYNC 표시를 추가했습니다. SYNC 는 순정 공조 앱이 쓰는 칸(mSync, 1 = 켜짐)으로 읽으며 값의 뜻은 실차 확인 전입니다.

## 5W AA/CarPlay Widget 1.2.2

**Fix: "Find cluster values" could reset the head unit (계기판 값 찾기 리셋 수정).** The 3-minute event recorder registered listeners on every vehicle-related system service, including power/mode/system services, and answered their calls without a return value. On some units this made a stock service crash and the head unit rebooted. The recorder now only listens to the cluster/vehicle data services (cluster, micomdata, bcm, datc, pgs, hscan, sports), always answers with a safe default value, and writes a progress file (`palisade-aawidget/events-progress-*.txt` on the USB) before each registration so any remaining problem can be traced.

설정 → 점검·진단 → 계기판 값 찾기(이벤트 기록 3분)를 누르면 헤드유닛이 리셋되던 문제를 고쳤습니다. 전원·모드·시스템 서비스까지 알림을 등록하고 응답값을 비워 둔 탓에 순정 서비스가 죽으면서 재부팅됐습니다. 이제 계기판·차량 값 서비스에만 등록하고, 항상 안전한 기본값으로 응답하며, 등록할 때마다 USB 의 `palisade-aawidget/events-progress-*.txt` 에 진행 기록을 남깁니다.

## 5W AA/CarPlay Widget 1.2.1

**Fix: settings menu could be cut off (설정 메뉴 잘림 수정).** On shorter head-unit screens the left settings menu was not scrollable, so the lower items (일반, 점검·진단) could be off-screen and unreachable. The menu is now wrapped in a scroll view. If you could not reach 점검·진단 → DPF 재생시기, this fixes it.

짧은 헤드유닛 화면에서 설정 왼쪽 메뉴가 스크롤되지 않아 아래 항목(일반·점검·진단)이 화면 밖으로 잘려 눌리지 않던 문제를 고쳤습니다. 이제 메뉴가 스크롤됩니다. 점검·진단 → DPF 재생시기에 못 들어가던 분들은 이걸로 해결됩니다.

## 5W AA/CarPlay Widget 1.2.0

**Drag to reorder items (항목 드래그 순서·줄 이동).** In Settings → 위젯 항목, long-press an item (grip ☰) and drag it to reorder within a line or move it to another line (큰 줄 / 2줄 / 3줄). The order is saved on the device and kept across reboots. The old 첫줄·2줄·3줄·✕ buttons still work.

설정 → 위젯 항목에서 항목을 길게 눌러(손잡이 ☰) 끌면 같은 줄 안 순서 변경은 물론, 다른 줄(큰 줄·2줄·3줄)로도 옮길 수 있습니다. 순서는 기기에 저장돼 다음 부팅에도 유지됩니다. 기존 줄 선택·✕ 버튼도 그대로 됩니다.

**DPF regeneration prediction (DPF 재생 자동 예측, 디젤).** The widget learns the soot load (g) at which your DPF regenerates, from the last 3 regenerations (OBD required). When the current soot comes within ±0.3 g of that learned average, it warns you automatically — by voice (voice/dpf.mp3 if present, else the speech engine), a center-screen popup, and the widget warning line (each can be turned off). Everything is automatic; the only manual control is a reset button in Settings → 점검·진단 → DPF 재생시기 that clears the learned average to re-learn.

위젯이 최근 3회 재생 때의 매연 포집량(g)을 자동 학습하고, 현재 매연이 그 평균 ±0.3 g 에 들어오면 자동으로 경고합니다(OBD 필요) — 음성(voice/dpf.mp3 있으면 그 목소리, 없으면 음성 엔진), 화면 중앙 팝업, 위젯 경고줄(각각 끌 수 있음). 수집·학습·경고는 전부 자동이고, 사용자는 설정 → 점검·진단 → DPF 재생시기의 평균 초기화 버튼만 쓰면 됩니다. 재생 3회를 배우기 전에는 경고가 뜨지 않습니다.

Also includes the vehicle status API bridge from 1.1.0 (shared /data/local/tmp/nemesis/vstatus.json + socket 127.0.0.1:47828). Package id stays `palisade.aawidget`, so 1.2.0 installs over earlier versions and keeps all settings.

## 5W AA/CarPlay Widget 1.1.0

**Vehicle status API bridge, formalized (차량상태 API 브리지 정식 통합).** Building on the shared `vstatus.json` added in 1.0.9, the bridge is now a first-class live API of the widget:

- The JSON gains a stable envelope: `source`, `schema` (currently `1`), `v`, `t`, `keys` (value count), then every vehicle value.
- A read-only localhost socket at `127.0.0.1:47828` returns the same JSON on connect, so a consumer app can read live values without polling the file.
- The file at `/data/local/tmp/nemesis/vstatus.json` is still written as before.

Other NEMESIS packages (trip computer, driving log, door/park alert, …) can now depend on this stable interface. The widget keeps working exactly as before; this only exposes the data. Nothing is written to the car; values are read-only. Field list and schema: `docs/vstatus-bridge.md`.

1.0.9부터 추가된 공유 `vstatus.json` 위에, 브리지를 위젯의 정식 라이브 API로 통합했습니다. JSON에 고정 봉투(`source`·`schema`·`v`·`t`·`keys`)를 넣고, `127.0.0.1:47828` 읽기 전용 소켓으로도 같은 JSON을 제공합니다(파일 폴링 없이 실시간 읽기). 파일도 그대로 씁니다. 앞으로 다른 NEMESIS 앱이 이 안정된 인터페이스에 기대면 됩니다. 위젯 동작은 그대로이고 차엔 아무것도 안 씁니다(읽기 전용).

The package id stays `palisade.aawidget`, so 1.1.0 installs over earlier versions and keeps all settings.

## 5W AA/CarPlay Widget 1.0.9

**Vehicle status API bridge (차량상태 API 브리지).** The widget's read-only vehicle collector now also publishes every value it reads as one JSON file at `/data/local/tmp/nemesis/vstatus.json`, updated live. Other NEMESIS packages (a trip computer, a driving log, a door/park alert, etc.) can read that one file instead of each binding the stock vehicle services on their own — less duplicated root work, better stability. The widget keeps working exactly as before; this only adds the shared file. Nothing is written to the car; values are read-only.

위젯의 읽기 전용 차량 수집기가, 읽은 모든 값을 `/data/local/tmp/nemesis/vstatus.json` 한 파일로도 실시간 발행합니다. 앞으로 만들 다른 NEMESIS 앱(트립컴퓨터·주행기록부·하차 경보 등)이 순정 서비스를 각자 또 읽지 않고 이 파일만 읽으면 됩니다 — 중복 루트 작업이 줄고 더 안정적입니다. 위젯 동작은 그대로이고 공유 파일만 추가됐습니다. 차에는 아무것도 쓰지 않고 값은 읽기만 합니다. 필드 설명은 `docs/vstatus-bridge.md` 를 보세요.

The package id stays `palisade.aawidget`, so 1.0.9 installs over earlier versions and keeps all settings.

## 5W AA/CarPlay Widget 1.0.8

**Redesigned settings screen (설정 화면 리디자인).** The settings screen is reorganized into a left icon menu with 7 sections — Vehicle · OBD, Widget items, Popups, Small widgets, Look, General, Check · Diagnostics — with each feature in its own card, consistent switches / steppers (− value +) / segmented buttons, and the live preview kept on the right. Nothing about the widget's behaviour changes; only the settings layout is cleaner and more systematic.

설정 화면을 왼쪽 아이콘 메뉴 7개(차량·OBD, 위젯 항목, 팝업, 작은 위젯, 모양, 일반, 점검·진단)로 나누고, 기능마다 카드 하나, 스위치·− 값 + ·세그먼트 버튼으로 통일했습니다. 오른쪽 실시간 미리보기는 그대로입니다. 동작은 그대로이고 설정 화면만 더 단순·체계적으로 정리했습니다.

**4 new themes (테마 4종 추가).** Settings → Look → Theme now has Midnight (미드나잇), Neon (네온), Daylight (데이라이트, light theme) and Carbon (카본), marked NEW.

설정 → 모양 → 테마에 미드나잇·네온·데이라이트(밝은 테마)·카본 4종을 더했습니다 (NEW 표시).

The package id stays `palisade.aawidget`, so 1.0.8 installs over earlier versions and keeps all settings.

### 1.0.7

**New name: 5W AA/CarPlay Widget (앱 이름 변경).** The app was renamed from "Android Auto Overlay for Palisade" because it now supports the Gen5W Hyundai, Kia and Genesis cars (1.0.6). The package id stays `palisade.aawidget`, so 1.0.7 installs over earlier versions and keeps all settings.

앱 이름을 "5W AA/CarPlay Widget"으로 바꿨습니다. 패키지 id(palisade.aawidget)는 그대로라 예전 버전 위에 덮어 설치되고 설정도 그대로 남습니다.

### 1.0.6

**Car model selection (차종 선택).** Settings → Advanced → "Car model · engine" (차종 · 엔진): pick your Hyundai, Kia or Genesis car with the 5th-generation navigation (Gen5W) and its engine (diesel, gasoline, hybrid, LPG or electric).

설정 → 고급 → "차종 · 엔진"에서 5세대 내비를 쓰는 현대·기아·제네시스 차종(팰리세이드, 싼타페, 쏘렌토, 카니발, 모하비, 투싼, 스포티지, 스타리아, 쏘나타, K5, 그랜저, K7, K8, 아반떼, K3, 코나, 셀토스, 니로, 아이오닉, 벨로스터, 베뉴, 스팅어, 쏘울, 제네시스 G70·G80·G90·GV70·GV80, 기타)과 엔진 종류를 고를 수 있습니다.

- The OBD requests come from the public OBDb definitions of 33 Hyundai, Kia and Genesis models. They use the same request numbers; where they differ the reader now picks the right layout from the answer: the newer tyre pressure layout (5 bytes per wheel, e.g. Palisade 2026+, Santa Fe 2024+, Avante 2021+), headlight state as one bit or one byte (Telluride, Sportage), and the 2025+ gear position in `22 01A4`.
- Electric cars: engine and transmission values are not requested and are hidden from the item list.
- Hybrid and LPG are treated like gasoline.
- Only the Palisade (diesel and gasoline) has been checked in a car; the other models follow the public definitions.

### 1.0.5

**Diesel / gasoline engine switch (디젤/가솔린 엔진 선택).** Settings → Advanced → "Engine type" (엔진 종류): pick diesel or gasoline. Diesel and gasoline Palisades answer different OBD values, so the widget can now be used with both.

설정 → 고급 → "엔진 종류"에서 디젤/가솔린을 고를 수 있습니다. 가솔린을 고르면 DPF·요소수 같은 디젤 값은 묻지 않고 항목 목록에서 숨기며, 가솔린 값(촉매 온도, 연료 보정, 점화 시기, 연료 잔량 %)을 읽습니다.

- Gasoline mode reads the standard PIDs a 3.8 gasoline Palisade reports (car log 2026-12-14): speed, rpm, intake pressure, load, throttle, intake temperature, voltage, barometric pressure, fuel level, catalyst temperature (bank 1 and 2), short and long fuel trims (bank 1 and 2), ignition timing, ambient temperature and absolute fuel rail pressure. The diesel-only records (DPF, soot, exhaust flow, fuel temperature, engine oil temperature, engine-side gear) are not requested. New items: "Catalyst temperature", "Fuel trims", "Ignition timing", "Fuel level %" (OBD, gasoline).
- Tyre pressure: the body control module (7A0) did not answer `22 C00B` on the gasoline car (NO DATA). The same read-only request is now also tried on the integrated body unit (770); whichever answers is kept. Not yet confirmed on a car.
- Fix: no gear number ("D" instead of "D6") on cars whose transmission does not support `22 01A4` and whose engine does not support `22 ED05` (both answer 7F 22 31 in a car log from 2026-12-14). The gear now falls back to the current gear in `22 01A0` (bix 168, OBDb definition), which these cars do answer. Also shown in manual mode (M).

### 1.0.4

**OBD on/off switch (OBD 연결 켜기/끄기 스위치).** The Bluetooth OBD connection can now be switched off and on, in Settings and with a one-tap button in the widget.

OBD 연결을 켜고 끌 수 있는 스위치를 넣었습니다. 설정 → 고급 → "OBD 연결" 스위치, 또는 위젯 칸·작은 위젯에 넣는 "OBD 연결 켜기/끄기 버튼"(초록 = 켜짐, 회색 = 꺼짐)을 한 번 누르면 됩니다. 끄면 어댑터 연결을 바로 끊고 다시 붙지 않으며, 순정 값은 그대로 나옵니다. 고른 상태는 헤드유닛을 다시 켜도 유지됩니다.

- New switch, Settings → Advanced → "OBD connection" (OBD 연결): turn the Bluetooth OBD connection off and on. Off drops a running connection right away and starts no new one; OBD values stay empty and the head unit values still show. The choice is kept after a head unit restart.
- New item "OBD connection on/off button" (OBD 연결 켜기/끄기 버튼, off by default): put it in any widget line or mini widget. It shows a green "● OBD on" or grey "○ OBD off" button; one tap turns the OBD connection off or on, the same as the switch in Settings.

### 1.0.3

- New OBD value "Headlights" (전조등): high beam, lights on or off, read from the body control unit (IBU 770, 22 BC09, OBDb definition, read-only). Cruise control, lane keeping and downhill brake control states have no known OBD source and are not available.
- The "window open" warning was removed (user request).
- New values "Climate" (공조 상태) and "Fan speed" (풍량) from the head unit's climate notifications (read-only): AUTO, A/C, fan level, vent mode and intake numbers, driver set temperature. The vent mode and intake numbers will get names once they are matched in the car.
- Climate popup (on by default, Settings → Items): when the fan level, vent mode, AUTO, A/C or set temperature changes, a bar at the bottom centre shows the set temperature, an 8-step fan bar, the vent mode and intake, and AUTO / A/C chips for 4 seconds. It does not take touches. Own size (− / +).
- More OBD values (read-only, off by default; pick them in Settings), from OBDb definitions and checked against values captured from the car: DPF soot mass (22 ED94), DPF sulfur mass in g (22 ED29, e.g. 0.101 g), exhaust gas volume flow (22 E0F1), odometer at the last DPF regeneration (22 ED03), fuel in litres and cluster voltage from the instrument cluster (7C6 22 B002), and engine oil temperature (22 ED07, not yet checked in the car).
- Speed camera popup (on by default, Settings → Items): the camera / section control info no longer squeezes into a widget cell, where it was cut off. Near a speed camera a small window shows the limit sign and the distance; inside an average-speed section it shows a blue "구간단속" badge, your section average (orange when above the limit), the limit sign and the distance left. It shows only while the stock navigation reports a camera or section, can be dragged, and has its own size (− / +). With the popup off, the value goes back into the widget cell as before. Not shown with the digital cluster themes, which have their own camera card.
- Fix: mini widgets still cut off a value that grew longer (gear "D" → "D8"). The mini window is now sized to its content on every update, and the value has a little room on both sides for the head unit's synthetic bold font.
- Climate popup: vent mode and intake are drawn as icons (seated figure with arrows for face / feet / defrost, car with 내기 recirculation or 외기 fresh air) instead of numbers. Seat heating and ventilation chips are shown when the head unit reports them (orange = heat, light blue = ventilation); on some units the seat state is not reported yet.
- Faster updates: speed, gear, pedals and steering are read every 0.2 s, everything else every 0.6 s, and the widget redraws every 0.25 s. The drive mode keeps its last valid value instead of flickering when the head unit briefly reports none.
- Now playing (title and artist) for stock Bluetooth audio and Android Auto (including radio via Android Auto), read from the head unit's own media log lines (read-only; device names and phone numbers are dropped). CarPlay is not supported yet.
- Media popup (on by default, Settings → Items): when the song changes, a popup at the top centre shows the title, artist and source. Choose how long it stays (seconds, or pinned), album art on or off (Bluetooth only), its size, and one of three designs: glass pill, album colour card or one-line banner. It does not take touches.
- New OBD value "12V charge/discharge current" (12V 충전·방전 전류): signed battery current from the battery sensor, shown as charging or discharging in A (sign not yet checked in the car).
- Every value the OBD reader collects now has its own item (also engine speed and rpm from OBD, barometric and manifold pressure, DPF regeneration state, gear number). Settings → Items → "Turn on all OBD values" puts every OBD item on line 3 in one tap.
- Media diagnostics button (Settings → Advanced) saves a filtered media log for troubleshooting; it waits up to 4 minutes.

### 1.0.2

Includes everything from 1.0.1 beta (below).

- New value "Speed camera · section control (stock navi)" (단속 카메라·구간단속, line 2 by default): while the stock navigation warns about a speed camera, the widget shows the limit and the distance ("단속 70 · 230m"). Inside an average-speed section it shows the limit, your section average and the distance left to the section end ("구간 90 · 평균 94km/h 초과 · 8.8km"; "초과" when the average is above the limit). In widget cells it is drawn as a red-ringed speed-limit sign with the number, the distance next to it, and inside a section the average speed plus a blue "구간단속" badge (drawn by the app; no navigation images are used). It disappears when the camera or section is passed. The values come from the cluster frames the stock navigation already sends (read from the system log, read-only; no location is read or kept). Only the stock navigation, not Android Auto or CarPlay navigation, provides them. Mapped from one recorded drive (two 90 km/h sections, one 70 km/h camera).

- Mini widgets: 4 instead of 2, each with up to 4 values (1 value = large, 2 = side by side, 3-4 = 2×2). Each mini widget has its own size (− / + in 10% steps, 50-250%), text colour, background and transparency, and its own dragged position. Changes show right away.
- More OBD values (read-only, off by default; pick them in Settings): 12 V battery current (beta) and voltage from the battery sensor (already read, now shown), injection timing (PID 5D), driver demand torque (61), EGR error (2D), distance since trouble codes were cleared (31). Decoding checked against the car's own OBD check log.

- New theme "Digital cluster (full screen)" (디지털 계기판): one window over the whole screen with a speed gauge on the left, an rpm gauge (with boost) on the right, and in the middle gear (P R N D + gear number), drive mode, warnings, the speed camera / section card and six values (coolant, ATF, 12 V battery, instant economy, distance since DPF regen, tyre pressure). Fuel and DEF bars and the current song at the bottom. Tap the song to play/pause; long-press anywhere for Settings (the cluster steps aside while Settings is open). Mini widgets still show on top. "▾ Hide" at the top centre hides the cluster to show the map; one tap on "▴ Cluster" brings it back. The six middle cells can be changed in Settings ("Digital cluster values"). A warning-lamp row (SCC, LKAS, ABS, airbag, engine, transmission, steering, EPB, ECS, TPMS) shows the lamp states the head unit receives (orange = on); it reports faults only, not whether cruise or lane keeping is active.

- Engine off: the background collector now lets the head unit go to sleep. When the ignition is off and the screen is off for 10 seconds, it unregisters its listeners from the head unit services, stops reading the system log and starts no new OBD reader (a running one puts the adapter to sleep and exits as before; it is stopped after a minute if it doesn't). While parked it only checks the ignition and screen every 10 seconds, and it reconnects everything as soon as either comes back on. In ACC with the screen on (Android Auto or radio without the engine), nothing changes.
- Fix: after a head unit reboot a mini widget kept the width of its first, short value, so a longer value later (gear "D" → "D2" once OBD connects) was cut off on the right. The window now grows when its content does.
- Big widget: "▾ Hide" at the top right puts the widget away when you need to touch the screen underneath. A small "▴ Widget" button stays where the widget was; one tap brings it back. It also comes back by itself the next time the widget is shown (for example after leaving Android Auto).

### 1.0.1 (beta)

The options below have not been tested on many adapters yet.

- New option, Settings → Advanced → "Adapter sleep when engine off (beta)" (시동 끄면 어댑터 절전, OBD 전원 차단): the OBD port stays powered with the engine off, so an adapter left plugged in keeps drawing the 12 V battery. With the option on, once the car has stopped answering for a few cycles (engine off), the adapter gets the ELM327 low-power command `AT LP` and is not reconnected until the engine runs again (engine run time changes or the car moves). The command goes to the adapter only; nothing is sent to the car. Off by default. Cheap clone adapters may ignore `AT LP`; check the adapter's light after switching the engine off. The widget shows "OBD: adapter asleep (engine off)". `sleep=yes` in `palisade-obd.conf` does the same.

- New, Settings → Advanced → "OBD adapter (Bluetooth)": "Search for adapter (~20 s)" lists paired and nearby Bluetooth devices (★ = looks like an OBD adapter); tap one to use it. "Enter address" lets you type the MAC instead (or clear it). The chosen address is used before `palisade-obd.conf` on the USB drive. A new adapter still needs one "Run OBD check" to pair. The search only lists devices; it does not connect or send anything.

### 1.0.0

- Public build: nothing is uploaded anywhere. The OBD check, the survey and the drive/DTC logs are saved only on the head unit and copied to the USB stick (`palisade-obd/` folder). The hand-off to a separate cloud-upload app has been removed.
- Settings → Advanced: a "Clear trouble codes" button with a confirmation. It records the stored codes first and clears them once, only with the engine off (ignition on) and the car stopped. The USB order file still works.
- Install and usage guides in Korean and English: `docs/INSTALL.ko.md`, `docs/INSTALL.md` (including how to pair and set up a Bluetooth OBD2 adapter).

### 0.3.24

- Every line is now cells: lines 2 and 3 show "value on top, name underneath" like line 1, three cells per line. All cells have the same width (widget width ÷ 3), and value and name are both centred, so short names such as "DPF" sit exactly under their value and columns line up across lines. Values that do not fit are shrunk.
- Tyre pressure and tyre temperature show as two lines in their cell: "앞타이어 36 36" over "뒷타이어 36 36".
- Widget width: new setting "위젯 폭 (미디어 칸에 맞추기)" (Basic tab), a share of the screen width (default 33%, 20-50% in 1% steps, or Auto). Set it to the width of Android Auto's media panel and drag the widget over the top of the media card so the playback controls below stay visible.

### 0.3.23

- Drive mode names, confirmed on the car: 0 Comfort, 1 Sport, 2 Eco, 5 Smart (shown as "컴포트/스포츠/에코/스마트", or in English). Terrain modes: 1 SNOW, 2 SAND, 3 MUD ("험로 MUD"). Unknown numbers still show as "모드 n".

### 0.3.22

- Includes the OEM-style settings beta (charcoal/blue look, vertical menu on the left, live preview card on the Basic tab).
- Display mode: "Android Auto" and "AA + CarPlay" are merged into one AA/CARPLAY option; an old Android-Auto-only setting is read as AA/CARPLAY.
- Language choice is a one-line dropdown.

### 0.3.21

- Simpler settings: four tabs (Basic, Items, Look, Advanced). Fuel moved into Basic; check, survey, event recording and voice moved into Advanced.
- The Items tab lists only the items that are on, page by page, each with a line picker and an ✕ to turn it off. "+ Add item" opens a list grouped by category (basic vehicle, driving, OBD engine, tyres · battery, DPF · DEF); tap to add to that page, tap a blue one again to remove it.

### 0.3.20

- The gear number from the engine ECU (`22 ED05`, added in 0.3.17) is confirmed on the car: the widget shows "D1"…"D8" while driving.
- Settings → items: a "Turn all items off" button (with a confirmation) sets every value's line to Off, so you can switch on only the ones you want.

### 0.3.19

- Language choice in Settings → basic tab: 한국어 (default) or English. Widget values, labels, warnings, settings screens, dialogs and the notification follow the choice; spoken alerts stay in Korean. Raw check/survey reports from the collector stay as they are.
- Page wording: the page picker shows "Page 2 · 첫줄" and the page count buttons "1 Page / 2 Pages / 3 Pages".

### 0.3.18

- Widget pages: choose 1, 2 or 3 pages in Settings → items. With more than one page, each item's picker offers "page + line" (e.g. "2쪽 첫줄"), and the widget shows a ◀ 1 / 3 ▶ row to flip pages. Warnings appear on every page; the fuel bar only on page 1. Items on a page that was removed fall back to page 1.
- Fuel temperature from the engine ECU (read-only `22 ED01`, every tenth cycle, OBDb definition not yet verified) as an optional item; the check report shows the raw reply. Allowlist: `22 ED01`.

### 0.3.17

- Gear number from the engine ECU: the transmission (7E1) answers "not supported" to `22 01A4`, so the engine's own copy of the current gear is read instead (header 7E0, read-only `22 ED05`, every third cycle, OBDb definition not yet verified on this car). When it gives 1-10 in D, the gear shows as "D4". Crankshaft torque from the same record is an optional item.
- The OBD check report shows the raw `22 ED05` reply with both bit offsets, and the drive log (now `drive2-<date>.csv`) adds `ecu_gear`, `crank_nm` and the raw reply. Allowlist: `22 ED05`.

### 0.3.16

- Tyre pressures are read all the time now (body controller 7A0, read-only `22 C00B`, every tenth cycle): "공기압 35·34 / 35·35 psi" (front left·right / rear left·right) on line 3 by default; tyre temperatures as an optional item. Layout and offset confirmed on the car (09:28 check: 34-35 psi, 17-18 °C).
- 12 V battery sensor from the engine ECU (read-only `22 ED27`, OBDb definition): battery health (SOH, line 3 by default), charge and temperature as items. Allowlist: `22 ED27`.

### 0.3.15

- "차량 제어 조사 실행" now lists every function of the body control service (BCM) and reads every argument-less getter, like the climate service. Getters that can return personal data (modem/USIM/IMEI/MSISDN/EID, digital key, charging station IDs, provisioning) are skipped. Still read-only. Collector 0.1.16.

### 0.3.14

- Voice: the recorded file is opened by the app and handed to the media player as a file descriptor (the media server cannot read `/data/local/tmp`, so playback by path failed silently). Audio focus is requested while it plays. New "output channel" choice (music, notification, alarm, system, ring) for both the recording and the speech engine; the test result line shows the channel and its volume.
- DPF record from the engine (header 7E0, read-only `22 ED03`, OBDb definition): distance since the last regeneration (on line 3 by default), DPF differential pressure, regeneration requests by soot load, regeneration count, fuel used since the last regeneration. The bit offset is checked on the car: last-regeneration odometer + distance since = current odometer. Allowlist: `ATSH7E0`, `22 ED03`. A soot mass in grams or percent is not in standard OBD or in the public definitions, so it is not shown.

### 0.3.13

- Stock-style theme: the header underline and separator no longer stretch the window to the full screen width.
- Ring gauges: the value is shrunk to fit inside the ring, and the label is smaller.
- Themes and colours: choosing a theme starts with the theme's colours; choosing a text or background colour afterwards now applies on top of any theme (previously only in Default).

### 0.3.12

- Seven widget themes, picked in the Text & colour tab ("테마"): Default (the previous look, follows the text and background colour settings), Glass, Ring gauges, Single-line capsule, Instrument (amber monospace digits, 10-segment fuel bar), Tiles (one card per value, orange warning band) and Stock-style (navy gradient panel, "주행정보" header tab with a blue underline). Transparency and size settings apply to every theme. Small widgets whose style is "same as main" follow the theme.

### 0.3.11

- The survey also covers windows ("열선·통풍·창문 조사 실행"): window, sunroof and IMS functions of the stock services, and system files that contain `requestWindowAndIMSCmd` or `setDoor_RemoteWindow`. Air conditioning and heater too: every function of the climate (DATC) service is listed, the numbered climate getters (`getClimateInfo`, `getVRClimateStatus`, `getRearClimateInfo`) are read for numbers 0-63 to map what each number means, and files with `setFrontClimateControl`, `setRearClimateControl`, `setVRClimateStatus` or `requestTeleHeatingCmd` are copied. Still read-only; no window or climate command is sent. The button is now "차량 제어 조사 실행".

### 0.3.10

- Seat heater and ventilation survey (read-only), the first step towards switching the driver's seat heater on at engine start when it is 9°C or colder outside and ventilation at 28°C or warmer. "열선·통풍 조사 실행" in the Check tab writes, to `palisade-climate/<time>/` on the USB stick: the seat, heat, vent and climate functions of the stock climate (DATC), body (BCM) and user-settings (USM) services with their transaction numbers and the current values of their argument-less getters, and copies of the system files that contain the candidate function names plus `/system/framework` (needed to read odex files). No set or request function is called; nothing is sent to the car.
- Collector 0.1.15.

### 0.3.9

- Gear number from the transmission (TCU, header 7E1) with the read-only requests `22 01A0` and `22 01A4`. The widget shows "D6" style when the lever reads D and the TCU reports a gear 1-8. Transmission fluid temperature is a new item ("미션오일 온도 (OBD)", off by default).
- The OBD check also reads those two TCU records, decodes the tyre record (`22 C00B`) per wheel, and writes both raw answers and decodings to the report. The bit offsets are checked against the car: the decoder picks the offset at which the lever position and fluid temperature are plausible.
- The drive log adds `tcu_gear`, `lever`, `atf_c` and the raw TCU answers.
- Allowlist: `ATSH7E1`, `22 01A0`, `22 01A4` added (read service only); the header goes back to 7DF after each read.
- Signal definitions: OBDb (https://github.com/OBDb), Hyundai Palisade signal set, CC BY-SA 4.0. Not confirmed on this car yet.

### 0.3.8

- Two extra small widgets. Each shows up to two values picked from the same list as the main widget ("작은 창" in the Items tab); a value may also appear in the main widget or the other small widget. A small widget with no values is not shown. Each one is dragged on its own and remembers its position, and has its own text size (60-220%), text colour, background colour and transparency; each style starts as 'same as the main widget'.
- Drive mode ("드라이브 모드", line 2 by default). The collector (0.1.14) reads `getTerrainMode` and `getIndividualDriveMode` from the system service and listens for the body control module's `onDriveModeChanged`, all read-only. The mode numbers are not mapped to names yet, so the widget shows "모드 <n>" (or "험로 <n>" for terrain mode) until they are confirmed on the car. The Check tab shows the raw values.
- Voice notice for DPF regeneration: when regeneration starts, the head unit's text-to-speech reads "DPF가 재생중입니다. 시속 60킬로미터 이상, 알피엠 1500 이상을 유지해주세요." once. It is read again only after the regeneration sign has been gone for five minutes. Toggle: "DPF 재생 음성 안내". The Check tab has a "음성 시험" button and shows the last speech result (engine, Korean support).
- Recorded voice files: if `dpf.mp3` (or .ogg/.m4a/.wav) is in the package's `voice/` folder or in `palisade-voice/` on the USB stick, the collector copies it to `/data/local/tmp/palisade-aawidget/voice/` at start and the notice plays that recording instead of text-to-speech. The package now ships `voice/dpf.mp3`, the notice in a Korean female voice (Microsoft Edge neural voice SunHi), so the notice plays without any speech engine on the head unit.
- Voice choice for the notice: pick any installed text-to-speech engine and a pitch (80–160%). Android 4.4 has no male/female voice setting, so a female-sounding voice comes either from an engine that speaks with one or from a higher pitch.

### 0.3.7

- Gear number: reads OBD PID A4 and shows "D6" style when the car reports it (on 2026-12-05 it reported no gear in P).
- Drive log for calibrating a gear estimate: while moving, speed, RPM, load, throttle and the raw PID A4 answer go to `palisade-obd/drive-<date>.csv` on the USB stick. No location data.
- OBD RPM is read every cycle.

### 0.3.6

- OBD check: also asks the body control module (header 7A0) for the tyre pressure record with the read-only request 22 C00B, then restores the default header, and writes the raw answer to the report. The widget will show tyre pressures once the answer's layout is confirmed on this car.

### 0.3.5

- DEF (urea) tank level from OBD PID 85 ("요소수 잔량 (OBD)", line 3 by default). On this car the value comes from ECU 7EF as a multi-frame answer (76% on 2026-12-05).
- Multi-frame (ISO-TP) OBD answers are now decoded, and a value is taken from whichever ECU supports it.
- Fuel level is not available over OBD on this car (PID 2F is not supported); the range-based estimate stays.

### 0.3.4

- One package: the Bluetooth OBD check (read-only check, trouble codes, Drive upload, clearing only by the USB order file) now ships inside the widget package under `obd/`. Run it from the new "OBD 점검 실행" button in the Check tab. The separate palisade.obd package is no longer needed.
- Live OBD values come from the same OBD program as the check, started by the collector as its own process (`obd.jar live`), instead of from inside the collector.
- DPF regeneration warning: "DPF 재생 중" in the warning line and the centre popup when PID 8B reports regeneration or the DPF inlet temperature (PID 7C) is 450°C or more. It can be turned off with "DPF 재생 경고 (OBD)".

### 0.3.3

- OBD diagnostics: the Check tab shows how many times the collector tried the adapter and the last failure reason, and the collector keeps a log in `/data/local/tmp/palisade-aawidget/obd.log`. Retries are capped at one minute.

### 0.3.2

- Bluetooth OBD values in the widget. The collector connects to an ELM327 Bluetooth OBD adapter on its own (RFCOMM channel 1, no pairing, so no stock "authentication failed" popup) and reads live values once a second while the widget is on screen.
- New items, each with its own line picker (marked "(OBD)" in the settings): boost pressure, fuel flow (L/h), intake air temperature, instant fuel economy, engine load, throttle, air flow (MAF), fuel rail pressure, EGR, ECU voltage, engine torque, DPF temperature, exhaust temperature. Boost, fuel flow and intake temperature start on line 3; the rest start off.
- Read-only: the collector can send only a few adapter setup commands and Mode 01 current-value requests. Clearing trouble codes and every other OBD service are not on its allowlist.
- Adapter address: taken from `palisade-obd.conf` (`mac=`) on the USB stick or from the OBD check package, or from an already paired device named like an OBD adapter. The collector keeps its own copy of the address.
- The Check tab shows the OBD connection state. While the OBD check package (palisade.obd 0.2.4 or later) runs a check, the widget lets go of the adapter and reconnects afterwards.
- `widget=no` in `palisade-obd.conf` turns OBD in the widget off.

### Recent changes
- 0.3.1: The widget can also show while CarPlay is on screen ("AA + 카플레이" choice in the Basic tab).
- 0.3.0: One "line" button per item with a picker; a notice that each line shows at most 3 items.
- 0.2.9: Bold first-line labels, text size per line, settings split into tabs.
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
1. Unzip `palisade-aawidget-usb-0.3.7.zip` and copy `NEMESIS.data` and `packages/` to the root of a FAT32 USB stick.
2. Plug the stick in with the ignition on; NEMESIS installs it, updating any earlier version in place.
3. If HMG-API is installed, the stock-menu and star (★) button shortcut is installed too. No separate file is needed.
4. For the NEMESIS package portal, upload `palisade.aawidget-0.3.1.zip`.

### Known limitations
- Gear number, trunk open, tyre pressure values (kPa), engine oil temperature and urea level are not available from this car's head unit, so they are not shown.
