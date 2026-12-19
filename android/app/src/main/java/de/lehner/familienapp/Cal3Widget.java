package de.lehner.familienapp;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.List;

public class Cal3Widget extends CalBase {
    static final int[] KH = {R.id.kh0, R.id.kh1, R.id.kh2}, KHB = {R.id.khb0, R.id.khb1, R.id.khb2},
            KHD = {R.id.khd0, R.id.khd1, R.id.khd2}, KHN = {R.id.khn0, R.id.khn1, R.id.khn2}, KB = {R.id.kb0, R.id.kb1, R.id.kb2};

    @Override
    void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_3);
        CalData.bg(c, v, id);
        JSONObject d = CalData.load(c);
        Calendar k = Calendar.getInstance();
        v.setOnClickPendingIntent(R.id.croot, CalData.open(c, "cal", 24));
        v.setOnClickPendingIntent(R.id.wgear, CalData.config(c, id));
        for (int i = 0; i < 3; i++) {
            String ds = CalData.iso(k);
            boolean t = i == 0;
            v.setInt(KHB[i], "setColorFilter", t ? Color.parseColor("#4B5059") : Color.parseColor("#F1F2F4"));
            v.setTextViewText(KHD[i], CalData.WD[k.get(Calendar.DAY_OF_WEEK) - 1]);
            v.setTextColor(KHD[i], t ? Color.parseColor("#D8DBE0") : Color.parseColor("#6B7280"));
            v.setTextViewText(KHN[i], String.valueOf(k.get(Calendar.DAY_OF_MONTH)));
            v.setTextColor(KHN[i], t ? Color.WHITE : Color.parseColor("#22252B"));
            v.setOnClickPendingIntent(KH[i], CalData.open(c, "cal:" + ds, 30 + i));
            v.removeAllViews(KB[i]);
            List<JSONObject> l = CalData.list(d, ds);
            int max = 7;
            for (int j = 0; j < l.size() && j < max; j++) {
                JSONObject o = l.get(j);
                RemoteViews b = new RemoteViews(c.getPackageName(), R.layout.cal_box);
                int col = CalData.col(o.optString("c"));
                boolean ad = o.optInt("ad") == 1;
                int bg = o.optInt("m") == 1 ? Color.parseColor("#E7E9EC") : ad ? CalData.pastel(col, 0.72f) : col;
                if (o.optInt("dn") == 1) bg = CalData.pastel(bg, 0.45f);
                b.setInt(R.id.bxb, "setColorFilter", bg);
                b.setTextColor(R.id.bxt, CalData.light(bg) ? Color.parseColor("#22252B") : Color.WHITE);
                SpannableStringBuilder s = new SpannableStringBuilder();
                String tt = o.optString("t");
                if (!tt.isEmpty()) {
                    s.append(tt).append(o.optString("e").isEmpty() ? "" : "–" + o.optString("e")).append("\n");
                    s.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, s.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                int st = s.length();
                s.append(o.optString("x"));
                if (ad) s.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), st, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                if (o.optInt("dn") == 1) s.append(" ✓");
                b.setTextViewText(R.id.bxt, s);
                android.graphics.Bitmap avb = CalData.avatar(d, o);
                if (avb != null) { b.setImageViewBitmap(R.id.bxav, avb); b.setViewVisibility(R.id.bxav, android.view.View.VISIBLE); }
                v.addView(KB[i], b);
            }
            if (l.size() > max) {
                RemoteViews b = new RemoteViews(c.getPackageName(), R.layout.cal_box);
                b.setInt(R.id.bxb, "setImageAlpha", 0);
                b.setTextColor(R.id.bxt, Color.parseColor("#6B7280"));
                b.setTextViewText(R.id.bxt, "+ " + (l.size() - max) + " weitere");
                v.addView(KB[i], b);
            }
            k.add(Calendar.DAY_OF_YEAR, 1);
        }
        m.updateAppWidget(id, v);
    }
}
