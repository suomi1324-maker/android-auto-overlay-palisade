package com.palisade.obd;

import java.util.regex.Pattern;

/**
 * 어댑터로 보내는 모든 명령이 이 허용 목록을 지나야 합니다 (읽기 전용 보장).
 *
 * 허용:
 *  - 어댑터 자체 설정 AT 명령 일부 (초기화, 에코·줄바꿈·공백·헤더, 프로토콜 자동, 버전, 전압, 응답 대기 시간, 어댑터 절전 ATLP)
 *  - OBD Mode 01 (현재 값 보기) "01xx"
 *  - Mode 09 의 지원 목록 "0900" 하나 (차대번호 0902 등 식별 정보는 요청하지 않음)
 *  - 고장코드 읽기: 저장 03, 대기 07, 영구 0A
 *  - 타이어 공기압 읽기 하나: BCM(7A0) 으로 헤더를 바꿔 ReadDataByIdentifier 22 C00B (읽기 서비스) 를 묻고
 *    기본 헤더(7DF)로 되돌림. 현대·기아 BCM 의 TPMS 값 자리로 알려진 것.
 *  - 변속기 읽기 둘: 헤더 7E1 로 22 01A0, 22 01A4 (기어 단수·레버·미션오일 온도, OBDb 신호 정의). 끝나면 7DF 로 되돌림.
 *  다른 헤더·다른 22 요청은 거부합니다.
 *
 * 고장코드 지우기(04)는 이 목록에 없습니다. 사용자가 직접 지시한 지우기 절차만 {@link #checkClear} 로 보낼 수 있습니다.
 * 그 밖의 것(모니터 ATMA, 프로토콜 고정·헤더 지정 ATSH, 임의 CAN 송신, 진단 세션·쓰기 서비스 등)은 모두 거부합니다.
 */
public final class Guard {
    private Guard() {}

    private static final Pattern ALLOW = Pattern.compile(
        "AT(Z|WS|E0|L0|S0|S1|H0|H1|SP0|I|@1|DP|DPN|RV|AT1|AT2|LP|ST[0-9A-F]{2})"
        + "|01[0-9A-F]{2}"
        + "|0900"
        + "|03|07|0A"
        + "|ATSH7A0|ATSH7DF|22C00B"
        // 변속기(7E1) 읽기만: 22 01A0 (레버·미션오일 온도·단수), 22 01A4 (현재·다음 단수). 출처 OBDb.
        + "|ATSH7E1|2201A0|2201A4"
        // 엔진(7E0) DPF 기록 읽기만: 22 ED03 (재생 후 주행거리·차압·재생 횟수). 출처 OBDb.
        // 22 ED01 (연료 온도), 22 ED05 (엔진 쪽 기어 단수·크랭크 토크) 도 읽기만.
        + "|ATSH7E0|22ED01|22ED03|22ED05|22ED27"
        // 1.0.3: 엔진(7E0) 22 ED07 (엔진오일 온도), ED29 (황 누적량), ED94 (매연 포집량), E0F1 (배기 체적 유량). 출처 OBDb.
        + "|22ED07|22ED29|22ED94|22E0F1"
        // 계기판(7C6) 22 B002 (연료량·계기판 전압) 읽기만. 출처 OBDb.
        + "|ATSH7C6|22B002"
        // IBU(770) 22 BC09 (상향등·하향등 켜짐) 읽기만. 출처 OBDb.
        + "|ATSH770|22BC09"
        // 1.2.4: 타이어 공기압 다른 경로 읽기만: 22 C002 (OBDb 에선 TPMS 센서 정보). 7DF·770 헤더는 위에 있음.
        + "|22C002");

    public static boolean allowed(String cmd) {
        if (cmd == null) return false;
        return ALLOW.matcher(cmd).matches();
    }

    /** 허용되지 않으면 SecurityException. 공백·대소문자를 정리한 명령을 돌려줍니다. */
    public static String check(String cmd) {
        String c = cmd == null ? "" : cmd.replace(" ", "").toUpperCase(java.util.Locale.US);
        if (!allowed(c)) throw new SecurityException("읽기 전용 허용 목록에 없는 명령: " + c);
        return c;
    }

    /** 고장코드 지우기 전용: 정확히 "04" 하나만 통과합니다. Elm.clearCodes() 만 부릅니다. */
    public static String checkClear(String cmd) {
        String c = cmd == null ? "" : cmd.replace(" ", "").toUpperCase(java.util.Locale.US);
        if (!c.equals("04")) throw new SecurityException("지우기 절차에서 허용되지 않는 명령: " + c);
        return c;
    }
}
