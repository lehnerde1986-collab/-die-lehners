package de.lehner.familienapp;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Listen für „Terminliste“ (mehrere Tage) und „Woche“ (gewählter Tag). */
public class CalListService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new F(getApplicationContext(), intent.getStringExtra("mode"), intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    static class Row { String head; JSONObject ev; String date; }

    static class F implements RemoteViewsFactory {
        final Context c; final String mode; final int wid;
        final List<Row> rows = new ArrayList<>();
        JSONObject dd;
        F(Context c, String mode, int wid) { this.c = c; this.mode = mode == null ? "list" : mode; this.wid = wid; }
        public void onCreate() {}
        public void onDataSetChanged() {
            rows.clear();
            JSONObject d = CalData.load(c);
            dd = d;
            if (d == null) return;
            Calendar k = Calendar.getInstance();
            if ("week".equals(mode)) {
                k.add(Calendar.DAY_OF_YEAR, CalBase.state(c, "sel_" + wid));
                String ds = CalData.iso(k);
                for (JSONObject o : CalData.list(d, ds)) { Row r = new Row(); r.ev = o; r.date = ds; rows.add(r); }
                return;
            }
            for (int i = 0; i < 14; i++) {
                String ds = CalData.iso(k);
                List<JSONObject> l = CalData.list(d, ds);
                if (!l.isEmpty() || i == 0) {
                    Row h = new Row();
                    h.head = i == 0 ? "Heute · " + CalData.dayLabel(k) : i == 1 ? "Morgen · " + CalData.dayLabel(k) : CalData.dayLabel(k);
                    h.date = ds; rows.add(h);
                    if (l.isEmpty()) { Row r = new Row(); r.date = ds; rows.add(r); }
                    for (JSONObject o : l) { Row r = new Row(); r.ev = o; r.date = ds; rows.add(r); }
                }
                k.add(Calendar.DAY_OF_YEAR, 1);
            }
        }
        public void onDestroy() { rows.clear(); }
        public int getCount() { return rows.size(); }
        public RemoteViews getViewAt(int p) {
            Row r = p < rows.size() ? rows.get(p) : null;
            if (r != null && r.head != null) {
                RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_row_head);
                v.setTextViewText(R.id.hd, r.head);
                v.setOnClickFillInIntent(R.id.hd, new Intent().putExtra("open", "cal:" + r.date));
                return v;
            }
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_row_ev);
            if (r == null) return v;
            if (r.ev == null) {
                v.setTextViewText(R.id.etitle, "Keine Termine");
                v.setTextColor(R.id.etitle, Color.parseColor("#9AA1AA"));
                v.setViewVisibility(R.id.ebar, View.INVISIBLE);
                v.setTextViewText(R.id.etime, "");
                v.setOnClickFillInIntent(R.id.er, new Intent().putExtra("open", "cal:" + r.date));
                return v;
            }
            JSONObject o = r.ev;
            boolean done = o.optInt("dn") == 1;
            v.setInt(R.id.ebar, "setColorFilter", CalData.col(o.optString("c")));
            v.setTextViewText(R.id.etime, CalData.timeText(o));
            v.setTextViewText(R.id.etitle, o.optString("x") + (done ? "  ✓" : ""));
            android.graphics.Bitmap avb = CalData.avatar(dd, o);
            if (avb != null) { v.setImageViewBitmap(R.id.eav, avb); v.setViewVisibility(R.id.eav, View.VISIBLE); }
            v.setTextColor(R.id.etitle, Color.parseColor(done ? "#9AA1AA" : "#22252B"));
            CharSequence w = CalData.who(o);
            String end = o.optString("e");
            CharSequence sub = end.isEmpty() ? w : (w.length() == 0 ? "bis " + end : new android.text.SpannableStringBuilder(w).append(" · bis ").append(end));
            v.setTextViewText(R.id.ewho, sub);
            v.setViewVisibility(R.id.ewho, sub.length() == 0 ? View.GONE : View.VISIBLE);
            v.setOnClickFillInIntent(R.id.er, new Intent().putExtra("open", "cal:" + r.date));
            return v;
        }
        public RemoteViews getLoadingView() { return null; }
        public int getViewTypeCount() { return 2; }
        public long getItemId(int p) { return p; }
        public boolean hasStableIds() { return false; }
    }
}
