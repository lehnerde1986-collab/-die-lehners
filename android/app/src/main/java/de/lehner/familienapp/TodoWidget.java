package de.lehner.familienapp;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Startbildschirm-Widget: Aufgaben von heute (alle Familienmitglieder). */
public class TodoWidget extends AppWidgetProvider {
    static final String PREF = "lhwidget";

    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date()); }

    /** Aufgaben von heute, oder null wenn die App länger nicht offen war. */
    static JSONArray items(Context c) {
        try {
            String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("days", null);
            if (s == null) return null;
            JSONObject days = new JSONObject(s).optJSONObject("days");
            if (days == null) return null;
            return days.optJSONArray(today());
        } catch (Exception e) { return null; }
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
        if ("de.lehner.familienapp.WIDGET_TICK".equals(a) || Intent.ACTION_TIME_CHANGED.equals(a)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(a) || Intent.ACTION_BOOT_COMPLETED.equals(a)) {
            refreshAll(c);
            scheduleMidnight(c);
        }
    }

    @Override public void onEnabled(Context c) { scheduleMidnight(c); }

    static void scheduleMidnight(Context c) {
        try {
            Calendar k = Calendar.getInstance();
            k.add(Calendar.DAY_OF_YEAR, 1);
            k.set(Calendar.HOUR_OF_DAY, 0); k.set(Calendar.MINUTE, 1); k.set(Calendar.SECOND, 0);
            Intent i = new Intent(c, TodoWidget.class).setAction("de.lehner.familienapp.WIDGET_TICK");
            PendingIntent pi = PendingIntent.getBroadcast(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC, k.getTimeInMillis(), pi);
        } catch (Exception ignored) {}
    }

    static void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_todo);
        String d = new SimpleDateFormat("EE dd.MM.", Locale.GERMANY).format(new Date()).replace(".,", "").replaceFirst("^(\\p{L}+)\\.", "$1");
        v.setTextViewText(R.id.wdate, "Heute · " + d);
        JSONArray it = items(c);
        int all = it == null ? 0 : it.length(), done = 0;
        if (it != null) for (int k = 0; k < it.length(); k++) if (it.optJSONObject(k) != null && it.optJSONObject(k).optInt("d") == 1) done++;
        int open = all - done;
        v.setTextViewText(R.id.wcount, all == 0 ? "" : done + " von " + all + " ✓");
        v.setProgressBar(R.id.wbar, Math.max(all, 1), done, false);
        v.setViewVisibility(R.id.wbar, all == 0 ? View.GONE : View.VISIBLE);
        v.setTextViewText(R.id.wmore, done > 0 ? "+ " + done + " erledigt" : "");
        v.setViewVisibility(R.id.wmore, done > 0 ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.wempty, it == null ? "Bitte die App kurz öffnen" : (all == 0 ? "Heute keine Aufgaben 🎉" : "Alles erledigt ✓"));

        Intent svc = new Intent(c, TodoWidgetService.class);
        svc.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        v.setRemoteAdapter(R.id.wlist, svc);
        v.setEmptyView(R.id.wlist, R.id.wempty);

        Intent op = new Intent(c, MainActivity.class).putExtra("open", "todo:today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 3, op, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.wroot, pi);
        v.setOnClickPendingIntent(R.id.wempty, pi);
        PendingIntent tpl = PendingIntent.getActivity(c, 4, op, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        v.setPendingIntentTemplate(R.id.wlist, tpl);
        m.updateAppWidget(id, v);
    }
}
