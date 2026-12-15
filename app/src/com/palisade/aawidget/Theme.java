package com.palisade.aawidget;

import android.graphics.Typeface;

/**
 * 상태 창 테마 (설정 > 글씨·색 > 테마). 0 기본은 예전 모양 그대로이고 글자색·배경색 설정을 따릅니다.
 * 나머지는 디자인 시안 6개(글래스, 링, 캡슐, 계기판, 타일, 순정)를 옮긴 것이고, 투명도·크기 설정은 그대로 따릅니다.
 */
final class Theme {
    static final String[] NAMES = {"기본", "글래스", "링 게이지", "한 줄 캡슐", "계기판", "타일", "순정", "디지털 계기판 (전체 화면)", "디지털 계기판 (가운데 지도)", "미드나잇", "네온", "데이라이트", "카본", "디지털"};

    /** 1.0.8 에서 더한 테마 (설정 화면에서 NEW 표시). */
    static boolean isNew(int n) {
        return n == 13;
    }

    static final int CELL_PLAIN = 0, CELL_TILE = 1, CELL_RING = 2;
    static final int FONT_BOLD = 0, FONT_MONO = 1, FONT_LIGHT = 2, FONT_THIN = 3;

    int bg = -1;            // 창 배경 RGB, -1 = 배경색 설정
    int bg2 = -1;           // 아래쪽 그라데이션 RGB, -1 = 없음
    boolean noBox;          // 창 배경 없이 칸마다 배경 (타일)
    int value, label, sub;  // 글자색 ARGB, 0 = 글자색 설정에서 계산
    int accent = 0xFF38BDF8;
    int track = 0x33FFFFFF;
    int stroke = 0x6638BDF8;
    float strokeW = 2;
    float radius = 20;
    int font = FONT_BOLD;
    int cells = CELL_PLAIN;
    int cellBg;             // 타일 칸 RGB
    boolean oneRow;         // 큰 글씨 칸을 한 줄로 (캡슐)
    boolean header;         // 위쪽 제목 탭 (순정)
    int bar = FuelBar.ROUND;
    boolean labelTop;       // 이름을 값 위에 (계기판)
    boolean warnPill;
    boolean fullScreen;
    boolean digital;        // 1.4.0 디지털: 위쪽 빛 줄, 얇은 숫자, 칸 아래 게이지·그래프, 알약 칩
    boolean centerMap;      // 디지털 계기판 가운데 지도: 왼쪽·오른쪽 두 장만, 가운데는 지도가 보임     // 디지털 계기판: 화면 전체를 덮는 창 하나 (ClusterView)       // 경고 줄을 주황 바탕으로 (타일)

    static Theme get(int n) {
        Theme t = new Theme();
        switch (n) {
            case 1: // 글래스
                t.bg = 0x0F1720;
                t.value = 0xFFF8FAFC;
                t.label = 0xFF94A3B8;
                t.sub = 0xFFCBD5E1;
                t.stroke = 0x29FFFFFF;
                t.strokeW = 1;
                t.radius = 26;
                break;
            case 2: // 링 게이지
                t.bg = 0x0A0E14;
                t.value = 0xFFF8FAFC;
                t.label = 0xFF94A3B8;
                t.sub = 0xFFCBD5E1;
                t.stroke = 0;
                t.radius = 26;
                t.cells = CELL_RING;
                t.track = 0xFF273241;
                break;
            case 3: // 한 줄 캡슐
                t.bg = 0x0A0E14;
                t.value = 0xFFF8FAFC;
                t.label = 0xFF94A3B8;
                t.sub = 0xFFCBD5E1;
                t.stroke = 0x2E94A3B8;
                t.strokeW = 1;
                t.radius = 999;
                t.oneRow = true;
                t.bar = FuelBar.FLAT;
                break;
            case 4: // 계기판 (앰버)
                t.bg = 0x050505;
                t.value = 0xFFFFB020;
                t.label = 0xFF8A7350;
                t.sub = 0xFFB08A4A;
                t.accent = 0xFFFFB020;
                t.track = 0xFF3A2A0C;
                t.stroke = 0xFF2B2417;
                t.strokeW = 1;
                t.radius = 6;
                t.font = FONT_MONO;
                t.bar = FuelBar.SEGMENTS;
                t.labelTop = true;
                break;
            case 5: // 타일
                t.noBox = true;
                t.cellBg = 0x0A0E14;
                t.value = 0xFFF8FAFC;
                t.label = 0xFF94A3B8;
                t.sub = 0xFFE2E8F0;
                t.stroke = 0x2694A3B8;
                t.strokeW = 1;
                t.radius = 14;
                t.cells = CELL_TILE;
                t.warnPill = true;
                break;
            case 8: // 디지털 계기판 가운데 지도 (1.0.2)
                t.centerMap = true;
                // fall through
            case 7: // 디지털 계기판 (전체 화면, 1.0.2)
                t.bg = 0x05080E;
                t.value = 0xFFFFFFFF;
                t.label = 0xFF94A3B8;
                t.sub = 0xFFCBD5E1;
                t.fullScreen = true;
                break;
            case 9: // 미드나잇 (깊은 네이비 그라데이션, 파란 포인트)
                t.bg = 0x0B1220;
                t.bg2 = 0x070B14;
                t.value = 0xFFF2F6FC;
                t.label = 0xFF8698AE;
                t.sub = 0xFFC3D0E0;
                t.accent = 0xFF4C9DFF;
                t.track = 0xFF1E2A3B;
                t.stroke = 0x334C9DFF;
                t.strokeW = 1;
                t.radius = 24;
                break;
            case 10: // 네온 (어두운 바탕에 밝은 청록 값, 보라 포인트)
                t.bg = 0x0A0612;
                t.value = 0xFF5EEAFF;
                t.label = 0xFF9A7BD0;
                t.sub = 0xFFC9B5F0;
                t.accent = 0xFFB76BFF;
                t.track = 0xFF24183A;
                t.stroke = 0x66B76BFF;
                t.strokeW = 2;
                t.radius = 18;
                break;
            case 11: // 데이라이트 (밝은 바탕, 어두운 글씨 — 낮에)
                t.bg = 0xEDF1F6;
                t.value = 0xFF0F172A;
                t.label = 0xFF5B6B80;
                t.sub = 0xFF334155;
                t.accent = 0xFF2563EB;
                t.track = 0xFFCBD5E1;
                t.stroke = 0xFFCFD8E3;
                t.strokeW = 1;
                t.radius = 22;
                break;
            case 12: // 카본 (카본 그레이, 주황 포인트, 고정폭)
                t.bg = 0x121316;
                t.bg2 = 0x0B0C0E;
                t.value = 0xFFF5F5F5;
                t.label = 0xFF8A8A8A;
                t.sub = 0xFFBDBDBD;
                t.accent = 0xFFFF7A1A;
                t.track = 0xFF2A2B2E;
                t.stroke = 0xFF2A2B2E;
                t.strokeW = 1;
                t.radius = 12;
                t.font = FONT_MONO;
                break;
            case 13: // 디지털 (1.4.0, 형 시안 2)
                t.bg = 0x0A0D12;
                t.bg2 = 0x05070A;
                t.value = 0xFFFFFFFF;
                t.accent = 0xFF3DA9FF;
                t.track = 0x1AFFFFFF;
                t.stroke = 0x14FFFFFF;
                t.strokeW = 1;
                t.radius = 16;
                t.font = FONT_THIN;
                t.bar = FuelBar.FLAT;
                t.labelTop = true;
                t.digital = true;
                break;
            case 6: // 순정 느낌
                t.bg = 0x1B2A3D;
                t.bg2 = 0x0F1824;
                t.value = 0xFFFFFFFF;
                t.label = 0xFF7D8EA3;
                t.sub = 0xFF9FB0C4;
                t.accent = 0xFF4FA3FF;
                t.track = 0xFF24364B;
                t.stroke = 0xFF2C4058;
                t.strokeW = 1;
                t.radius = 4;
                t.font = FONT_LIGHT;
                t.header = true;
                t.bar = FuelBar.FLAT;
                break;
            default:
                break;
        }
        return t;
    }

    Typeface face(boolean bold) {
        if (font == FONT_MONO) return Typeface.create(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        if (font == FONT_THIN) return bold ? Typeface.create("sans-serif-thin", Typeface.NORMAL) : Typeface.DEFAULT;
        if (font == FONT_LIGHT) return bold ? Typeface.create("sans-serif", Typeface.NORMAL) : Typeface.create("sans-serif-light", Typeface.NORMAL);
        return bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
    }

    /** 링 게이지에 그릴 비율 (0~1). 모르면 -1 (빈 고리만). */
    static float ringFraction(String key, String value, float fuel) {
        if ("fuel".equals(key) || "range".equals(key)) return fuel;
        if (value == null) return -1;
        String num = value.replaceAll("[^0-9.\\-]", "");
        float v;
        try {
            v = Float.parseFloat(num);
        } catch (Throwable e) {
            return -1;
        }
        float f;
        if (value.endsWith("%")) f = v / 100f;
        else if ("battery".equals(key)) f = (v - 11.5f) / 3f;
        else if ("coolant".equals(key)) f = v / 120f;
        else if ("rpm".equals(key)) f = v / 5000f;
        else return -1;
        return Math.max(0f, Math.min(1f, f));
    }
}
