package com.palisade.canbridge;

import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** ID별 한 줄: ID / Hz / DLC / DATA. 최근 갱신된 줄은 잠깐 하이라이트. */
public class RowAdapter extends RecyclerView.Adapter<RowAdapter.VH> {

    private List<LiveStore.Row> rows = new ArrayList<>();

    public void setRows(List<LiveStore.Row> r) {
        rows = r;
        notifyDataSetChanged();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tv;
        VH(TextView t) { super(t); tv = t; }
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        TextView tv = new TextView(parent.getContext());
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(13);
        tv.setPadding(8, 6, 8, 6);
        tv.setGravity(Gravity.START);
        return new VH(tv);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        LiveStore.Row r = rows.get(pos);
        String line = String.format("%-8s %5.0fHz  %d  %s",
                r.idHex(), r.hz, r.dlc, r.dataHex());
        h.tv.setText(line);
        // 최근 200ms 내 갱신이면 초록 하이라이트
        boolean fresh = (System.currentTimeMillis() - r.lastMs) < 200;
        h.tv.setTextColor(fresh ? Color.parseColor("#2E7D32") : Color.DKGRAY);
    }

    @Override
    public int getItemCount() { return rows.size(); }
}
