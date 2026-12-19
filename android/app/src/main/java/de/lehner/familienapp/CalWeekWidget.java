package de.lehner.familienapp;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.graphics.Color;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.Locale;

public class CalWeekWidget extends CalBase {
    static final int[] CELL = {R.id.wc0, R.id.wc1, R.id.wc2, R.id.wc3, R.id.wc4, R.id.wc5, R.id.wc6};
    static final int[] CB = {R.id.wcb0, R.id.wcb1, R.id.wcb2, R.id.wcb3, R.id.wcb4, R.id.wcb5, R.id.wcb6};
    static final int[] CD = {R.id.wcd0, R.id.wcd1, R.id.wcd2, R.id.wcd3, R.id.wcd4, R.id.wcd5, R.id.wcd6};
    static final int[] CN = {R.id.wcn0, R.id.wcn1, R.id.wcn2, R.id.wcn3, R.id.wcn4, R.id.wcn5, R.id.wcn6};
    static final int[] CT = {R.id.wct0, R.id.wct1, R.id.wct2, R.id.wct3, R.id.wct4, R.id.wct5, R.id.wct6};

    @Override
    void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_week);
        CalData.bg(c, v, id);
        JSONObject d = CalData.load(c);
        int sel = state(c, "sel_" + id);
        Calendar k = Calendar.getInstance();
        k.setMinimalDaysInFirstWeek(4); k.setFirstDayOfWeek(Calendar.MONDAY);
        v.setTextViewText(R.id.ctitle, "KW " + k.get(Calendar.WEEK_OF_YEAR) + " · " + new java.text.SimpleDateFormat("MMMM", Locale.GERMANY).format(k.getTime()));
        v.setOnClickPendingIntent(R.id.ctitle, CalData.open(c, "cal", 23));
        for (int i = 0; i < 7; i++) {
            boolean on = i == sel;
            int fg = on ? Color.WHITE : Color.parseColor("#22252B");
            v.setInt(CB[i], "setColorFilter", on ? Color.parseColor("#4B5059") : Color.parseColor("#F1F2F4"));
            v.setTextViewText(CD[i], CalData.WD[k.get(Calendar.DAY_OF_WEEK) - 1]);
            v.setTextColor(CD[i], on ? Color.parseColor("#D8DBE0") : Color.parseColor("#6B7280"));
            v.setTextViewText(CN[i], String.valueOf(k.get(Calendar.DAY_OF_MONTH)));
            v.setTextColor(CN[i], fg);
            v.setTextViewText(CT[i], CalData.dots(CalData.list(d, CalData.iso(k)), 3, on ? Color.WHITE : null));
            v.setOnClickPendingIntent(CELL[i], CalData.action(c, CalWeekWidget.class, SEL, id, i, 100 + (id % 1000) * 10 + i));
            k.add(Calendar.DAY_OF_YEAR, 1);
        }
        CalListWidget.list(c, v, id, "week", "Keine Termine");
        v.setOnClickPendingIntent(R.id.wgear, CalData.config(c, id));
        m.updateAppWidget(id, v);
    }
}
