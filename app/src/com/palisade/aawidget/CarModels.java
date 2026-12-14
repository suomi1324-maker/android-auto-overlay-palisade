package com.palisade.aawidget;

/**
 * 차종 목록 (1.0.6): 5세대 내비(Gen5W)를 쓰는 현대·기아·제네시스 차. 차종마다 고를 수 있는 엔진 종류만 다릅니다.
 * OBD 로 읽는 요청(변속기 7E1 01A0/01A4, 차체 7A0 C00B, IBU 770 BC09, 엔진 7E0 ED05 등)은 OBDb 공개 정의에서
 * 이 차들이 모두 같은 번호를 쓰고, 다른 점(타이어 공기압 배치, 라이트 비트, 2025~ 단수 위치)은 응답을 보고 고릅니다.
 * 엔진 글자: D 디젤, G 가솔린, H 하이브리드, L LPG, E 전기.
 */
final class CarModels {
    private CarModels() {}

    static final String K_MODEL = "carModel";

    static final String[][] LIST = {
            {"palisade", "팰리세이드 (LX2)", "Palisade (LX2)", "DG"},
            {"santafe", "싼타페 (TM)", "Santa Fe (TM)", "DGH"},
            {"sorento", "쏘렌토 (MQ4)", "Sorento (MQ4)", "DGH"},
            {"carnival", "카니발 (KA4)", "Carnival (KA4)", "DG"},
            {"mohave", "모하비 (HM)", "Mohave (HM)", "D"},
            {"tucson", "투싼 (NX4)", "Tucson (NX4)", "DGH"},
            {"sportage", "스포티지 (NQ5)", "Sportage (NQ5)", "DGHL"},
            {"staria", "스타리아", "Staria", "DL"},
            {"sonata", "쏘나타 (DN8)", "Sonata (DN8)", "GHL"},
            {"k5", "K5 (DL3)", "K5 (DL3)", "GHL"},
            {"grandeur", "그랜저 (IG)", "Grandeur (IG)", "GHL"},
            {"k7", "K7 (YG)", "K7 (YG)", "GHL"},
            {"k8", "K8 (GL3)", "K8 (GL3)", "GHL"},
            {"avante", "아반떼 (CN7)", "Avante (CN7)", "GHL"},
            {"k3", "K3 (BD)", "K3 (BD)", "G"},
            {"kona", "코나 (OS)", "Kona (OS)", "DGHE"},
            {"seltos", "셀토스", "Seltos", "G"},
            {"niro", "니로", "Niro", "HE"},
            {"ioniq", "아이오닉 (AE)", "Ioniq (AE)", "HE"},
            {"veloster", "벨로스터 (JS)", "Veloster (JS)", "G"},
            {"venue", "베뉴", "Venue", "G"},
            {"stinger", "스팅어", "Stinger", "G"},
            {"soul", "쏘울 (SK3)", "Soul (SK3)", "GE"},
            {"g70", "제네시스 G70", "Genesis G70", "G"},
            {"g80", "제네시스 G80", "Genesis G80", "DG"},
            {"g90", "제네시스 G90", "Genesis G90", "G"},
            {"gv70", "제네시스 GV70", "Genesis GV70", "DG"},
            {"gv80", "제네시스 GV80", "Genesis GV80", "DG"},
            {"other", "기타 현대·기아", "Other Hyundai / Kia", "DGHLE"},
    };

    /** 엔진 글자 → 설정 값·이름 */
    static final String[][] ENGINES = {
            {"D", "diesel", "디젤"}, {"G", "gas", "가솔린"}, {"H", "hybrid", "하이브리드"}, {"L", "lpg", "LPG"}, {"E", "ev", "전기"},
    };

    static String[] get(String key) {
        for (String[] m : LIST) if (m[0].equals(key)) return m;
        return LIST[0];
    }

    static String name(String[] m) {
        return I18n.english() ? m[2] : m[1];
    }
}
