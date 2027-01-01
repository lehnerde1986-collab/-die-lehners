package de.lehner.familienapp;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Uhrzeit-Änderungen aus dem Pensionsplaner:
 * Für jede Pensions-Aufgabe von heute/morgen wird zur ursprünglichen Uhrzeit ein genauer Wecker gestellt.
 * Klingelt er, wird die Aufgabe frisch geladen. Hat sich die Uhrzeit verschoben, kommt sofort eine Benachrichtigung
 * („Achtung: 5 Minuten später – neue Uhrzeit 11:50“) – auch wenn die App geschlossen ist.
 * Alle 30 Minuten (und beim Öffnen der App / Neustart) werden die Wecker neu abgeglichen.
 */
public class LevaAlarm extends BroadcastReceiver {
    static final String REF = "de.lehner.familienapp.LEVA_REFRESH";
    static final String FIRE = "de.lehner.familienapp.LEVA_FIRE";
    static final String REMIND = "de.lehner.familienapp.LEVA_REMIND";
    static final String RPREF = "lhremind";
    static final String AUTO = "de.lehner.familienapp.LEVA_AUTO";
    static final String QUICK = "de.lehner.familienapp.LEVA_QUICK";
    static final long QUICK_MS = 60 * 1000L;
    static final String CH = MainActivity.CH;
    static final String BASE = "https://firestore.googleapis.com/v1/projects/" + FamSync.PROJECT + "/databases/(default)/documents/";

    @Override public void onReceive(Context c, Intent i) {
        final Context ac = c.getApplicationContext();
        final String a = i.getAction() == null ? "" : i.getAction();
        final PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                if (FIRE.equals(a)) fire(ac, i.getStringExtra("id"), i.getStringExtra("t"));
                else if (AUTO.equals(a)) autoDone(ac, i.getStringExtra("id"), i.getStringExtra("t"));
                else if (QUICK.equals(a)) { try { quick(ac); } finally { quickNext(ac); } }
                else if (REMIND.equals(a)) remind(ac, i.getStringExtra("id"), i.getStringExtra("t"), i.getIntExtra("st", 30));
                else refresh(ac);
            } catch (Exception ignored) {
            } finally { pr.finish(); }
        }).start();
    }

    /** Aus der App heraus anstoßen (läuft im Hintergrund). */
    static void kick(Context c) {
        final Context ac = c.getApplicationContext();
        new Thread(() -> { try { refresh(ac); } catch (Exception ignored) {} }).start();
    }

    static String code(Context c) {
        JSONObject d = TodoWidget.data(c);
        JSONObject sy = d == null ? null : d.optJSONObject("sync");
        return sy == null ? "" : sy.optString("c", "").trim().toUpperCase(Locale.ROOT);
    }

    static String sv(JSONObject f, String k) {
        JSONObject o = f == null ? null : f.optJSONObject(k);
        return o == null ? "" : o.optString("stringValue", "");
    }

    static String col(String code) throws Exception {
        return BASE + "data/users/" + URLEncoder.encode(code, "UTF-8") + "/lehners/todos";
    }

    static boolean okTime(String t) { return t != null && t.matches("\\d{1,2}:\\d\\d"); }

    static long at(String due, String t) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd H:mm", Locale.GERMANY).parse(due + " " + t);
            return d == null ? 0 : d.getTime();
        } catch (Exception e) { return 0; }
    }

    static synchronized void refresh(Context c) throws Exception {
        try {
            String code = code(c);
            if (code.isEmpty()) return;
            String tok = FamSync.token(c);
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY);
            Calendar k = Calendar.getInstance();
            String today = f.format(k.getTime());
            k.add(Calendar.DAY_OF_YEAR, 1);
            String tomorrow = f.format(k.getTime());
            long now = System.currentTimeMillis();
            android.content.SharedPreferences rp = c.getSharedPreferences(RPREF, Context.MODE_PRIVATE);
            boolean remOn = rp.getBoolean("on", false);
            JSONObject wd = TodoWidget.data(c);
            JSONObject wsy = wd == null ? null : wd.optJSONObject("sync");
            String me = wsy == null ? "" : wsy.optString("me", "");
            java.util.Set<String> oldKeys = new java.util.HashSet<>(rp.getStringSet("keys", new java.util.HashSet<>()));
            java.util.Set<String> newKeys = new java.util.HashSet<>();
            String page = "";
            for (int n = 0; n < 10; n++) {
                String url = col(code) + "?pageSize=300&mask.fieldPaths=time&mask.fieldPaths=origTime&mask.fieldPaths=due&mask.fieldPaths=src&mask.fieldPaths=doneOn&mask.fieldPaths=whos&mask.fieldPaths=who&mask.fieldPaths=text&mask.fieldPaths=ho"
                        + (page.isEmpty() ? "" : "&pageToken=" + URLEncoder.encode(page, "UTF-8"));
                JSONObject r = new JSONObject(FamSync.http("GET", url, null, tok));
                JSONArray docs = r.optJSONArray("documents");
                if (docs != null) for (int i = 0; i < docs.length(); i++) {
                    JSONObject d = docs.optJSONObject(i);
                    if (d == null) continue;
                    JSONObject fl = d.optJSONObject("fields");
                    try {
                        JSONObject hm = fl == null ? null : fl.optJSONObject("ho");
                        JSONObject hf = hm == null ? null : hm.optJSONObject("mapValue") == null ? null : hm.optJSONObject("mapValue").optJSONObject("fields");
                        if (hf != null && !me.isEmpty() && me.equals(sv(hf, "to")) && sv(fl, "doneOn").isEmpty()) {
                            String hn = d.optString("name"); String hid = hn.substring(hn.lastIndexOf('/') + 1);
                            String tsv = hf.optJSONObject("ts") == null ? "0" : hf.optJSONObject("ts").optString("integerValue", "0");
                            long hts = 0; try { hts = Long.parseLong(tsv); } catch (Exception ignored) {}
                            if (!rp.getBoolean("hs_" + hid, false) && now - hts < 2 * 86400000L) handoff(c, hid);
                        }
                    } catch (Exception ignored) {}
                    if (!"leva".equals(sv(fl, "src")) || !sv(fl, "doneOn").isEmpty()) continue;
                    String due = sv(fl, "due");
                    if (!today.equals(due) && !tomorrow.equals(due)) continue;
                    String name = d.optString("name");
                    String id = name.substring(name.lastIndexOf('/') + 1);
                    String tc = sv(fl, "time");
                    if (today.equals(due) && okTime(tc) && keyRun(sv(fl, "text"))) {
                        long fire = at(due, tc) + 5 * 60 * 1000L;
                        if (fire <= now) FamSync.setDone(c, code, "__auto_key", id, true);
                        else setAuto(c, id, tc, fire);
                    }
                    if (remOn && !me.isEmpty() && okTime(tc) && owns(fl, me)) {
                        long w2 = at(due, tc);
                        for (int stg : new int[]{30, 5}) {
                            long trig = w2 - stg * 60 * 1000L;
                            // verpasster Zeitpunkt (z. B. Abgleich kam zu spät): trotzdem sofort erinnern, solange das Abholen/Bringen noch bevorsteht
                            long until = stg == 30 ? w2 - 5 * 60 * 1000L : w2;
                            if (now >= until || isAck(c, id, tc, stg) || isShown(c, id, tc, stg)) continue;
                            String key = id + "|" + stg;
                            newKeys.add(key);
                            setRem(c, id, tc, stg, Math.max(trig, now + 2000));
                        }
                    }
                    String t = sv(fl, "origTime");
                    if (!okTime(t)) t = tc;
                    if (!okTime(t)) continue;
                    long when = at(due, t);
                    if (when <= now) continue;
                    set(c, id, t, when);
                }
                page = r.optString("nextPageToken", "");
                if (page.isEmpty()) break;
            }
            for (String key : oldKeys) if (!newKeys.contains(key)) {
                String[] kp = key.split("\\|");
                if (kp.length == 2) try { AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); if (am != null) am.cancel(remPi(c, kp[0], "", Integer.parseInt(kp[1]))); } catch (Exception ignored) {}
            }
            rp.edit().putStringSet("keys", newKeys).apply();
        } finally {
            next(c);
        }
    }

    static PendingIntent pi(Context c, String id, String t) {
        Intent i = new Intent(c, LevaAlarm.class).setAction(FIRE).putExtra("id", id).putExtra("t", t);
        return PendingIntent.getBroadcast(c, ("leva:" + id).hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void set(Context c, String id, String t, long when) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = pi(c, id, t);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        }
    }

    /** Nächster großer Abgleich in 15 Minuten, dazu der schnelle Abgleich jede Minute. */
    static void next(Context c) {
        quickNext(c);
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, LevaAlarm.class).setAction(REF);
            PendingIntent p = PendingIntent.getBroadcast(c, 4711, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 15 * 60 * 1000L, p);
        } catch (Exception ignored) {}
    }

    /** Schneller Abgleich in 1 Minute (Android kann ihn im Tiefschlaf des Handys etwas verzögern). */
    /** Gleich (in ~20 s) nochmal abgleichen, z. B. wenn das Speichern eines Hakens nicht geklappt hat. */
    static void kickQuick(Context c) {
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> new Thread(() -> { try { quick(c); } catch (Exception ignored) {} }).start(), 20_000L);
    }

    static void quickNext(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, LevaAlarm.class).setAction(QUICK);
            PendingIntent p = PendingIntent.getBroadcast(c, 4712, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long when = System.currentTimeMillis() + QUICK_MS;
            try {
                if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); }
        } catch (Exception ignored) {}
    }

    static long iv(JSONObject f, String k) {
        JSONObject o = f == null ? null : f.optJSONObject(k);
        if (o == null) return 0;
        if (o.has("integerValue")) try { return Long.parseLong(o.optString("integerValue")); } catch (Exception e) { return 0; }
        return (long) o.optDouble("doubleValue", 0);
    }

    /** Feld „todo“ eines Termins: 1 ja, 0 nein, -1 nicht festgelegt. */
    static int todoArt(JSONObject f) { JSONObject o = f == null ? null : f.optJSONObject("todo"); return o == null ? -1 : o.optBoolean("booleanValue") ? 1 : 0; }

    static java.util.List<String> av(JSONObject f, String k) {
        java.util.List<String> r = new java.util.ArrayList<>();
        JSONObject o = f == null ? null : f.optJSONObject(k);
        JSONArray a = o == null || o.optJSONObject("arrayValue") == null ? null : o.optJSONObject("arrayValue").optJSONArray("values");
        if (a != null) for (int i = 0; i < a.length(); i++) { JSONObject v = a.optJSONObject(i); if (v != null && v.has("stringValue")) r.add(v.optString("stringValue")); }
        return r;
    }

    /** Nur geänderte Einträge seit dem letzten Abgleich holen (wenige Lesezugriffe) und ins Widget übernehmen. */
    static synchronized void quick(Context c) throws Exception {
        // Neuer Tag: Widget-Reiter (Mo–So) und „Heute“ sofort weiterrutschen lassen
        try {
            android.content.SharedPreferences dp = c.getSharedPreferences(RPREF, Context.MODE_PRIVATE);
            String td = CalData.today();
            if (!td.equals(dp.getString("qs_day", ""))) { dp.edit().putString("qs_day", td).apply(); final Context ac = c.getApplicationContext(); new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> CalData.refreshEverything(ac)); }
        } catch (Exception ignored) {}
        String code = code(c);
        if (code.isEmpty()) return;
        android.content.SharedPreferences rp = c.getSharedPreferences(RPREF, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long last = rp.getLong("qs_last", 0);
        if (last <= 0 || now - last > 3 * 86400000L) last = now - 10 * 60 * 1000L;
        TodoWidget.retryNew(c, code);
        // eigene Haken, die noch nicht bestätigt sind, erneut senden
        try {
            JSONObject pn = TodoWidget.pend(c), wd = TodoWidget.data(c), sy = wd == null ? null : wd.optJSONObject("sync");
            String me = sy == null ? "" : sy.optString("me");
            java.util.Iterator<String> pk = pn.keys();
            while (pk.hasNext()) { String pid = pk.next(); JSONObject e = pn.optJSONObject(pid);
                if (e == null || !e.optBoolean("r")) continue;
                // direkt nachsehen, ob die Datenbank den Haken schon hat
                try {
                    JSONObject dd = new JSONObject(FamSync.http("GET", col(code) + "/" + URLEncoder.encode(pid, "UTF-8") + "?mask.fieldPaths=doneOn", null, FamSync.token(c)));
                    boolean dbDone = !sv(dd.optJSONObject("fields"), "doneOn").isEmpty();
                    if (dbDone == (e.optInt("d") == 1)) { TodoWidget.clearPend(c, pid); TodoWidget.applySync(c, "todos", pid, dbDone, null); continue; }
                } catch (Exception ignored) {}
                if (System.currentTimeMillis() - e.optLong("ts") > 15_000L) FamSync.setDone(c, code, me, pid, e.optInt("d") == 1); }
        } catch (Exception ignored) {}
        String tok = FamSync.token(c);
        long max = last;
        boolean ch = false, added = false, lvch = false;
        for (String coll : new String[]{"todos", "events"}) {
            JSONObject q = new JSONObject().put("structuredQuery", new JSONObject()
                    .put("from", new JSONArray().put(new JSONObject().put("collectionId", coll)))
                    .put("where", new JSONObject().put("fieldFilter", new JSONObject().put("field", new JSONObject().put("fieldPath", "t"))
                            .put("op", "GREATER_THAN").put("value", new JSONObject().put("integerValue", String.valueOf(last - 120_000L)))))
                    .put("limit", 200));
            String url = BASE + "data/users/" + URLEncoder.encode(code, "UTF-8") + "/lehners:runQuery";
            JSONArray r = new JSONArray(FamSync.http("POST", url, q.toString(), tok));
            for (int i = 0; i < r.length(); i++) {
                JSONObject doc = r.optJSONObject(i) == null ? null : r.optJSONObject(i).optJSONObject("document");
                if (doc == null) continue;
                JSONObject fl = doc.optJSONObject("fields");
                String name = doc.optString("name"), id = name.substring(name.lastIndexOf('/') + 1);
                max = Math.max(max, iv(fl, "t"));
                ch = true;
                if ("todos".equals(coll)) {
                    String due = sv(fl, "due");
                    boolean weekly = fl != null && fl.optJSONObject("weekly") != null && fl.optJSONObject("weekly").optBoolean("booleanValue");
                    if (!weekly) TodoWidget.applySync(c, "todos", id, !sv(fl, "doneOn").isEmpty(), null);
                    // bestehendes To-Do: Uhrzeit, Text, Zuständigkeit, Tag nachziehen (z. B. Bring-/Holzeiten aus dem Pensionsplaner)
                    String tm0 = sv(fl, "time");
                    if (tm0.isEmpty()) { java.util.regex.Matcher mm = java.util.regex.Pattern.compile("^(\\d{1,2}:\\d\\d)").matcher(sv(fl, "text").trim()); if (mm.find()) tm0 = mm.group(1); }
                    if (tm0.length() == 4) tm0 = "0" + tm0;
                    boolean lv = "leva".equals(sv(fl, "src"));
                    if (lv) lvch = true;
                    boolean known = !weekly && TodoWidget.patchTodo(c, id, lv ? null : sv(fl, "text").trim().replaceFirst("^\\d{1,2}:\\d\\d\\s*(?:[–-]\\s*\\d{1,2}:\\d\\d)?\\s*", ""), tm0, av(fl, "whos"), due);
                    if (!known && !due.isEmpty() && !weekly && sv(fl, "doneOn").isEmpty())
                        { if (QuickAddActivity.local(c, false, id, sv(fl, "text"), due, sv(fl, "time"), av(fl, "whos"), false)) added = true; }
                } else {
                    boolean done = fl != null && fl.optJSONObject("done") != null && fl.optJSONObject("done").optBoolean("booleanValue");
                    StringBuilder occ = new StringBuilder();
                    JSONObject dm = fl == null || fl.optJSONObject("doneOcc") == null || fl.optJSONObject("doneOcc").optJSONObject("mapValue") == null ? null
                            : fl.optJSONObject("doneOcc").optJSONObject("mapValue").optJSONObject("fields");
                    if (dm != null) { java.util.Iterator<String> it = dm.keys(); while (it.hasNext()) { if (occ.length() > 0) occ.append(','); occ.append(it.next()); } }
                    TodoWidget.applySync(c, "events", id, done, occ.toString());
                    String date = sv(fl, "date"), end = sv(fl, "endDate");
                    boolean simple = !date.isEmpty() && (end.isEmpty() || end.equals(date)) && sv(fl, "rep").isEmpty() && sv(fl, "repeat").isEmpty();
                    if (simple && !done && QuickAddActivity.local(c, true, id, sv(fl, "title"), date, sv(fl, "time"), av(fl, "members"), false)) added = true;
                    // schon bekannter Termin: geänderte Uhrzeit, Name oder Tag nachziehen
                    if (simple) { if (CalData.patchEvent(c, id, sv(fl, "title"), date, sv(fl, "time"), sv(fl, "end"))) added = true; TodoWidget.patchEvent(c, id, sv(fl, "title"), date, sv(fl, "time")); if (!done) TodoWidget.ordneEvent(c, id, sv(fl, "title"), date, sv(fl, "time"), av(fl, "members"), todoArt(fl), sv(fl, "cat")); }
                }
            }
        }
        rp.edit().putLong("qs_last", ch ? max : Math.max(last, now - 5 * 60 * 1000L)).apply();
        if (added) new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> CalData.refreshEverything(c));
        // neue/geänderte Bring- und Abholzeiten: Erinnerungswecker gleich stellen, nicht erst beim nächsten großen Abgleich
        if (lvch) try { refresh(c); } catch (Exception ignored) {}
    }

    /** Bringen/Holen mit Schlüssel? */
    static boolean keyRun(String x) {
        if (x == null) return false;
        if (!(x.contains("🔑") || x.toLowerCase(Locale.GERMANY).contains("schlüssel"))) return false;
        String y = x.trim().replaceFirst("^🔑\\s*", "").replaceFirst("^\\d{1,2}:\\d\\d\\s*(?:[–-]\\s*\\d{1,2}:\\d\\d)?\\s*", "").replaceFirst("^🔑\\s*", "");
        return y.matches("(?is)^(Bringen|Abholen|Holen)\\s*:.*");
    }

    static void setAuto(Context c, String id, String t, long when) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        Intent i = new Intent(c, LevaAlarm.class).setAction(AUTO).setData(android.net.Uri.parse("lhauto:" + id)).putExtra("id", id).putExtra("t", t);
        PendingIntent p = PendingIntent.getBroadcast(c, ("auto:" + id).hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); }
    }

    /** 5 Minuten nach der Uhrzeit: Schlüssel-Termin selbst abhaken (wenn noch offen und Uhrzeit gleich). */
    static void autoDone(Context c, String id, String t) throws Exception {
        if (id == null || !okTime(t)) return;
        String code = code(c);
        if (code.isEmpty()) return;
        String tok = FamSync.token(c);
        String url = col(code) + "/" + URLEncoder.encode(id, "UTF-8") + "?mask.fieldPaths=time&mask.fieldPaths=text&mask.fieldPaths=doneOn";
        JSONObject d = new JSONObject(FamSync.http("GET", url, null, tok));
        JSONObject fl = d.optJSONObject("fields");
        if (!sv(fl, "doneOn").isEmpty()) return;
        if (!t.equals(sv(fl, "time"))) { refresh(c); return; }
        if (!keyRun(sv(fl, "text"))) return;
        FamSync.setDone(c, code, "__auto_key", id, true);
        try {
            JSONObject wd = TodoWidget.data(c);
            JSONObject days = wd == null ? null : wd.optJSONObject("days");
            if (days != null) {
                java.util.Iterator<String> ks = days.keys();
                while (ks.hasNext()) { JSONArray arr = days.optJSONArray(ks.next()); if (arr != null) for (int q = 0; q < arr.length(); q++) { JSONObject o = arr.optJSONObject(q); if (o != null && id.equals(o.optString("i"))) o.put("d", 1); } }
                TodoWidget.saveData(c, wd);
            }
        } catch (Exception ignored) {}
        TodoWidget.refreshAll(c);
    }

    /** Weitergegebenes To-Do: Inhalt holen und Vollbild-Benachrichtigung zeigen (unabhängig vom Erinnerungs-Schalter). */
    static synchronized void handoff(Context c, String id) {
        try {
            android.content.SharedPreferences rp = c.getSharedPreferences(RPREF, Context.MODE_PRIVATE);
            if (id == null || rp.getBoolean("hs_" + id, false)) return;
            String code = code(c);
            if (code.isEmpty()) return;
            String tok = FamSync.token(c);
            String url = col(code) + "/" + URLEncoder.encode(id, "UTF-8") + "?mask.fieldPaths=text&mask.fieldPaths=photos&mask.fieldPaths=ho&mask.fieldPaths=due&mask.fieldPaths=doneOn";
            JSONObject d = new JSONObject(FamSync.http("GET", url, null, tok));
            JSONObject fl = d.optJSONObject("fields");
            if (fl == null || !sv(fl, "doneOn").isEmpty()) return;
            JSONObject hm = fl.optJSONObject("ho");
            JSONObject hf = hm == null || hm.optJSONObject("mapValue") == null ? null : hm.optJSONObject("mapValue").optJSONObject("fields");
            if (hf == null) return;
            String from = sv(hf, "from"), msg = sv(hf, "msg");
            String fname = "", fcol = "#1AA3C4", fph = "";
            JSONArray mem = TodoWidget.members(c);
            if (mem != null) for (int q = 0; q < mem.length(); q++) { JSONObject m = mem.optJSONObject(q); if (m != null && from.equals(m.optString("id"))) { fname = m.optString("n"); fcol = m.optString("c", fcol); fph = m.optString("p", ""); } }
            String img = "";
            JSONObject pa = fl.optJSONObject("photos");
            JSONArray pv = pa == null || pa.optJSONObject("arrayValue") == null ? null : pa.optJSONObject("arrayValue").optJSONArray("values");
            if (pv != null && pv.length() > 0) {
                String u = pv.optJSONObject(0).optString("stringValue", "");
                try {
                    byte[] bytes = null;
                    if (u.startsWith("data:")) bytes = android.util.Base64.decode(u.substring(u.indexOf(',') + 1), android.util.Base64.DEFAULT);
                    else if (u.startsWith("https://")) { java.io.InputStream in = new java.net.URL(u).openStream(); java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n; while ((n = in.read(buf)) > 0) bo.write(buf, 0, n); in.close(); bytes = bo.toByteArray(); }
                    if (bytes != null) { java.io.File dir = new java.io.File(c.getCacheDir(), "ho"); dir.mkdirs(); java.io.File f = new java.io.File(dir, id + ".jpg"); try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(bytes); } img = f.getAbsolutePath(); }
                } catch (Exception ignored) {}
            }
            rp.edit().putBoolean("hs_" + id, true).apply();
            Intent a = new Intent(c, RemindActivity.class).putExtra("ho", true).putExtra("id", id).putExtra("x", sv(fl, "text")).putExtra("msg", msg)
                .putExtra("from", fname).putExtra("fcol", fcol).putExtra("fph", fph).putExtra("due", sv(fl, "due")).putExtra("img", img)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent fp = PendingIntent.getActivity(c, ("hoA:" + id).hashCode(), a, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                String ch = "termin_erinnerung";
                if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(ch) == null) {
                    NotificationChannel nc = new NotificationChannel(ch, "Erinnerung vor LeVa-Terminen", NotificationManager.IMPORTANCE_HIGH);
                    nc.setSound(null, null); nc.enableVibration(false);
                    nm.createNotificationChannel(nc);
                }
                Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
                nb.setSmallIcon(R.drawable.ic_stat).setContentTitle("Neues To-Do" + (fname.isEmpty() ? "" : " von " + fname))
                  .setContentText(sv(fl, "text") + (msg.isEmpty() ? "" : " – " + msg)).setOngoing(true).setContentIntent(fp).setFullScreenIntent(fp, true).setCategory(Notification.CATEGORY_ALARM);
                if (Build.VERSION.SDK_INT < 26) nb.setPriority(Notification.PRIORITY_MAX);
                nm.notify(("ho:" + id).hashCode(), nb.build());
            }
            boolean overlay = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(c);
            if (overlay) { try { c.startActivity(a); } catch (Exception ignored) {} }
        } catch (Exception ignored) {}
    }

    static boolean owns(JSONObject fl, String me) {
        try {
            JSONObject w = fl.optJSONObject("whos");
            JSONArray v = w == null ? null : w.optJSONObject("arrayValue") == null ? null : w.optJSONObject("arrayValue").optJSONArray("values");
            if (v != null) { for (int q = 0; q < v.length(); q++) if (me.equals(v.optJSONObject(q).optString("stringValue"))) return true; return false; }
            return me.equals(sv(fl, "who"));
        } catch (Exception e) { return false; }
    }

    static boolean isAck(Context c, String id, String t, int st) { return c.getSharedPreferences(RPREF, Context.MODE_PRIVATE).getBoolean("a_" + id + "_" + t + "_" + st, false); }
    static boolean isShown(Context c, String id, String t, int st) { return c.getSharedPreferences(RPREF, Context.MODE_PRIVATE).getBoolean("s_" + id + "_" + t + "_" + st, false); }
    static void shown(Context c, String id, String t, int st) { c.getSharedPreferences(RPREF, Context.MODE_PRIVATE).edit().putBoolean("s_" + id + "_" + t + "_" + st, true).apply(); }
    static void ack(Context c, String id, String t, int st) { c.getSharedPreferences(RPREF, Context.MODE_PRIVATE).edit().putBoolean("a_" + id + "_" + t + "_" + st, true).apply(); }

    static PendingIntent remPi(Context c, String id, String t, int st) {
        Intent i = new Intent(c, LevaAlarm.class).setAction(REMIND).setData(android.net.Uri.parse("lhrem:" + id + "/" + st)).putExtra("id", id).putExtra("t", t).putExtra("st", st);
        return PendingIntent.getBroadcast(c, ("rem:" + id + st).hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void setRem(Context c, String id, String t, int st, long when) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = remPi(c, id, t, st);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
        } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p); }
    }

    /** Erinnerung 30 / 5 Minuten vorher: Termin frisch prüfen und Vollbild öffnen. */
    static void remind(Context c, String id, String t, int st) throws Exception {
        if (id == null || !okTime(t)) return;
        if (!c.getSharedPreferences(RPREF, Context.MODE_PRIVATE).getBoolean("on", false)) return;
        if (isAck(c, id, t, st)) return;
        String code = code(c);
        if (code.isEmpty()) return;
        String tok = FamSync.token(c);
        String url = col(code) + "/" + URLEncoder.encode(id, "UTF-8") + "?mask.fieldPaths=time&mask.fieldPaths=text&mask.fieldPaths=doneOn";
        JSONObject d = new JSONObject(FamSync.http("GET", url, null, tok));
        JSONObject fl = d.optJSONObject("fields");
        if (!sv(fl, "doneOn").isEmpty()) return;
        if (!t.equals(sv(fl, "time"))) { refresh(c); return; }
        Intent a = new Intent(c, RemindActivity.class).putExtra("id", id).putExtra("t", t).putExtra("st", st).putExtra("x", sv(fl, "text"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent fp = PendingIntent.getActivity(c, ("remA:" + id + st).hashCode(), a, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            String ch = "termin_erinnerung";
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(ch) == null) {
                NotificationChannel nc = new NotificationChannel(ch, "Erinnerung vor LeVa-Terminen", NotificationManager.IMPORTANCE_HIGH);
                nc.setSound(null, null); nc.enableVibration(false);
                nm.createNotificationChannel(nc);
            }
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
            String[] p = RemindActivity.parse(sv(fl, "text"));
            nb.setSmallIcon(R.drawable.ic_stat).setContentTitle((st == 5 ? "Gleich geht’s los · " : "In 30 Minuten · ") + t + " Uhr")
              .setContentText(p[1]).setOngoing(true).setContentIntent(fp).setFullScreenIntent(fp, true).setCategory(Notification.CATEGORY_ALARM);
            if (Build.VERSION.SDK_INT < 26) nb.setPriority(Notification.PRIORITY_MAX);
            nm.notify(("rem:" + id).hashCode(), nb.build());
            shown(c, id, t, st);
        }
        boolean overlay = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(c);
        if (overlay) { try { c.startActivity(a); } catch (Exception ignored) {} }
    }

    static int mins(String t) { String[] p = t.split(":"); return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]); }

    static String dur(int m) {
        if (m < 60) return m + (m == 1 ? " Minute" : " Minuten");
        int h = m / 60, r = m % 60;
        return h + (h == 1 ? " Stunde" : " Stunden") + (r > 0 ? " " + r + " Min." : "");
    }

    static void fire(Context c, String id, String t) throws Exception {
        if (id == null || !okTime(t)) return;
        String code = code(c);
        if (code.isEmpty()) return;
        String tok = FamSync.token(c);
        String url = col(code) + "/" + URLEncoder.encode(id, "UTF-8") + "?mask.fieldPaths=time&mask.fieldPaths=text&mask.fieldPaths=doneOn";
        JSONObject d = new JSONObject(FamSync.http("GET", url, null, tok));
        JSONObject fl = d.optJSONObject("fields");
        if (!sv(fl, "doneOn").isEmpty()) return;
        String nt = sv(fl, "time");
        if (!okTime(nt) || mins(nt) <= mins(t)) return; // nur bei Verspätung
        int diff = mins(nt) - mins(t);
        String title = "⏰ Achtung: " + dur(diff) + " später";
        String txt = sv(fl, "text").replaceAll("\\s*·\\s*[0-9.,]+\\s*€ kassieren", "");
        String body = txt + "\nNeue Uhrzeit: " + nt + " Uhr (statt " + t + " Uhr)";
        notify(c, title, body, "leva:" + id);
    }

    static void notify(Context c, String title, String body, String tag) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        nb.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
          .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi)
          .setCategory(Notification.CATEGORY_REMINDER);
        if (Build.VERSION.SDK_INT < 26) nb.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        nm.notify(tag.hashCode(), nb.build());
        MainActivity a = MainActivity.inst;
        if (a != null) {
            try {
                a.js("window.__levaShift&&window.__levaShift(" + JSONObject.quote(title) + "," + JSONObject.quote(body) + ")");
            } catch (Exception ignored) {}
        }
    }
}
