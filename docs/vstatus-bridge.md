# 차량상태 API 브리지 — vstatus.json (1.0.9+, 소켓 1.1.0+)

위젯(`palisade.aawidget`)의 읽기 전용 수집기가 읽은 모든 차량 값을 아래 경로에 실시간으로 씁니다.

```
/data/local/tmp/nemesis/vstatus.json
```

- 형식: 평평한 JSON 객체. 숫자/`true`/`false`는 그대로, 나머지는 문자열. 예:
  ```json
  {"source":"palisade.aawidget","schema":1,"v":"1.1.0","t":1796164474313,"bat12v":68,"range":198,"speed":0.0,"ign":true,"keys":62}
  ```
- `source` = 발행한 패키지, `v` = 수집기 버전, `t` = epoch ms.
- 1.1.0+: 봉투에 `schema`(현재 `1`)와 `keys`(값 개수)가 추가됩니다.
- 1.1.0+: 읽기 전용 소켓 `127.0.0.1:47828` 에 접속하면 같은 JSON 한 줄을 돌려줍니다 (파일 폴링 대신 실시간 읽기용).
- 원자적 쓰기(tmp→rename), 모든 사용자 읽기 가능. 소비 앱은 폴링(예: 1초)으로 읽으면 됩니다.
- `state.txt`(key=value 텍스트)와 같은 값이며, 기계가 읽기 쉬운 JSON 형식만 추가된 것입니다.
- 시동이 꺼져 주차로 넘어가면 `ign:false, parked:1` 만 남을 수 있습니다.

## 필드 목록

| key | 설명 |
|-----|------|
| `bat12v` | 12V 충전률 % (67~68 확인) |
| `range` | 주행가능거리 km (212, 198 확인) |
| `fuelLvl` | 연료 게이지 단계 (13) |
| `lowFuel` | 저연료 경고 (0) |
| `washer` | 워셔액 (0) |
| `outC` | 에어컨 설정 온도 °C (실차 확인: 외기온 아님) |
| `acSet` | 에어컨 설정 단계 (14° + 0.5° × 값) |
| `acOn` | 에어컨: 2 = 꺼짐 (사용자 확인), 그 밖 = 켜짐 |
| `drvBelt` | 운전석 벨트 (주행 1, 주차 0) |
| `speed` | 속도 km/h (92.0, 0.0) |
| `ign` |  |
| `screen` | 화면 켜짐 (시동 꺼짐 판단: ACC 에서 화면을 쓰는 중이면 손 떼지 않음) |
| `drvSeatOpt` |  |
| `drvSeat` |  |
| `astSeatOpt` |  |
| `astSeat` |  |
| `wFl` | 0 닫힘, 1 열림, 3 값 없음 |
| `wFr` |  |
| `wRl` |  |
| `wRr` |  |
| `sunroof` | 0·3 = 닫힘 (실차), 1 = 열림 |
| `epb` | 주차브레이크: 주행 1, 주차 2 (2 = 체결) |
| `pgsP` | true = P |
| `pgsR` | true = R |
| `pgsN` | true = N |
| `park` | 1 = P (주차 1, 주행 0) |
| `odo` |  |
| `runTime` | 이번 시동 후 초 (1711 → 2602, 15분 차이와 일치) |
| `driveTime` | 그중 움직인 시간 초 (1439 → 2282) |
| `idleTime` | 공회전 초 (272 → 320) |
| `accel` | 가속 페달 % (23.0) |
| `steer` | 조향각 ° (-5.0) |
| `longAcc` | 앞뒤 가속도 g 추정 |
| `asstBelt` |  |
| `rlSeatOpt` |  |
| `rlSeat` |  |
| `rrSeatOpt` |  |
| `rrSeat` |  |
| `vr5` |  |
| `vr6` |  |
| `vr7` |  |
| `vr8` |  |
| `vr9` |  |
| `vr10` |  |
| `vr11` |  |
| `vr12` |  |
| `vr13` |  |
| `vr22` |  |
| `vr41` |  |
| `vr42` |  |
| `vr43` |  |
| `seatWarmUsm` |  |
| `startOdo` | 시동 걸 때 누적거리 → 이번 주행 거리 |
| `curEco` | 연비 (km/L) |
| `urea` |  |
| `tpFl` |  |
| `tpFr` |  |
| `tpRl` |  |
| `tpRr` |  |
| `tread` |  |
| `engOil` |  |
| `terrain` |  |
| `dmCur` |  |
| `dmType` |  |

> 값 풀이(단위·코드)는 차종·펌웨어에 따라 다를 수 있습니다. `-1`/`255`는 '값 없음'인 경우가 많습니다.
> 플러그인(Live/ObdLive/NaviLive)이 켜져 있으면 OBD·내비 관련 key 가 추가로 들어올 수 있습니다.
