package com.palisade.aawidget;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Button;
import android.widget.TextView;

/**
 * 화면 언어: 한국어(기본) 또는 English. 글자를 화면에 놓을 때(TextView/Button setText, 창 제목·목록) 바꿉니다.
 * 값 계산·비교·음성 안내 문장은 한국어 그대로 둡니다.
 */
public final class I18n {
    public static final String K_LANG = "lang"; // "ko" (기본) | "en"
    public static final String[] LANGS = {"ko", "en"};
    public static final String[] LANG_NAMES = {"한국어", "English"};
    static volatile boolean en;

    private I18n() {
    }

    public static void load(SharedPreferences p) {
        en = "en".equals(p.getString(K_LANG, "ko"));
    }

    public static boolean english() {
        return en;
    }

    /** 긴 말부터 바꿉니다 (예: "주행가능거리" 를 "주행" 보다 먼저). */
    static final String[][] D = {
            {"안드로이드 오토 또는 카플레이 화면에서 표시", "Show on Android Auto or CarPlay"},
            {"위젯 설정", "Widget settings"},
            {"표시 모드", "Display mode"},
            {"주행 가능 거리", "Range"},
            {"외기 온도", "Outside temperature"},
            {"선택됨", "Selected"},
            {"켜진 항목이 없어요. 아래 + 항목 추가 로 넣으세요.", "No items are on. Add some with + Add item below."},
            {"+ 항목 추가", "+ Add item"},
            {" 항목 추가", " · Add item"},
            {"항목 추가", "Add item"},
            {"표시 설정", "Display options"},
            {"기본 차량", "Basic vehicle"},
            {"OBD 엔진", "OBD engine"},
            {"타이어 · 배터리", "Tyres · battery"},
            {"DPF · 요소수", "DPF · DEF"},
            {"모양", "Look"},
            {"고급", "Advanced"},
            {"완료", "Done"},
            {"기타", "Other"},
            {"모든 값의 표시줄을 끔으로 바꿉니다. 필요한 항목만 다시 켜세요.", "Sets every value's line to Off. Turn back on only the ones you need."},
            {"표시 항목 전체 끄기", "Turn all items off"},
            {"모두 끄기", "Turn all off"},
            {"언어 / Language", "Language"},
            {"열선·통풍 자동 켜기를 만들기 전 조사입니다. 순정 공조·차체 서비스의 열선·통풍·창문·에어컨·히터 함수 목록과 관련 시스템 파일을 USB palisade-climate 폴더에 복사합니다 (수십 MB, 1~3분). 차에는 아무것도 보내지 않습니다.", "Survey before building automatic seat heating/ventilation. Copies the function lists of the stock climate and body services (seat heat, ventilation, windows, A/C, heater) and related system files to the palisade-climate folder on the USB drive (tens of MB, 1-3 min). Nothing is sent to the car."},
            {"녹음 파일 없음: USB 의 palisade-voice/dpf.mp3 를 넣고 다시 켜면 그 목소리로 나옵니다. 지금은 음성 엔진으로 읽습니다.", "No recording: put palisade-voice/dpf.mp3 on the USB drive and restart to use that voice. The speech engine is used for now."},
            {"지원 PID 개수, 값, 고장코드를 한 번 읽어 Drive 와 USB 의 palisade-obd 폴더에 저장합니다 (1~5분, 읽기 전용).", "Reads supported PIDs, values and trouble codes once and saves them to Drive and the palisade-obd folder on the USB drive (1-5 min, read-only)."},
            {"테마를 고르면 테마 색으로 시작하고, 아래에서 글자색·배경색을 고르면 그 색이 테마 위에 적용됩니다. 투명도·크기는 모든 테마에 적용됩니다.", "A theme starts with its own colours; a text or background colour chosen below applies on top of the theme. Transparency and size apply to every theme."},
            {"수집기에 연결하지 못했습니다. NEMESIS 매니저에서 'Palisade 안드로이드 오토 위젯' 서비스가 켜져 있는지 확인하세요.", "Could not reach the collector. Check in the NEMESIS manager that the 'Palisade Android Auto widget' service is on."},
            {"2장 이상이면 항목마다 나올 페이지를 고르고, 위젯 아래 ◀ ▶ 단추로 넘깁니다. 경고는 모든 페이지에 나옵니다.", "With 2 or more pages, pick a page for each item and flip pages with the ◀ ▶ buttons under the widget. Warnings appear on every page."},
            {"지금까지 본 가장 큰 주행가능거리를 100%로 봅니다. 주유해서 더 커지면 자동으로 새 최대치가 됩니다.", "The largest range seen so far counts as 100%. After refuelling, a larger value becomes the new maximum automatically."},
            {"OBD: 어댑터 모름 (USB 의 palisade-obd.conf 에 mac= 를 적어 주세요)", "OBD: adapter unknown (put mac= in palisade-obd.conf on the USB drive)"},
            {"소리가 안 나면 출력 채널을 바꾸고 다시 시험하세요. 시험 결과 줄에 채널·볼륨이 나옵니다.", "If there is no sound, change the output channel and test again. The result line shows the channel and volume."},
            {"※ 각 줄에는 3개씩만 표시됩니다. 같은 줄에 3개보다 많이 고르면 다음 줄로 넘어갑니다.", "※ Each line shows up to 3 values. Extra values wrap to the next line."},
            {"DPF가 재생중입니다. 시속 60킬로미터 이상, 알피엠 1500 이상을 유지해주세요.", "DPF is regenerating. Keep above 60 km/h and 1500 rpm."},
            {"창을 누르면 작게/크게, 끌면 위치 이동, 길게 누르면 이 설정 화면이 열립니다.", "Tap the widget to shrink/enlarge, drag to move, long-press to open these settings."},
            {"지금 주행가능거리를 읽지 못해서 저장하지 않았습니다. 수집기 연결을 확인하세요.", "Could not read the current range, so nothing was saved. Check the collector connection."},
            {"3분 동안 기록해 USB의 palisade-aawidget 폴더에 저장합니다.", "Records for 3 minutes and saves to the palisade-aawidget folder on the USB drive."},
            {"수집기에 연결하지 못했습니다 (새 패키지로 업데이트 후 다시 시도): ", "Could not reach the collector (update to the new package and retry): "},
            {"최근 화면에 나온 앱 (카플레이에서 안 뜨면 이 목록을 보내 주세요)", "Recent foreground apps (send this list if it doesn't show on CarPlay)"},
            {"OBD: 어댑터에 연결 못 함 (시동·어댑터 전원, 폰 연결 확인)", "OBD: can't reach the adapter (check ignition, adapter power, phone Bluetooth)"},
            {"OBD: 수집기가 OBD 를 지원하지 않음 (업데이트 필요)", "OBD: collector has no OBD support (update needed)"},
            {"OBD: 어댑터는 연결됨, 차량 응답 없음 (시동 꺼짐?)", "OBD: adapter connected, no reply from the car (engine off?)"},
            {"작은 창 (창마다 값 2개, 겹쳐도 됨 · 끌어서 옮김)", "Mini widgets (2 values each, may overlap · drag to move)"},
            {"DPF 재생이 시작되면 한 번 읽어 줍니다: ", "Spoken once when DPF regeneration starts: "},
            {"타이어 공기압 (OBD, 앞·앞 / 뒤·뒤)", "Tyre pressure (OBD, front·front / rear·rear)"},
            {"OBD: 설정에서 끔 (widget=no)", "OBD: off in settings (widget=no)"},
            {"(음성 엔진 설정은 파일이 없을 때만 씀)", "(speech engine settings are used only without a recording)"},
            {"OBD: 점검 패키지가 어댑터를 쓰는 중", "OBD: the check package is using the adapter"},
            {"열선·통풍·창문·공조 조사 (읽기 전용)", "Seat heat / vent / window / climate survey (read-only)"},
            {"배경 투명도 (100% = 완전 투명)", "Background transparency (100% = fully clear)"},
            {"차량 정보 연결 중… (수집기 확인)", "Connecting to vehicle data… (check collector)"},
            {"결과 없음 (음성 엔진 응답 없음)", "No result (speech engine did not answer)"},
            {"위치 (창을 끌어서 옮겨도 됩니다)", "Position (you can also drag the widget)"},
            {"DPF 재생 후 주행거리 (OBD)", "Distance since DPF regen (OBD)"},
            {"조금 높게 120% (여성 느낌)", "Slightly high 120% (female-like)"},
            {"안드로이드 오토 상태 창 실행 중", "Android Auto status widget running"},
            {"음성 엔진 목록을 못 읽었습니다", "Could not read the speech engine list"},
            {"12V 배터리 충전량 (OBD)", "12V battery charge (OBD)"},
            {"매연 재생요청 횟수 (OBD)", "Soot regen requests (OBD)"},
            {"재생 후 연료 사용 (OBD)", "Fuel used since regen (OBD)"},
            {"12V 배터리 수명 (OBD)", "12V battery health (OBD)"},
            {"12V 배터리 온도 (OBD)", "12V battery temp (OBD)"},
            {"기록 중… 3분 뒤 끝납니다", "Recording… done in 3 minutes"},
            {"높게 140% (여성 느낌)", "High 140% (female-like)"},
            {"드라이브 모드 원값: 험로 ", "Drive mode raw: terrain "},
            {"수집기가 답하지 않았습니다.", "The collector did not answer."},
            {"이벤트 기록 3분 (USB)", "Record events for 3 min (USB)"},
            {"DPF 재생 경고 (OBD)", "DPF regen warning (OBD)"},
            {"DPF 재생 횟수 (OBD)", "DPF regen count (OBD)"},
            {"연료 (주행가능거리로 추정)", "Fuel (estimated from range)"},
            {"OBD: 어댑터에 연결 중", "OBD: connecting to adapter"},
            {"경고 팝업 (가운데 5초)", "Warning popup (center, 5 s)"},
            {"순간 연비 99+ km/L", "Inst. economy 99+ km/L"},
            {"레일 압력 %.1f MPa", "Rail %.1f MPa"},
            {"연료 레일 압력 (OBD)", "Fuel rail pressure (OBD)"},
            {"안드로이드 오토 상태 창", "Android Auto status widget"},
            {"미션오일 온도 (OBD)", "ATF temp (OBD)"},
            {"기본 (헤드유닛 설정)", "Default (head unit setting)"},
            {"녹음 파일 재생 실패 ", "Recording playback failed "},
            {"음성 엔진 (깔린 것 ", "Speech engine (installed: "},
            {"DPF 재생 음성 안내", "DPF regen voice alert"},
            {"DPF 온도 (OBD)", "DPF temp (OBD)"},
            {"DPF 차압 (OBD)", "DPF diff. pressure (OBD)"},
            {"ECU 전압 (OBD)", "ECU voltage (OBD)"},
            {"부스트 %.2f bar", "Boost %.2f bar"},
            {"부스트 압력 (OBD)", "Boost pressure (OBD)"},
            {"연료 소비량 (OBD)", "Fuel rate (OBD)"},
            {"요소수 잔량 (OBD)", "DEF level (OBD)"},
            {"크랭크 토크 (OBD)", "Crank torque (OBD)"},
            {"타이어 온도 (OBD)", "Tyre temp (OBD)"},
            {"큰 값 아래 작은 이름", "Small labels under big values"},
            {"조사 중… (1~3분)", "Surveying… (1-3 min)"},
            {"지금이 가득 → 저장", "Tank is full now → save"},
            {"공기 유량 (OBD)", "Air flow (OBD)"},
            {"순간 연비 (OBD)", "Inst. economy (OBD)"},
            {"엔진 부하 (OBD)", "Engine load (OBD)"},
            {"엔진 토크 (OBD)", "Engine torque (OBD)"},
            {"연료 온도 (OBD)", "Fuel temp (OBD)"},
            {"배기 온도 (OBD)", "Exhaust temp (OBD)"},
            {"흡기 온도 (OBD)", "Intake temp (OBD)"},
            {"차량 제어 조사 실행", "Run vehicle control survey"},
            {"녹음 파일 사용: ", "Using recording: "},
            {"수집기 값이 오래됨", "Collector values are stale"},
            {"음성 엔진으로 읽음", "read by the speech engine"},
            {"음성 엔진 없음 (", "No speech engine ("},
            {"12V 배터리 낮음", "12V battery low"},
            {"아직 읽은 적 없음", "Not read yet"},
            {"기어 P·R·N·D", "Gear P·R·N·D"},
            {"오디오 포커스 거절", "audio focus refused"},
            {"녹음 파일 재생 ", "Playing recording "},
            {"음성 엔진 오류 ", "Speech engine error "},
            {"DPF 재생 후 ", "Since DPF regen "},
            {"OBD 점검 실행", "Run OBD check"},
            {"가속도 %.2fg", "Accel %.2fg"},
            {"스로틀 (OBD)", "Throttle (OBD)"},
            {"줄마다 글씨 크기", "Text size per line"},
            {"창 크기 (전체)", "Widget size (overall)"},
            {"에어컨 설정 온도", "A/C set temperature"},
            {"OBD: 연결됨", "OBD: connected"},
            {"마지막 실패: ", "last failure: "},
            {"매연 재생요청 ", "Soot regen requests "},
            {"지금 주행가능 ", "Range now "},
            {"DPF 재생 중", "DPF regenerating"},
            {"15초 미리보기", "15 s preview"},
            {"안드로이드 오토", "Android Auto"},
            {"타이어 공기압 ", "Tyre pressure "},
            {"계기판 값 찾기", "Find cluster values"},
            {"한국어 미지원(", "no Korean ("},
            {"에어컨 상태값 ", "A/C state "},
            {"시트 열선·통풍", "Seat heat·vent"},
            {"이번 주행 거리", "Trip distance"},
            {"채널 · 볼륨 ", "channel · volume "},
            {"페이지와 표시줄", "Page and line"},
            {"km (최대치)", "km (max)"},
            {"보통 100%", "Normal 100%"},
            {"수집기 연결됨", "Collector connected"},
            {"12V 배터리", "12V battery"},
            {"언제 띄울까요", "When to show"},
            {"최대치 지우기", "Clear maximum"},
            {"큰 창과 같게", "Same as main widget"},
            {"시작하는 중…", "Starting…"},
            {"지금 읽은 값", "Values read now"},
            {"재생 후 연료", "Regen fuel"},
            {"엔진오일 경고", "Engine oil warning"},
            {"드라이브 모드", "Drive mode"},
            {"벨트 운전석 ", "Belt driver "},
            {"뒷좌석 오른쪽", "Rear right"},
            {"낮게 80%", "Low 80%"},
            {"아주 높게 ", "Very high "},
            {"DPF 재생", "DPF regen"},
            {"DPF 차압", "DPF Δp"},
            {"OBD 점검", "OBD check"},
            {"에어컨 설정", "A/C set"},
            {"요소수 경고", "DEF warning"},
            {"워셔액 부족", "Low washer fluid"},
            {"배터리 수명", "Battery health"},
            {"배터리 충전", "Battery charge"},
            {"타이어 점검", "Tyre check"},
            {"누적주행거리", "Odometer"},
            {"주행가능거리", "Range"},
            {"주차브레이크", "Parking brake"},
            {"앞뒤 가속도", "Long. accel"},
            {"공회전 시간", "Idle time"},
            {"냉각수 온도", "Coolant temp"},
            {"엔진 회전수", "Engine rpm"},
            {"뒷좌석 왼쪽", "Rear left"},
            {"오른쪽 아래", "Bottom right"},
            {"위젯 페이지", "Widget pages"},
            {"한 줄 캡슐", "One-line capsule"},
            {"크랭크 토크", "Crank torque"},
            {"연료(추정)", "Fuel (est.)"},
            {"연결 시도 ", "attempts "},
            {"읽기 오류 ", "Read error "},
            {", 조수석 ", ", passenger "},
            {"이번 주행", "Trip"},
            {"연료 막대", "Fuel bar"},
            {"연료 부족", "Low fuel"},
            {"가속 페달", "Accel pedal"},
            {"운행 시간", "Run time"},
            {"주행 시간", "Drive time"},
            {"오른쪽 위", "Top right"},
            {"왼쪽 아래", "Bottom left"},
            {"표시 항목", "Displayed items"},
            {"음성 시험", "Voice test"},
            {"음성 안내", "Voice alerts"},
            {"작은 창 ", "Mini widget "},
            {"차량 상태", "Vehicle status"},
            {"링 게이지", "Ring gauge"},
            {"순간 연비", "Inst. economy"},
            {"공기 유량", "Air flow"},
            {"레일 압력", "Rail pressure"},
            {"연료 소비", "Fuel rate"},
            {"연료 온도", "Fuel temp"},
            {"글자 크기", "Text size"},
            {"표시줄  ", "Line  "},
            {"아직 없음", "None yet"},
            {"값 1  ", "Value 1  "},
            {"값 2  ", "Value 2  "},
            {"음높이  ", "Pitch  "},
            {"재생요청", "Regen req."},
            {"재생 후", "Since regen"},
            {"경고 줄", "Warning line"},
            {"안전벨트", "Seat belts"},
            {"왼쪽 위", "Top left"},
            {"주행정보", "Drive info"},
            {"글씨·색", "Text·colour"},
            {"작게 −", "Smaller −"},
            {"크게 +", "Larger +"},
            {"원본: ", "Raw: "},
            {"음높이 ", "pitch "},
            {"엔진  ", "Engine  "},
            {"(꺼짐)", "(off)"},
            {"경고: ", "Warning: "},
            {"미션오일", "ATF"},
            {"에어컨 ", "A/C "},
            {"주행가능", "Range"},
            {"개 열림", " open"},
            {"투명도", "Transparency"},
            {"배경색", "Background"},
            {"글자색", "Text colour"},
            {"표시줄", "Line"},
            {"둘째줄", "Line 2"},
            {"셋째줄", "Line 3"},
            {"큰 줄", "Big line"},
            {"읽음 ", "Read "},
            {"실패 ", "Failed "},
            {"현재 ", "now "},
            {"가득 ", "full "},
            {"알림 ", "notify "},
            {"종류 ", "type "},
            {"음높이", "Pitch"},
            {"엔진 ", "engine "},
            {" 꺼짐", " off"},
            {" 켜짐", " on"},
            {"냉각수", "Coolant"},
            {"가속도", "Accel"},
            {"공기압", "Tyres"},
            {"공회전", "Idle"},
            {"배터리", "Battery"},
            {"부스트", "Boost"},
            {"스로틀", "Throttle"},
            {"외기온", "Outside temp"},
            {"요소수", "DEF"},
            {"조향각", "Steering angle"},
            {"타이어", "Tyre"},
            {"회전수", "RPM"},
            {"험로 ", "Terrain "},
            {"운전석", "Driver"},
            {"조수석", "Passenger"},
            {"창문 ", "Windows "},
            {"글래스", "Glass"},
            {"계기판", "Cluster"},
            {"시스템", "System"},
            {"벨소리", "Ringtone"},
            {"투명 ", "Clear "},
            {"한국어", "Korean"},
            {"첫줄", "Line 1"},
            {"2줄", "Line 2"},
            {"3줄", "Line 3"},
            {"없음", "None"},
            {"닫기", "Close"},
            {"성공", "OK"},
            {"값 ", "value "},
            {"누적", "Odo"},
            {"배기", "Exhaust"},
            {"벨트", "Belts"},
            {"부하", "Load"},
            {"시트", "Seats"},
            {"외기", "Outside"},
            {"운행", "Run"},
            {"전압", "Volts"},
            {"조향", "Steering"},
            {"주행", "Drive"},
            {"토크", "Torque"},
            {"흡기", "Intake"},
            {"연비", "Economy"},
            {"연료", "Fuel"},
            {"기어", "Gear"},
            {"모드", "Mode"},
            {"속도", "Speed"},
            {"열선", "Heat"},
            {"통풍", "Vent"},
            {"체결", "Fastened"},
            {"풀림", "Unfastened"},
            {"앞왼", "FL"},
            {"앞오", "FR"},
            {"뒤왼", "RL"},
            {"뒤오", "RR"},
            {"항목", "Items"},
            {"점검", "Check"},
            {"테마", "Theme"},
            {"기본", "Default"},
            {"타일", "Tiles"},
            {"순정", "Stock"},
            {"항상", "Always"},
            {"끄기", "Off"},
            {"음악", "Music"},
            {"알림", "Notification"},
            {"알람", "Alarm"},
            {"흰색", "White"},
            {"노랑", "Yellow"},
            {"하늘", "Sky"},
            {"초록", "Green"},
            {"주황", "Orange"},
            {"검정", "Black"},
            {"남색", "Navy"},
            {"회색", "Grey"},
            {"파랑", "Blue"},
            {"약 ", "~"},
            {"끔", "Off"},
    };

    public static String t(String s) {
        if (!en || s == null || s.length() == 0) return s;
        boolean ko = false;
        for (int i = 0; i < s.length() && !ko; i++) ko = s.charAt(i) >= 0xAC00 && s.charAt(i) <= 0xD7A3;
        if (!ko) return s;
        for (String[] d : D) if (s.indexOf(d[0]) >= 0) s = s.replace(d[0], d[1]);
        s = s.replaceAll("(\\d+)시간 ", "$1h ").replaceAll("(\\d+)분", "$1 min").replaceAll("(\\d+)회", "$1×")
                .replaceAll("(?<!\\d)1장", "1 page").replaceAll("(\\d+)장", "$1 pages").replaceAll("(\\d+)개", "$1");
        return s;
    }

    public static CharSequence t(CharSequence s) {
        return s instanceof String ? t((String) s) : s;
    }

    public static String[] t(String[] a) {
        String[] r = new String[a.length];
        for (int i = 0; i < a.length; i++) r[i] = t(a[i]);
        return r;
    }

    /** setText 할 때 언어를 바꾸는 TextView */
    public static class Text extends TextView {
        public Text(Context c) {
            super(c);
        }

        @Override
        public void setText(CharSequence text, BufferType type) {
            super.setText(t(text), type);
        }
    }

    /** setText 할 때 언어를 바꾸는 Button */
    public static class Btn extends Button {
        public Btn(Context c) {
            super(c);
        }

        @Override
        public void setText(CharSequence text, BufferType type) {
            super.setText(t(text), type);
        }
    }
}
