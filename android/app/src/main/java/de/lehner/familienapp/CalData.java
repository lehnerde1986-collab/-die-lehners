package de.lehner.familienapp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Gemeinsame Helfer für die Kalender-Widgets. */
public class CalData {
    static final String PREF = TodoWidget.PREF;
    static final Class<?>[] ALL = {CalListWidget.class, CalWeekWidget.class, Cal3Widget.class, CalDotWidget.class, CalMonthWidget.class};
    static final SimpleDateFormat ISO = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY);
    static final String[] WD = {"SO", "MO", "DI", "MI", "DO", "FR", "SA"};

    static synchronized JSONObject load(Context c) {
        try {
            String s = c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("cal", null);
            return s == null ? null : new JSONObject(s);
        } catch (Exception e) { return null; }
    }

    static JSONArray day(JSONObject d, String date) {
        if (d == null || d.optJSONObject("days") == null) return new JSONArray();
        JSONArray a = d.optJSONObject("days").optJSONArray(date);
        return a == null ? new JSONArray() : a;
    }

    static List<JSONObject> list(JSONObject d, String date) {
        List<JSONObject> r = new ArrayList<>();
        JSONArray a = day(d, date);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) r.add(a.optJSONObject(i));
        return r;
    }

    static final java.util.Map<String, android.graphics.Bitmap> AV = new java.util.HashMap<>();
    /** Rundes Mitgliederbild für Geburtstage (oder null). */
    static android.graphics.Bitmap avatar(JSONObject d, JSONObject o) {
        try {
            String id = o.optString("p");
            if (id.isEmpty() || d == null || d.optJSONObject("ph") == null) return null;
            String u = d.optJSONObject("ph").optString(id);
            if (u.isEmpty()) return null;
            String key = id + u.length() + u.hashCode();
            if (AV.containsKey(key)) return AV.get(key);
            byte[] b = android.util.Base64.decode(u.substring(u.indexOf(',') + 1), android.util.Base64.DEFAULT);
            android.graphics.Bitmap src = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length);
            int S = 72;
            android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(S, S, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas cv = new android.graphics.Canvas(out);
            android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            pt.setShader(new android.graphics.BitmapShader(android.graphics.Bitmap.createScaledBitmap(src, S, S, true), android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
            cv.drawCircle(S / 2f, S / 2f, S / 2f, pt);
            AV.put(key, out);
            return out;
        } catch (Exception e) { return null; }
    }

    static String iso(Calendar k) { return ISO.format(k.getTime()); }
    static String today() { return ISO.format(new Date()); }
    static Calendar cal(String iso) {
        Calendar k = Calendar.getInstance();
        try { k.setTime(ISO.parse(iso)); } catch (Exception ignored) {}
        k.set(Calendar.HOUR_OF_DAY, 12);
        return k;
    }

    static int tr(Context c) { return Math.max(0, Math.min(100, c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("tr", 0))); }
    static int tr(Context c, int id) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        return Math.max(0, Math.min(100, p.contains("tr_" + id) ? p.getInt("tr_" + id, 0) : tr(c)));
    }
    static void bg(Context c, RemoteViews v, int id) { v.setInt(R.id.wbgimg, "setImageAlpha", Math.round(255f * (100 - tr(c, id)) / 100f)); }

    /** Neue Gesamt-Transparenz aus der App: einzelne Widget-Einstellungen gelten dann nicht mehr. */
    static synchronized void setGlobal(Context c, int tr) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (p.contains("tr") && p.getInt("tr", 0) == tr) return;
        android.content.SharedPreferences.Editor e = p.edit().putInt("tr", tr);
        for (String k : p.getAll().keySet()) if (k.startsWith("tr_")) e.remove(k);
        e.commit();
    }

    /** Geänderten Termin in den Kalender-Widgets nachziehen. null = bleibt. Mehrtägiges zieht nicht um, das holt die App. @return true, wenn sich etwas geändert hat */
    static boolean patchEvent(Context c, String id, String titel, String tag, String zeit, String ende) {
        synchronized (CalData.class) { try {
            JSONObject d = load(c), days = d == null ? null : d.optJSONObject("days"); if (days == null) return false;
            java.util.List<String> keys = new java.util.ArrayList<>(); java.util.Iterator<String> it = days.keys(); while (it.hasNext()) keys.add(it.next());
            boolean neu = false; JSONObject um = null;
            for (String day : keys) { JSONArray a = days.optJSONArray(day); if (a == null) continue;
                for (int k = 0; k < a.length(); k++) { JSONObject x = a.optJSONObject(k); if (x == null || !id.equals(x.optString("i")) || x.optString("x").startsWith("\u23F0")) continue;
                    boolean mehr = !x.optString("s").isEmpty();
                    if (titel != null && !titel.isEmpty() && !titel.equals(x.optString("x"))) { x.put("x", titel); neu = true; }
                    if (zeit != null && (!mehr || day.equals(x.optString("s"))) && !zeit.equals(x.optString("t"))) { x.put("t", zeit).put("ad", zeit.isEmpty() ? 1 : 0); if (zeit.isEmpty()) x.put("e", ""); neu = true; }
                    if (ende != null && (!mehr || day.equals(x.optString("s"))) && !x.optString("t").isEmpty() && !ende.equals(x.optString("e"))) { x.put("e", ende); neu = true; }
                    if (tag != null && !tag.isEmpty() && !mehr && !tag.equals(day)) { JSONArray rest = new JSONArray(); for (int q = 0; q < a.length(); q++) if (q != k) rest.put(a.opt(q)); days.put(day, rest); um = x; neu = true; break; } } }
            if (um != null) { JSONArray z = days.optJSONArray(tag); if (z == null) { z = new JSONArray(); days.put(tag, z); } z.put(um); }
            if (neu) c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("cal", d.toString()).commit();
            return neu;
        } catch (Exception e) { return false; } }
    }

    static void refreshEverything(Context c) {
        TodoWidget.refreshAll(c);
        refreshAll(c);
    }

    static int col(String s) { try { return Color.parseColor(s); } catch (Exception e) { return Color.GRAY; } }
    static int pastel(int c, float f) {
        return Color.rgb(Math.round(Color.red(c) + (255 - Color.red(c)) * f), Math.round(Color.green(c) + (255 - Color.green(c)) * f), Math.round(Color.blue(c) + (255 - Color.blue(c)) * f));
    }
    static boolean light(int c) { return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0 > 0.62; }

    static CharSequence who(JSONObject o) {
        SpannableStringBuilder wb = new SpannableStringBuilder();
        JSONArray w = o.optJSONArray("w");
        if (w != null) for (int k = 0; k < w.length(); k++) {
            JSONObject m = w.optJSONObject(k);
            if (m == null) continue;
            if (wb.length() > 0) wb.append("   ");
            int st = wb.length();
            wb.append("●");
            wb.setSpan(new ForegroundColorSpan(col(m.optString("c"))), st, wb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            wb.append(" ").append(m.optString("n"));
        }
        return wb;
    }

    static CharSequence dots(List<JSONObject> l, int max, Integer over) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        for (int i = 0; i < l.size() && i < max; i++) {
            int st = b.length();
            b.append("●");
            b.setSpan(new ForegroundColorSpan(over != null ? over : col(l.get(i).optString("c"))), st, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return b;
    }

    static PendingIntent open(Context c, String what, int req) {
        Intent op = new Intent(c, MainActivity.class).putExtra("open", what).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, req, op, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent config(Context c, int id) {
        Intent i = new Intent(c, WidgetConfigActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        i.setData(android.net.Uri.parse("lhcfg://" + id));
        return PendingIntent.getActivity(c, 9000 + id % 1000, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static PendingIntent action(Context c, Class<?> cls, String act, int id, int extra, int req) {
        Intent i = new Intent(c, cls).setAction(act).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("x", extra);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> cls : ALL) {
            try {
                int[] ids = m.getAppWidgetIds(new ComponentName(c, cls));
                if (ids == null || ids.length == 0) continue;
                CalBase p = (CalBase) cls.getDeclaredConstructor().newInstance();
                for (int id : ids) p.draw(c, m, id);
                m.notifyAppWidgetViewDataChanged(ids, R.id.clist);
            } catch (Exception ignored) {}
        }
    }

    static String monthShort(Calendar k) { return new SimpleDateFormat("MMM", Locale.GERMANY).format(k.getTime()).replace(".", "").toUpperCase(Locale.GERMANY); }
    static String monthLong(Calendar k) { return new SimpleDateFormat("MMMM yyyy", Locale.GERMANY).format(k.getTime()); }
    static String dayLabel(Calendar k) { return new SimpleDateFormat("EE dd.MM.", Locale.GERMANY).format(k.getTime()).replaceFirst("^(\\p{L}+)\\.", "$1"); }

    static String timeText(JSONObject o) {
        String t = o.optString("t");
        return t.isEmpty() ? "" : t;
    }
}
