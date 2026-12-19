package de.lehner.familienapp;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.util.Calendar;
import java.util.List;

public class CalDotWidget extends CalBase {
    static int req(Calendar k) { return 5000 + (k.get(Calendar.YEAR) % 10) * 400 + k.get(Calendar.DAY_OF_YEAR); }

    /** Montag der ersten Woche des Monats. */
    static Calendar gridStart(Calendar month) {
        Calendar k = (Calendar) month.clone();
        k.set(Calendar.DAY_OF_MONTH, 1);
        int dow = (k.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Mo=0
        k.add(Calendar.DAY_OF_YEAR, -dow);
        return k;
    }
    static int weeks(Calendar month) {
        Calendar k = (Calendar) month.clone();
        k.set(Calendar.DAY_OF_MONTH, 1);
        int dow = (k.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        return (int) Math.ceil((dow + k.getActualMaximum(Calendar.DAY_OF_MONTH)) / 7.0);
    }

    @Override
    void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_mdot);
        CalData.bg(c, v, id);
        JSONObject d = CalData.load(c);
        Calendar now = Calendar.getInstance();
        String td = CalData.today();
        v.setTextViewText(R.id.ctitle, CalData.monthLong(now));
        v.setOnClickPendingIntent(R.id.ctitle, CalData.open(c, "cal", 25));
        v.removeAllViews(R.id.mgrid);
        v.setOnClickPendingIntent(R.id.wgear, CalData.config(c, id));
        Calendar k = gridStart(now);
        int wk = weeks(now), mon = now.get(Calendar.MONTH);
        for (int w = 0; w < wk; w++) {
            RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.cal_wrow);
            for (int i = 0; i < 7; i++) {
                RemoteViews cell = new RemoteViews(c.getPackageName(), R.layout.cal_dcell);
                String ds = CalData.iso(k);
                boolean t = ds.equals(td), other = k.get(Calendar.MONTH) != mon;
                cell.setTextViewText(R.id.dcn, String.valueOf(k.get(Calendar.DAY_OF_MONTH)));
                cell.setTextColor(R.id.dcn, t ? Color.WHITE : other ? Color.parseColor("#C3C7CD") : i == 6 ? Color.parseColor("#D4382C") : Color.parseColor("#22252B"));
                cell.setViewVisibility(R.id.dcb, t ? View.VISIBLE : View.GONE);
                List<JSONObject> l = CalData.list(d, ds);
                cell.setTextViewText(R.id.dct, other ? "" : CalData.dots(l, 3, t ? Color.WHITE : null));
                cell.setOnClickPendingIntent(R.id.dcn, CalData.open(c, "cal:" + ds, req(k)));
                row.addView(R.id.wr, cell);
                k.add(Calendar.DAY_OF_YEAR, 1);
            }
            v.addView(R.id.mgrid, row);
        }
        // nächster Termin
        JSONObject nx = null; String nxd = null;
        int nowM = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        Calendar s = Calendar.getInstance();
        for (int i = 0; i < 60 && nx == null; i++) {
            String ds = CalData.iso(s);
            for (JSONObject o : CalData.list(d, ds)) {
                if (o.optInt("dn") == 1 || o.optString("x").startsWith("⏰")) continue;
                String t = o.optString("t");
                if (i == 0 && !t.isEmpty()) {
                    String[] p = t.split(":");
                    try { if (Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]) < nowM) continue; } catch (Exception ignored) {}
                }
                if (i == 0 && t.isEmpty()) continue;
                nx = o; nxd = ds; break;
            }
            s.add(Calendar.DAY_OF_YEAR, 1);
        }
        if (nx == null) {
            v.setViewVisibility(R.id.nx, View.GONE);
        } else {
            v.setViewVisibility(R.id.nx, View.VISIBLE);
            v.setInt(R.id.nxbar, "setColorFilter", CalData.col(nx.optString("c")));
            v.setTextViewText(R.id.nxtime, nx.optString("t"));
            v.setTextViewText(R.id.nxtitle, nx.optString("x"));
            String when = nxd.equals(td) ? "heute" : CalData.dayLabel(CalData.cal(nxd));
            CharSequence w = CalData.who(nx);
            v.setTextViewText(R.id.nxsub, w.length() == 0 ? when : new android.text.SpannableStringBuilder(when + " · ").append(w));
            v.setOnClickPendingIntent(R.id.nx, CalData.open(c, "cal:" + nxd, 26));
        }
        m.updateAppWidget(id, v);
    }
}
