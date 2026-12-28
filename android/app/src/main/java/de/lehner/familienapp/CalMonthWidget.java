package de.lehner.familienapp;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.graphics.Color;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Monatsansicht mit Terminnamen (wie Business Calendar). */
public class CalMonthWidget extends CalBase {
    static final int[] SP = {0, R.layout.cal_sp1, R.layout.cal_sp2, R.layout.cal_sp3, R.layout.cal_sp4, R.layout.cal_sp5, R.layout.cal_sp6, R.layout.cal_sp7};
    static final int[] GP = {0, R.layout.cal_gp1, R.layout.cal_gp2, R.layout.cal_gp3, R.layout.cal_gp4, R.layout.cal_gp5, R.layout.cal_gp6, R.layout.cal_gp7};
    /** Wie viele Termin-Reihen pro Woche ganz hineinpassen, und ob zweizeilig. */
    static int[] fit(Context c, AppWidgetManager m, int id, int weeks) {
        int h = 0;
        try {
            android.os.Bundle o = m.getAppWidgetOptions(id);
            boolean land = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            h = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        } catch (Exception ignored) {}
        if (h <= 0) return new int[]{2, 1};
        float fs = Math.max(1f, c.getResources().getConfiguration().fontScale);
        float space = (h - 18 - 48 - 26 * fs) / (float) weeks - 1 - 21 * fs - 4;
        float two = 32 * fs + 4, oneL = 16 * fs + 4;
        if (space >= 3 * two) return new int[]{3, 2};
        if (space >= 2 * two) return new int[]{2, 2};
        int one = (int) Math.floor(space / oneL);
        return new int[]{Math.max(1, Math.min(4, one)), 1};
    }

    /** Schriftgröße der Tageszahlen passend zur Widget-Größe (in sp), damit nichts abgeschnitten wird. */
    static float numSize(Context c, AppWidgetManager m, int id, int weeks) {
        try {
            android.os.Bundle o = m.getAppWidgetOptions(id);
            boolean land = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            int h = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            int w = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            if (h <= 0 || w <= 0) return 15f;
            float fs = Math.max(0.8f, c.getResources().getConfiguration().fontScale);
            float rowH = (h - 18 - 48 - 26 * fs) / (float) weeks - 1;
            float byH = rowH / 1.45f / fs;
            float byW = (w - 16) / 7f / 2.1f / fs;
            return Math.max(10f, Math.min(26f, Math.min(byH, byW)));
        } catch (Exception e) { return 15f; }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) { draw(c, m, id); }

    /** Tag antippen: nur auswählen (To-Do-Widget zeigt diesen Tag); nochmal tippen = App öffnen. */
    static android.app.PendingIntent dayTap(Context c, String day, int req) {
        android.content.Intent i = new android.content.Intent(c, WidgetTap.class).putExtra("op", "day").putExtra("date", day)
            .setData(android.net.Uri.parse("lhday:" + day))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION | android.content.Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        return android.app.PendingIntent.getActivity(c, 20000 + req, i, android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
    }

    static class Seg { JSONObject o; int a, b; String date; }

    @Override
    void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_month);
        CalData.bg(c, v, id);
        JSONObject d = CalData.load(c);
        int off = state(c, "moff_" + id);
        Calendar month = Calendar.getInstance();
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.add(Calendar.MONTH, off);
        Calendar now = Calendar.getInstance();
        String td = CalData.today();
        String selD = TodoWidget.selRaw(c);
        v.setTextViewText(R.id.mname, CalData.monthShort(month));
        v.setTextViewText(R.id.mtoday, String.valueOf(now.get(Calendar.DAY_OF_MONTH)));
        v.setOnClickPendingIntent(R.id.mprev, CalData.action(c, CalMonthWidget.class, NAV, id, -1, 300 + (id % 1000) * 3));
        v.setOnClickPendingIntent(R.id.mnext, CalData.action(c, CalMonthWidget.class, NAV, id, 1, 301 + (id % 1000) * 3));
        v.setOnClickPendingIntent(R.id.mtoday, CalData.action(c, CalMonthWidget.class, NAV, id, 0, 302 + (id % 1000) * 3));
        v.setOnClickPendingIntent(R.id.madd, CalData.open(c, "newev", 27));
        v.setOnClickPendingIntent(R.id.wgear, CalData.config(c, id));
        v.setOnClickPendingIntent(R.id.mname, CalData.open(c, "cal", 28));
        v.removeAllViews(R.id.mgrid);
        Calendar k = CalDotWidget.gridStart(month);
        int wk = CalDotWidget.weeks(month), mon = month.get(Calendar.MONTH);
        float nsz = numSize(c, m, id, wk);
        for (int w = 0; w < wk; w++) {
            RemoteViews week = new RemoteViews(c.getPackageName(), R.layout.cal_mweek);
            String[] ds = new String[7];
            Calendar kk = (Calendar) k.clone();
            for (int i = 0; i < 7; i++) { ds[i] = CalData.iso(kk); kk.add(Calendar.DAY_OF_YEAR, 1); }
            // Abschnitte sammeln
            List<Seg> multi = new ArrayList<>(), single = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < 7; i++) {
                for (JSONObject o : CalData.list(d, ds[i])) {
                    String s = o.optString("s"), z = o.optString("z");
                    if (!s.isEmpty() && !z.isEmpty()) {
                        String key = o.optString("i") + s;
                        if (seen.contains(key)) continue;
                        seen.add(key);
                        Seg g = new Seg(); g.o = o; g.a = i; g.b = i;
                        for (int j = i; j < 7; j++) if (ds[j].compareTo(z) <= 0) g.b = j;
                        g.date = ds[i]; multi.add(g);
                    } else { Seg g = new Seg(); g.o = o; g.a = i; g.b = i; g.date = ds[i]; single.add(g); }
                }
            }
            multi.sort((x, y) -> (y.b - y.a) - (x.b - x.a));
            List<Seg> all = new ArrayList<>(multi); all.addAll(single);
            int[] ft = fit(c, m, id, wk);
            int LANES = 0, LINES = ft[1]; // nur Eselsohr mit Anzahl, keine Einträge
            Seg[][] lane = new Seg[LANES][7];
            int[] over = new int[7];
            for (Seg g : all) {
                int L = -1;
                for (int l = 0; l < LANES && L < 0; l++) {
                    boolean free = true;
                    for (int j = g.a; j <= g.b; j++) if (lane[l][j] != null) { free = false; break; }
                    if (free) L = l;
                }
                if (L < 0) { for (int j = g.a; j <= g.b; j++) over[j]++; continue; }
                for (int j = g.a; j <= g.b; j++) lane[L][j] = g;
            }
            // Zahlenreihe
            for (int i = 0; i < 7; i++) {
                RemoteViews nc = new RemoteViews(c.getPackageName(), R.layout.cal_ncell);
                Calendar ck = CalData.cal(ds[i]);
                boolean t = ds[i].equals(td), other = ck.get(Calendar.MONTH) != mon;
                nc.setTextViewText(R.id.nct, String.valueOf(ck.get(Calendar.DAY_OF_MONTH)));
                nc.setTextViewTextSize(R.id.nct, android.util.TypedValue.COMPLEX_UNIT_SP, nsz);
nc.setViewVisibility(R.id.ncear, over[i] > 0 ? android.view.View.VISIBLE : android.view.View.GONE);
                nc.setTextViewText(R.id.ncm, over[i] > 0 ? String.valueOf(Math.min(over[i], 9)) : "");
                nc.setTextColor(R.id.nct, t ? Color.WHITE : other ? Color.parseColor("#C3C7CD") : i == 6 ? Color.parseColor("#D4382C") : Color.parseColor("#22252B"));
                if (t) nc.setInt(R.id.nct, "setBackgroundResource", t && ds[i].equals(selD) ? R.drawable.w_todaysel : R.drawable.w_todaynum);
                else if (ds[i].equals(selD)) nc.setInt(R.id.nct, "setBackgroundResource", R.drawable.w_selnum);
                nc.setOnClickPendingIntent(R.id.nc, dayTap(c, ds[i], CalDotWidget.req(ck)));
                week.addView(R.id.nrow, nc);
            }
            // Spuren
            for (int l = 0; l < LANES; l++) {
                RemoteViews ln = new RemoteViews(c.getPackageName(), R.layout.cal_lane);
                int j = 0;
                boolean any = false;
                while (j < 7) {
                    Seg g = lane[l][j];
                    if (g == null) {
                        int e = j;
                        while (e < 7 && lane[l][e] == null) e++;
                        ln.addView(R.id.ln, new RemoteViews(c.getPackageName(), GP[e - j]));
                        j = e;
                        continue;
                    }
                    any = true;
                    int n = g.b - j + 1;
                    RemoteViews sp = new RemoteViews(c.getPackageName(), SP[n]);
                    JSONObject o = g.o;
                    int col = CalData.col(o.optString("c"));
                    int bg = CalData.pastel(col, 0.5f);
                    boolean dn = o.optInt("dn") == 1;
                    if (dn) bg = CalData.pastel(bg, 0.55f);
                    sp.setInt(R.id.spb, "setColorFilter", bg);
                    sp.setTextColor(R.id.spt, dn ? Color.parseColor("#7A8089") : Color.parseColor("#22252B"));
                    android.graphics.Bitmap avb = CalData.avatar(d, o);
                    if (avb != null) { sp.setImageViewBitmap(R.id.spav, avb); sp.setViewVisibility(R.id.spav, android.view.View.VISIBLE); }
                    sp.setTextViewText(R.id.spt, avb != null ? o.optString("x").replace("🎂 ", "") : o.optString("x"));
                    sp.setInt(R.id.spt, "setMaxLines", n > 1 ? 1 : LINES);
                    sp.setOnClickPendingIntent(R.id.spt, dayTap(c, ds[j], CalDotWidget.req(CalData.cal(ds[j]))));
                    ln.addView(R.id.ln, sp);
                    j = g.b + 1;
                }
                if (any) week.addView(R.id.lanes, ln);
            }
            // ganze Tagesspalte antippbar (Zahl und Einträge)
            for (int i = 0; i < 7; i++) {
                RemoteViews tc = new RemoteViews(c.getPackageName(), R.layout.cal_tap);
                tc.setOnClickPendingIntent(R.id.tapc, dayTap(c, ds[i], CalDotWidget.req(CalData.cal(ds[i]))));
                week.addView(R.id.taprow, tc);
            }
            v.addView(R.id.mgrid, week);
            k.add(Calendar.DAY_OF_YEAR, 7);
        }
        m.updateAppWidget(id, v);
    }
}
