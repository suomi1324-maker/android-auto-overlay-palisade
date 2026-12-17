# P11 수신앱 v0 — Palisade CAN Bridge

ESP32에서 USB 시리얼로 오는 CAN 프레임을 받아 **raw ID·Hz·DATA**로 표시하고 CSV 로깅.
Android 11(P11 TB-J606F), 루트 불필요.

## 기능 (v0)
- USB 연결(CH340/CP2102 자동 인식), 꽂으면 자동 실행.
- 실시간 표시: ID별 한 줄(ID · Hz · DLC · DATA), 최근 갱신 줄 초록 하이라이트.
- **로그**: 버튼으로 CSV 저장(`Android/data/com.palisade.canbridge/files/canlogs/`). 상관분석·오프라인 재생용.
- 일시정지/재개.
- (아직 없음) 신호 디코드 → v1에서 opendbc+vstatus로 추가.

## 빌드 (CI)
로컬 Android 툴체인이 없으므로 GitHub Actions로 빌드(aawidget 방식과 동일).
1. 이 `p11-app/` 를 repo에 올리고 gradle wrapper 추가(`gradle wrapper --gradle-version 8.2`).
2. Actions에서 `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
3. APK를 P11에 설치(설정>알 수 없는 출처 허용).

## 구조
- `MainActivity` — USB 연결·수신 스레드·UI 갱신(4Hz)·로그 토글.
- `FrameParser` — 0xAA55 싱크 바이너리 → `CanFrame` (재동기화·CRC 검증).
- `LiveStore` — ID→최신값·Hz 집계(= 설계문서 shim 값 테이블 구조).
- `RowAdapter` — 리스트 한 줄 렌더.
- `Logger` — CSV 저장(권한 불필요 앱 저장소).

## 포맷 (ESP32 펌웨어와 일치)
`0xAA 0x55 | ts_us(4) | id(4, bit31=ext,bit30=rtr) | dlc(1) | data(dlc) | crc8(1)` · 리틀엔디언 · 921600bps.

## 다음(v1)
- 디코드 테이블: opendbc 현대/기아 + 프로젝트 vstatus 정답지로 속도·RPM·조향각 등.
- 버스별 탭 매핑 UI(어느 꼬임쌍이 어느 버스인지), 다중 포트(USB 허브) 지원.
- (선택) 에뮬 게스트 HKMC shim 주입.
