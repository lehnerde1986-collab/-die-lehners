package de.lehner.familienapp;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Startbildschirm-Widget: Aufgaben von heute (alle Familienmitglieder), antippen = abhaken. */
public class TodoWidget extends AppWidgetProvider {
    static final String PREF = "lhwidget";
    static final String TICK = "de.lehner.familienapp.WIDGET_TICK";
    static final String TAP = "de.lehner.familienapp.WIDGET_TAP";

    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date()); }

    static JSONObject data(Context c) {
        try {
            String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("days", null);
            return s == null ? null : new JSONObject(s);
        } catch (Exception e) { return null; }
    }

    /** Aufgaben von heute, oder null wenn die App länger nicht offen war. Wartende Abhak-Wünsche sind schon eingerechnet. */
    static JSONArray items(Context c) {
        try {
            JSONObject d = data(c);
            if (d == null || d.optJSONObject("days") == null) return null;
            JSONArray a = d.optJSONObject("days").optJSONArray(today());
            if (a == null) return null;
            JSONObject q = queue(c);
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.optJSONObject(k);
                if (o != null && q.has(o.optString("i"))) o.put("d", q.optInt(o.optString("i")));
            }
            return a;
        } catch (Exception e) { return null; }
    }

    static JSONObject queue(Context c) {
        try { return new JSONObject(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("queue", "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    /** Für die App: wartende Abhak-Wünsche abholen (und leeren). */
    static synchronized String takeQueue(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String q = p.getString("queue", "{}");
        p.edit().remove("queue").apply();
        return q;
    }

    /** Abhak-Wünsche entfernen, die die App schon übernommen hat (gleicher Stand). */
    static synchronized void pruneQueue(Context c, String json) {
        try {
            JSONObject q = queue(c);
            if (q.length() == 0) return;
            JSONArray a = new JSONObject(json).optJSONObject("days").optJSONArray(today());
            if (a == null) return;
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.optJSONObject(k);
                if (o != null && q.has(o.optString("i")) && q.optInt(o.optString("i")) == o.optInt("d")) q.remove(o.optString("i"));
            }
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("queue", q.toString()).commit();
        } catch (Exception ignored) {}
    }

    static synchronized void toggle(Context c, String id, int cur) {
        if (id == null || id.isEmpty()) return;
        try {
            JSONObject q = queue(c);
            q.put(id, cur == 1 ? 0 : 1);
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("queue", q.toString()).apply();
        } catch (Exception ignored) {}
    }

    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, TodoWidget.class));
        if (ids == null || ids.length == 0) return;
        for (int id : ids) draw(c, m, id);
        m.notifyAppWidgetViewDataChanged(ids, R.id.wlist);
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id);
        m.notifyAppWidgetViewDataChanged(ids, R.id.wlist);
        scheduleMidnight(c);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        if (TAP.equals(a)) {
            String tid = i.getStringExtra("id");
            int cur = i.getIntExtra("d", 0);
            JSONArray it = items(c);
            if (it != null) for (int k = 0; k < it.length(); k++) { JSONObject o = it.optJSONObject(k); if (o != null && o.optString("i").equals(tid)) cur = o.optInt("d"); }
            toggle(c, tid, cur);
            refreshAll(c);
            MainActivity.flushWidget();
            // sofort direkt in die Familien-Daten schreiben (echte Aufgaben, z. B. aus der Pension)
            boolean real = false;
            if (it != null) for (int k = 0; k < it.length(); k++) { JSONObject o = it.optJSONObject(k); if (o != null && o.optString("i").equals(tid)) real = o.optInt("r") == 1; }
            JSONObject dat = data(c);
            JSONObject sy = dat == null ? null : dat.optJSONObject("sync");
            if (real && sy != null) {
                final PendingResult pr = goAsync();
                final String code = sy.optString("c"), me = sy.optString("me");
                final boolean want = cur != 1;
                new Thread(() -> { try { FamSync.setDone(c.getApplicationContext(), code, me, tid, want); } finally { pr.finish(); } }).start();
            }
            return;
        }
        if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            refreshAll(c);
            CalData.refreshAll(c);
            scheduleMidnight(c);
        }
    }

    @Override public void onEnabled(Context c) { scheduleMidnight(c); }

    static void scheduleMidnight(Context c) {
        try {
            Calendar k = Calendar.getInstance();
            k.add(Calendar.DAY_OF_YEAR, 1);
            k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 1); k.set(Calendar.SECOND, 0);
            Intent i = new Intent(c, TodoWidget.class).setAction(TICK);
            PendingIntent pi = PendingIntent.getBroadcast(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC, k.getTimeInMillis(), pi);
        } catch (Exception ignored) {}
    }

    static void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_todo);
        String d = new SimpleDateFormat("EE dd.MM.", Locale.GERMANY).format(new Date()).replaceFirst("^(\\p{L}+)\\.", "$1");
        v.setTextViewText(R.id.wdate, "Heute · " + d);
        CalData.bg(c, v, id);
        JSONArray it = items(c);
        int all = it == null ? 0 : it.length(), done = 0;
        if (it != null) for (int k = 0; k < it.length(); k++) if (it.optJSONObject(k) != null && it.optJSONObject(k).optInt("d") == 1) done++;
        v.setTextViewText(R.id.wcount, all == 0 ? "" : done + " von " + all + " ✓");
        v.setProgressBar(R.id.wbar, Math.max(all, 1), done, false);
        v.setViewVisibility(R.id.wbar, all == 0 ? View.GONE : View.VISIBLE);
        v.setTextViewText(R.id.wempty, it == null ? "Bitte die App kurz öffnen" : "Heute keine Aufgaben 🎉");

        if (android.os.Build.VERSION.SDK_INT >= 31) {
            TodoWidgetService.F f = new TodoWidgetService.F(c);
            f.onDataSetChanged();
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(1);
            for (int k = 0; k < f.getCount(); k++) b.addItem(k, f.getViewAt(k));
            v.setRemoteAdapter(R.id.wlist, b.build());
        } else {
            Intent svc = new Intent(c, TodoWidgetService.class);
            svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            v.setRemoteAdapter(R.id.wlist, svc);
        }
        v.setEmptyView(R.id.wlist, R.id.wempty);

        Intent op = new Intent(c, MainActivity.class).putExtra("open", "todo:today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 3, op, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.whead, pi);
        v.setOnClickPendingIntent(R.id.wgear, CalData.config(c, id));
        v.setOnClickPendingIntent(R.id.wempty, pi);
        Intent tap = new Intent(c, TodoWidget.class).setAction(TAP);
        PendingIntent tpl = PendingIntent.getBroadcast(c, 5, tap, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        v.setPendingIntentTemplate(R.id.wlist, tpl);
        m.updateAppWidget(id, v);
    }
}
