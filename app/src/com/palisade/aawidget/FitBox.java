package com.palisade.aawidget;

import android.content.Context;
import android.widget.LinearLayout;

/**
 * 창 틀입니다. 안드로이드 4.4는 WRAP_CONTENT 창을 처음에 대화상자 폭(좁은 폭)으로 재 보고,
 * 내용이 "좁다"고 알리지 않으면 그 폭에 고정합니다. 한 줄 글자는 그렇게 알리지 않아서 오른쪽이 잘렸습니다.
 * 여기서는 화면 폭으로 먼저 재 보고, 주어진 폭보다 넓으면 "좁다"고 알려 창이 내용만큼 넓어지게 합니다.
 */
public class FitBox extends LinearLayout {
    /** 넘지 않을 폭 px (미디어 칸 폭). 0 이면 화면 폭까지. */
    int maxWidth;

    public FitBox(Context c) {
        super(c);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int screen = getResources().getDisplayMetrics().widthPixels;
        if (maxWidth > 0) screen = Math.min(screen, maxWidth);
        int mode = MeasureSpec.getMode(widthSpec), avail = MeasureSpec.getSize(widthSpec);
        if (mode == MeasureSpec.AT_MOST && avail < screen) {
            super.onMeasure(MeasureSpec.makeMeasureSpec(screen, MeasureSpec.AT_MOST), heightSpec);
            if (getMeasuredWidth() > avail) {
                setMeasuredDimension(avail | MEASURED_STATE_TOO_SMALL, getMeasuredHeightAndState());
                return;
            }
        }
        if (mode != MeasureSpec.EXACTLY && maxWidth > 0) widthSpec = MeasureSpec.makeMeasureSpec(screen, MeasureSpec.AT_MOST);
        super.onMeasure(widthSpec, heightSpec);
    }
}
