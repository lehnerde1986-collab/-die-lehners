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
    static final String SYNC = "de.lehner.familienapp.WIDGET_SYNC";
    static final String TAP = "de.lehner.familienapp.WIDGET_TAP";

    static String today() { return new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date()); }

    /** Im Monats-Widget gewählter Tag (gilt 10 Minuten, danach wieder heute). */
    static final long SEL_MS = 10 * 60 * 1000L;
    static String selRaw(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String s = p.getString("sel", "");
        if (s == null || s.isEmpty() || System.currentTimeMillis() - p.getLong("selTs", 0) > SEL_MS) return "";
        return s;
    }
    static String selDay(Context c) { String s = selRaw(c); return s.isEmpty() ? today() : s; }
    static void setSel(Context c, String day) {
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("sel", day).putLong("selTs", System.currentTimeMillis()).putString("exp", "").commit();
        try {
            Intent i = new Intent(c, TodoWidget.class).setAction(TICK);
            PendingIntent pi = PendingIntent.getBroadcast(c, 8, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + SEL_MS + 3000, pi);
        } catch (Exception ignored) {}
    }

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
            JSONArray a = d.optJSONObject("days").optJSONArray(selDay(c));
            if (a == null) return null;
            JSONObject q = queue(c), pn = pend(c);
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.optJSONObject(k);
                if (o == null) continue;
                String id = o.optString("i");
                if (q.has(id)) o.put("d", q.optInt(id));
                // eigener Haken der letzten 10 Minuten gewinnt, bis die Datenbank ihn bestätigt hat
                JSONObject pe = pn.optJSONObject(id);
                if (pe != null) o.put("d", pe.optInt("d"));
            }
            return a;
        } catch (Exception e) { return null; }
    }

    /** Eigene Haken, die die Datenbank noch nicht bestätigt hat (höchstens 10 Minuten alt). */
    static synchronized JSONObject pend(Context c) {
        try {
            JSONObject p = new JSONObject(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("pend", "{}"));
            long now = System.currentTimeMillis(); boolean ch = false;
            java.util.List<String> ks = new java.util.ArrayList<>(); java.util.Iterator<String> it = p.keys(); while (it.hasNext()) ks.add(it.next());
            for (String k : ks) { JSONObject e = p.optJSONObject(k); if (e == null || now - e.optLong("ts") > 10 * 60_000L) { p.remove(k); ch = true; } }
            if (ch) c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("pend", p.toString()).apply();
            return p;
        } catch (Exception e) { return new JSONObject(); }
    }

    static synchronized void setPend(Context c, String id, int d, boolean real) {
        try { JSONObject p = pend(c); if (id == null) return; p.put(id, new JSONObject().put("d", d).put("ts", System.currentTimeMillis()).put("r", real)); c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("pend", p.toString()).commit(); } catch (Exception ignored) {}
    }

    static synchronized void clearPend(Context c, String id) {
        try { JSONObject p = pend(c); if (p.has(id)) { p.remove(id); c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("pend", p.toString()).commit(); } } catch (Exception ignored) {}
    }

    static JSONObject queue(Context c) {
        try { return new JSONObject(c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("queue", "{}")); }
        catch (Exception e) { return new JSONObject(); }
    }

    static JSONArray members(Context c) { JSONObject d = data(c); return d == null ? null : d.optJSONArray("mem"); }

    /** Aufgaben gruppiert nach Zuständigkeit (Dennis, Vanessa, Beide, ohne) mit Überschrift am Gruppenanfang. */
    static java.util.List<JSONObject> grouped(Context c) {
        java.util.List<JSONObject> out = new java.util.ArrayList<>();
        JSONArray it = items(c);
        if (it == null) it = new JSONArray();
        JSONArray mem = members(c);
        java.util.List<String> par = new java.util.ArrayList<>();
        java.util.Map<String, String> nm = new java.util.HashMap<>();
        java.util.Map<String, Integer> col = new java.util.HashMap<>();
        if (mem != null) for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m == null) continue; par.add(m.optString("id")); nm.put(m.optString("id"), m.optString("n")); try { col.put(m.optString("id"), android.graphics.Color.parseColor(m.optString("c"))); } catch (Exception e) { col.put(m.optString("id"), android.graphics.Color.GRAY); } }
        { String f = firstId(c); if (par.remove(f)) par.add(0, f); }
        java.util.LinkedHashMap<String, java.util.List<JSONObject>> g = new java.util.LinkedHashMap<>();
        for (String pid : par) g.put(pid, new java.util.ArrayList<>());
        g.put("_both", new java.util.ArrayList<>());
        java.util.Map<String, java.util.List<JSONObject>> other = new java.util.LinkedHashMap<>();
        for (int k = 0; k < it.length(); k++) {
            JSONObject o = it.optJSONObject(k); if (o == null) continue;
            JSONArray own = o.optJSONArray("o");
            String key;
            if (own == null) { JSONArray w = o.optJSONArray("w"); key = w == null || w.length() == 0 ? "_none" : w.length() > 1 ? "_both" : "n:" + w.optJSONObject(0).optString("n"); }
            else if (own.length() == 0) key = "_none";
            else if (own.length() > 1) key = "_both";
            else key = own.optString(0);
            java.util.List<JSONObject> L = g.get(key);
            if (L == null) { L = other.get(key); if (L == null) { L = new java.util.ArrayList<>(); other.put(key, L); } }
            L.add(o);
        }
        java.util.LinkedHashMap<String, java.util.List<JSONObject>> all = new java.util.LinkedHashMap<>();
        for (String pid : par) all.put(pid, g.get(pid));
        for (java.util.Map.Entry<String, java.util.List<JSONObject>> e : other.entrySet()) if (!"_none".equals(e.getKey())) all.put(e.getKey(), e.getValue());
        all.put("_both", g.get("_both"));
        // Termine & Geburtstage des Tages (nur zur Info, nichts zum Abhaken)
        java.util.List<JSONObject> evs = new java.util.ArrayList<>();
        try {
            for (JSONObject e : CalData.list(CalData.load(c), selDay(c))) {
                if (e.optInt("td") == 1) continue;
                // Termin ist jemandem zugeordnet → in dessen Liste (als Termin, ohne Haken)
                JSONArray mi = e.optJSONArray("mi");
                java.util.List<String> who = new java.util.ArrayList<>();
                if (mi != null) for (int q = 0; q < mi.length(); q++) if (par.contains(mi.optString(q)) && !who.contains(mi.optString(q))) who.add(mi.optString(q));
                if (!who.isEmpty()) {
                    JSONObject o = new JSONObject();
                    o.put("i", "ev:" + e.optString("i") + ":m" + evs.size());
                    o.put("x", e.optString("x"));
                    o.put("t", e.optInt("ad") == 1 ? "" : e.optString("t"));
                    o.put("_ev", true);
                    o.put("c", e.optString("c"));
                    o.put("d", e.optInt("dn"));
                    java.util.List<JSONObject> tgt = all.get(who.size() > 1 ? "_both" : who.get(0));
                    if (tgt != null) {
                        int pos = 0; String tt = o.optString("t");
                        while (pos < tgt.size() && tgt.get(pos).optBoolean("_ev") && (tt.isEmpty() || tgt.get(pos).optString("t").compareTo(tt) <= 0)) pos++;
                        tgt.add(pos, o);
                        continue;
                    }
                }
                JSONObject o = new JSONObject();
                o.put("i", "ev:" + e.optString("i") + ":" + evs.size());
                o.put("x", e.optString("x"));
                o.put("t", e.optInt("ad") == 1 ? "" : e.optString("t"));
                o.put("_ev", true);
                o.put("c", e.optString("c"));
                o.put("d", e.optInt("dn"));
                evs.add(o);
            }
        } catch (Exception ignored) {}
        // Übrige Termine (Kindergarten, Müll, Geburtstage …) als Farbbalken wie im Kalender, je 2 nebeneinander, ohne Überschrift
        java.util.List<JSONObject> bars = new java.util.ArrayList<>();
        try {
            for (int q = 0; q < evs.size(); q += 2) {
                JSONObject b = new JSONObject().put("i", "bars:" + q).put("_bars", true).put("d", 0);
                for (int z = 0; z < 2 && q + z < evs.size(); z++) {
                    JSONObject e = evs.get(q + z);
                    String t = e.optString("t");
                    b.put("x" + z, (t.isEmpty() ? "" : t + " ") + e.optString("x")).put("c" + z, e.optString("c")).put("e" + z, e.optString("i"));
                }
                bars.add(b);
            }
        } catch (Exception ignored) {}
        all.put("_ev", bars);
        if (other.containsKey("_none")) all.put("_none", other.get("_none"));
        // eingestellte Reihenfolge
        java.util.List<String> ord = groupOrder(c);
        java.util.LinkedHashMap<String, java.util.List<JSONObject>> sorted = new java.util.LinkedHashMap<>();
        for (String key : ord) if (all.containsKey(key)) sorted.put(key, all.get(key));
        for (java.util.Map.Entry<String, java.util.List<JSONObject>> e : all.entrySet()) if (!sorted.containsKey(e.getKey())) sorted.put(e.getKey(), e.getValue());
        all = sorted;
        for (java.util.Map.Entry<String, java.util.List<JSONObject>> e : all.entrySet()) {
            java.util.List<JSONObject> L = e.getValue();
            if (L == null || L.isEmpty()) continue;
            String key = e.getKey();
            String label; int cc;
            if ("_ev".equals(key)) { label = "TERMINE"; cc = android.graphics.Color.parseColor("#22252B"); }
            else if ("_both".equals(key)) { label = par.size() == 2 ? "BEIDE" : "GEMEINSAM"; cc = android.graphics.Color.parseColor("#8A93A0"); }
            else if ("_none".equals(key)) { label = "OHNE ZUSTÄNDIGKEIT"; cc = android.graphics.Color.parseColor("#B3B9C2"); }
            else if (key.startsWith("n:")) { label = key.substring(2).toUpperCase(Locale.GERMANY); cc = android.graphics.Color.GRAY; }
            else { label = String.valueOf(nm.get(key)).toUpperCase(Locale.GERMANY); cc = col.containsKey(key) ? col.get(key) : android.graphics.Color.GRAY; }
            // Abgehaktes rutscht in der eigenen Gruppe nach unten, getrennt durch eine feine Linie
            java.util.List<JSONObject> op = new java.util.ArrayList<>(), dn = new java.util.ArrayList<>();
            for (JSONObject o : L) (o.optInt("d") == 1 ? dn : op).add(o);
            L = new java.util.ArrayList<>(op); L.addAll(dn);
            for (int k = 0; k < L.size(); k++) {
                JSONObject o = L.get(k);
                try {
                    o.put("_g", key);
                    o.put("_gh", k == 0 && !"_ev".equals(key));
                    o.put("_sep", k == op.size() && k > 0);
                    if (k == 0) { o.put("_gl", label); o.put("_gc", cc); }
                } catch (Exception ignored) {}
                out.add(o);
            }
        }
        return out;
    }

    /** Wessen Aufgaben zuerst: eingestellt oder automatisch die Person, die auf diesem Handy angemeldet ist. */
    static String firstId(Context c) {
        String f = c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE).getString("first", "");
        if (f != null && !f.isEmpty()) return f;
        JSONObject d = data(c); JSONObject sy = d == null ? null : d.optJSONObject("sync");
        return sy == null ? "" : sy.optString("me");
    }

    /** Reihenfolge der Gruppen: eingestellt, sonst angemeldete Person, andere Eltern, Beide, Termine. */
    static java.util.List<String> groupOrder(Context c) {
        java.util.List<String> def = new java.util.ArrayList<>();
        JSONArray mem = members(c);
        if (mem != null) for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m != null) def.add(m.optString("id")); }
        String f = firstId(c); if (def.remove(f)) def.add(0, f);
        def.add("_both"); def.add("_ev");
        java.util.List<String> out = new java.util.ArrayList<>();
        String g = c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE).getString("gord", "");
        if (g != null && !g.isEmpty()) for (String k : g.split(",")) if (def.contains(k) && !out.contains(k)) out.add(k);
        for (String k : def) if (!out.contains(k)) out.add(k);
        return out;
    }

    /** Push vom anderen Handy: Erledigt-Stand im gespeicherten Widget-Stand nachziehen und neu zeichnen. */
    /** Geändertes To-Do (z. B. neue Uhrzeit aus dem Pensionsplaner) direkt im Widget nachziehen. true = etwas geändert. */
    static synchronized boolean patchTodo(Context c, String id, String text, String time, java.util.List<String> whos, String due) {
        if (id == null) return false;
        try {
            JSONObject d = data(c);
            JSONObject days = d == null ? null : d.optJSONObject("days");
            if (days == null) return false;
            JSONArray mem = d.optJSONArray("mem");
            boolean changed = false, found = false;
            JSONObject moved = null;
            java.util.Iterator<String> ks = days.keys();
            java.util.List<String> keys = new java.util.ArrayList<>(); while (ks.hasNext()) keys.add(ks.next());
            for (String day : keys) {
                JSONArray a = days.optJSONArray(day);
                if (a == null) continue;
                for (int k = 0; k < a.length(); k++) {
                    JSONObject o = a.optJSONObject(k);
                    if (o == null || !id.equals(o.optString("i"))) continue;
                    found = true;
                    if (time != null && !time.equals(o.optString("t"))) { o.put("t", time); changed = true; }
                    if (text != null && !text.isEmpty() && !text.equals(o.optString("f"))) {
                        boolean plain = o.optString("x").equals(o.optString("f"));
                        o.put("f", text); if (plain) o.put("x", text); changed = true;
                    }
                    if (whos != null) {
                        JSONArray oo = o.optJSONArray("o"); String was = oo == null ? "" : oo.toString();
                        JSONArray no = new JSONArray(); for (String w : whos) no.put(w);
                        if (!no.toString().equals(was)) {
                            o.put("o", no);
                            JSONArray w = new JSONArray();
                            if (mem != null) for (String wid : whos) for (int q = 0; q < mem.length(); q++) { JSONObject m = mem.optJSONObject(q); if (m != null && wid.equals(m.optString("id"))) w.put(new JSONObject().put("n", m.optString("n")).put("c", m.optString("c"))); }
                            o.put("w", w); changed = true;
                        }
                    }
                    // Tag verschoben: in den neuen Tag umziehen
                    if (due != null && !due.isEmpty() && !due.equals(day) && days.has(due)) {
                        JSONArray na = new JSONArray(); for (int q = 0; q < a.length(); q++) if (q != k) na.put(a.opt(q));
                        days.put(day, na); moved = o; changed = true;
                        break;
                    }
                }
                if (moved != null) break;
            }
            if (moved != null) days.optJSONArray(due).put(moved);
            if (changed) { saveData(c, d); refreshAll(c); }
            return found;
        } catch (Exception e) { return false; }
    }

    /** Kalendertermin, der auch im To-Do-Widget steht („ev_id_tag“): Uhrzeit, Name und Tag nachziehen. null = bleibt. */
    static synchronized boolean patchEvent(Context c, String id, String titel, String tag, String zeit) {
        try {
            JSONObject d = data(c), days = d == null ? null : d.optJSONObject("days"); if (days == null) return false; String vor = "ev_" + id + "_";
            java.util.List<String> keys = new java.util.ArrayList<>(); java.util.Iterator<String> it = days.keys(); while (it.hasNext()) keys.add(it.next());
            boolean neu = false; JSONObject um = null;
            for (String day : keys) { JSONArray a = days.optJSONArray(day); if (a == null) continue;
                for (int k = 0; k < a.length(); k++) { JSONObject o = a.optJSONObject(k); if (o == null || !o.optString("i").startsWith(vor)) continue;
                    if (zeit != null && !zeit.equals(o.optString("t"))) { o.put("t", zeit); neu = true; }
                    if (titel != null && !titel.isEmpty() && !titel.equals(o.optString("f"))) { String[] sh = QuickAddActivity.shortOf(titel); o.put("f", titel).put("x", sh[0]).put("det", sh[1]).put("k", sh[2]); neu = true; }
                    if (tag != null && !tag.isEmpty() && !tag.equals(day) && o.optString("i").equals(vor + day)) { JSONArray rest = new JSONArray(); for (int q = 0; q < a.length(); q++) if (q != k) rest.put(a.opt(q)); days.put(day, rest); um = o; neu = true; break; } } }
            if (um != null && days.optJSONArray(tag) != null) days.optJSONArray(tag).put(um.put("i", vor + tag));
            if (neu) { saveData(c, d); refreshAll(c); }
            return neu;
        } catch (Exception e) { return false; }
    }

    /** Gehört der Termin ins To-Do-Widget? Gleiche Regel wie evIsTodo() in der App: mit Uhrzeit und Person ja, ganztägig nein. todo: 1 immer, 0 nie, -1 nach der Regel. */
    static boolean istTodo(String titel, String cat, String zeit, int personen, int todo) {
        if (java.util.regex.Pattern.compile("geburtstag|schließzeit|schliesszeit|ferien|feiertag|urlaub", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(titel + " " + cat).find() || "Müll".equals(cat)) return false;
        return todo == 1 || todo < 0 && personen > 0 && zeit.matches("\\d{1,2}:\\d\\d");
    }
    /** Nach einer Änderung: eintragen, wenn er neu dazugehört, entfernen, wenn nicht mehr. */
    static synchronized void ordneEvent(Context c, String id, String titel, String tag, String zeit, java.util.List<String> wer, int todo, String cat) {
        try {
            JSONObject d = data(c), days = d == null ? null : d.optJSONObject("days"); JSONArray mem = d == null ? null : d.optJSONArray("mem"); if (days == null || mem == null || titel.isEmpty()) return;
            boolean soll = istTodo(titel, cat, zeit, wer.size(), todo), da = false, neu = false; String vor = "ev_" + id + "_";
            java.util.List<String> keys = new java.util.ArrayList<>(); java.util.Iterator<String> it = days.keys(); while (it.hasNext()) keys.add(it.next());
            for (String day : keys) { JSONArray a = days.optJSONArray(day), rest = new JSONArray(); if (a == null) continue; boolean weg = false;
                for (int k = 0; k < a.length(); k++) { JSONObject o = a.optJSONObject(k); if (o != null && o.optString("i").startsWith(vor)) { if (!soll) { weg = true; continue; } if (day.equals(tag)) da = true; } rest.put(a.opt(k)); }
                if (weg) { days.put(day, rest); neu = true; } }
            if (soll && !da && days.optJSONArray(tag) != null) {
                JSONArray o = new JSONArray(), w = new JSONArray();
                for (int runde = 0; runde < 2 && o.length() == 0; runde++) for (int q = 0; q < mem.length(); q++) { JSONObject m = mem.optJSONObject(q); if (m == null || runde == 0 && !wer.contains(m.optString("id"))) continue; o.put(m.optString("id")); w.put(new JSONObject().put("n", m.optString("n")).put("c", m.optString("c"))); }
                String[] sh = QuickAddActivity.shortOf(titel);
                days.optJSONArray(tag).put(new JSONObject().put("i", vor + tag).put("x", sh[0]).put("f", titel).put("det", sh[1]).put("k", sh[2]).put("o", o).put("p", new JSONArray()).put("t", zeit).put("d", 0).put("w", w).put("r", 0)); neu = true;
            }
            if (neu) { saveData(c, d); refreshAll(c); }
        } catch (Exception ignored) {}
    }

    static synchronized void applySync(Context c, String coll, String id, boolean done, String occ) {
        if ("todos".equals(coll) && id != null) {
            JSONObject pe = pend(c).optJSONObject(id);
            if (pe != null) { if ((pe.optInt("d") == 1) == done) clearPend(c, id); else return; }
        }
        if (id == null) return;
        try {
            JSONObject d = data(c);
            JSONObject days = d == null ? null : d.optJSONObject("days");
            if (days == null) return;
            java.util.Set<String> occs = new java.util.HashSet<>();
            if (occ != null && !occ.isEmpty()) for (String x : occ.split(",")) occs.add(x.trim());
            boolean changed = false;
            java.util.Iterator<String> ks = days.keys();
            while (ks.hasNext()) {
                String day = ks.next();
                JSONArray a = days.optJSONArray(day);
                if (a == null) continue;
                for (int k = 0; k < a.length(); k++) {
                    JSONObject o = a.optJSONObject(k);
                    if (o == null) continue;
                    String i = o.optString("i");
                    int want = -1;
                    if ("todos".equals(coll) && id.equals(i)) want = done ? 1 : 0;
                    else if ("events".equals(coll) && i.startsWith("ev_" + id + "_")) {
                        String od = i.substring(("ev_" + id + "_").length());
                        want = (done || occs.contains(od)) ? 1 : 0;
                    }
                    if (want >= 0 && o.optInt("d") != want) { o.put("d", want); changed = true; }
                }
            }
            if (changed) { saveData(c, d); refreshAll(c); }
        } catch (Exception ignored) {}
    }

    static boolean dynSize(Context c, int wid) { return c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE).getBoolean("dyn_" + wid, false); }

    /** Schrift-Faktor: fest = 1; dynamisch = so groß wie möglich, ohne dass etwas abgeschnitten wird. */
    static float scale(Context c, int wid) {
        android.content.SharedPreferences fp = c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE);
        if (fp.contains("fs_" + wid)) return Math.max(0.8f, Math.min(1.6f, fp.getInt("fs_" + wid, 100) / 100f));
        if (!dynSize(c, wid)) return 1f;
        try {
            android.os.Bundle o = AppWidgetManager.getInstance(c).getAppWidgetOptions(wid);
            boolean land = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            int w = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
            int h = o.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (w <= 0 || h <= 0) return 1f;
            float fs = Math.max(0.8f, c.getResources().getConfiguration().fontScale);
            java.util.List<JSONObject> g = grouped(c);
            int rows = 0, heads = 0; float maxW = 0;
            for (JSONObject x : g) {
                rows++;
                if (x.optBoolean("_gh")) heads++;
                String tx = x.optString("x");
                float lead = 28 + (x.optString("t").isEmpty() ? 0 : 5 * 0.62f * 11.5f + 5) + (("in".equals(x.optString("k")) || "out".equals(x.optString("k"))) ? 25 : 0);
                float need = lead + tx.length() * 0.56f * 14f * fs;
                if (need > maxW) maxW = need;
            }
            if (rows == 0) return 1f;
            float availW = w - 16 - 4;
            float wf = maxW <= 0 ? 2f : (availW - 28) / Math.max(1f, maxW - 28);
            float content = rows * 25f * fs + heads * 18f * fs;
            float availH = h - 14 - 26 * fs;
            float hf = availH / content;
            float f = Math.min(wf, hf);
            return Math.max(0.7f, Math.min(1.6f, f));
        } catch (Exception e) { return 1f; }
    }

    static String expanded(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("exp", ""); }
    static void setExpanded(Context c, String id) { c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("exp", id == null ? "" : id).commit(); }
    static int textAlpha(Context c, int wid) { return Math.max(30, Math.min(100, c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE).getInt("ta_" + wid, 100))); }
    static boolean textBold(Context c, int wid) { return c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE).getBoolean("tb_" + wid, false); }

    /** Verschieben / Zuständigkeit aus dem Widget: für die App merken (sie übernimmt es beim nächsten Öffnen). */
    static synchronized void addAct(Context c, JSONObject a) {
        try {
            SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            JSONArray q = new JSONArray(p.getString("acts", "[]"));
            q.put(a);
            p.edit().putString("acts", q.toString()).commit();
        } catch (Exception ignored) {}
    }
    /** Schnell-Anlegen, das noch nicht in der Datenbank angekommen ist, erneut senden. */
    static void retryNew(Context c, String code) {
        try {
            SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
            JSONArray q = new JSONArray(p.getString("acts", "[]"));
            boolean ch = false;
            for (int k = 0; k < q.length(); k++) {
                JSONObject a = q.optJSONObject(k);
                if (a == null || !"new".equals(a.optString("op")) || a.optBoolean("ok")) continue;
                if (FamSync.create(c, code, a.optString("c"), a.optString("id"), a.optJSONObject("o"))) { a.put("ok", true); ch = true; }
            }
            if (ch) synchronized (TodoWidget.class) {
                JSONArray cur = new JSONArray(p.getString("acts", "[]"));
                for (int k = 0; k < cur.length(); k++) { JSONObject a = cur.optJSONObject(k); if (a == null || !"new".equals(a.optString("op"))) continue;
                    for (int j = 0; j < q.length(); j++) { JSONObject b = q.optJSONObject(j); if (b != null && b.optBoolean("ok") && b.optString("id").equals(a.optString("id"))) a.put("ok", true); } }
                p.edit().putString("acts", cur.toString()).commit();
            }
        } catch (Exception ignored) {}
    }

    static synchronized String takeActs(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String q = p.getString("acts", "[]");
        p.edit().remove("acts").commit();
        return q;
    }

    /** Gespeicherte Widget-Daten ändern (sofort sichtbar, bevor die App sie neu schickt). */
    static synchronized void saveData(Context c, JSONObject d) {
        try { c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("days", d.toString()).commit(); } catch (Exception ignored) {}
    }

    /** Ein Antippen im Widget ausführen (Abhaken, Aufklappen, Verschieben, Abgeben). */
    static void handle(Context c, String op, String tid, int dcur, String to) {
        if (tid == null) return;
        if ("exp".equals(op)) { setExpanded(c, tid.equals(expanded(c)) ? "" : tid); refreshAll(c); return; }
        if (tid.startsWith("ev:")) return;
        if ("tick".equals(op)) {
            int cur = dcur;
            JSONArray it = items(c);
            boolean real = false;
            if (it != null) for (int k = 0; k < it.length(); k++) { JSONObject o = it.optJSONObject(k); if (o != null && o.optString("i").equals(tid)) { cur = o.optInt("d"); real = o.optInt("r") == 1; } }
            toggle(c, tid, cur);
            setPend(c, tid, cur == 1 ? 0 : 1, real);
            refreshAll(c);
            MainActivity.flushWidget();
            JSONObject dat = data(c);
            JSONObject sy = dat == null ? null : dat.optJSONObject("sync");
            if (real && sy != null) {
                final String code = sy.optString("c"), me = sy.optString("me");
                final boolean want = cur != 1;
                final Context ac = c.getApplicationContext();
                new Thread(() -> { if (!FamSync.setDone(ac, code, me, tid, want)) LevaAlarm.kickQuick(ac); }).start();
            }
            return;
        }
        try {
            JSONObject d = data(c);
            if (d == null) return;
            final String day = selDay(c);
            JSONArray a = d.optJSONObject("days").optJSONArray(day);
            if (a == null) return;
            JSONObject sy = d.optJSONObject("sync");
            final String code = sy == null ? "" : sy.optString("c");
            final Context ac = c.getApplicationContext();
            if ("up".equals(op) || "down".equals(op)) {
                java.util.List<JSONObject> g = grouped(c);
                int idx = -1; for (int k = 0; k < g.size(); k++) if (g.get(k).optString("i").equals(tid)) idx = k;
                if (idx < 0) return;
                int j = "up".equals(op) ? idx - 1 : idx + 1;
                if (j < 0 || j >= g.size() || !g.get(j).optString("_g").equals(g.get(idx).optString("_g"))) return;
                String other = g.get(j).optString("i");
                // im gespeicherten Tag die beiden tauschen
                int pa = -1, pb = -1;
                for (int k = 0; k < a.length(); k++) { String i = a.optJSONObject(k).optString("i"); if (i.equals(tid)) pa = k; if (i.equals(other)) pb = k; }
                if (pa < 0 || pb < 0) return;
                JSONObject x = a.getJSONObject(pa); a.put(pa, a.getJSONObject(pb)); a.put(pb, x);
                saveData(c, d);
                final java.util.List<String> ids = new java.util.ArrayList<>();
                for (int k = 0; k < a.length(); k++) ids.add(a.optJSONObject(k).optString("i"));
                addAct(c, new JSONObject().put("op", "ord").put("date", day).put("ids", new JSONArray(ids)));
                refreshAll(c);
                MainActivity.flushWidget();
                new Thread(() -> FamSync.setOrder(ac, code, day, ids)).start();
                return;
            }
            if ("to".equals(op) && to != null) {
                JSONObject it = null;
                for (int k = 0; k < a.length(); k++) if (a.optJSONObject(k).optString("i").equals(tid)) it = a.optJSONObject(k);
                if (it == null) return;
                JSONArray own = it.optJSONArray("o");
                boolean only = own != null && own.length() > 1;
                java.util.List<String> nw = new java.util.ArrayList<>();
                nw.add(to);
                it.put("o", new JSONArray(nw));
                JSONArray mem = members(c);
                JSONArray w = new JSONArray();
                if (mem != null) for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m != null && to.equals(m.optString("id"))) w.put(new JSONObject().put("n", m.optString("n")).put("c", m.optString("c"))); }
                it.put("w", w);
                saveData(c, d);
                setExpanded(c, "");
                addAct(c, new JSONObject().put("op", "to").put("date", day).put("id", tid).put("w", new JSONArray(nw)));
                refreshAll(c);
                MainActivity.flushWidget();
                final boolean real = it.optInt("r") == 1 || !(tid.startsWith("ev_") || tid.startsWith("muell_"));
                if (real && !tid.startsWith("ev_") && !tid.startsWith("muell_")) new Thread(() -> FamSync.setOwners(ac, code, tid, nw)).start();
            }
        } catch (Exception ignored) {}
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
            JSONObject days = new JSONObject(json).optJSONObject("days");
            if (days == null) return;
            java.util.Iterator<String> ks = days.keys();
            while (ks.hasNext()) {
                JSONArray a = days.optJSONArray(ks.next());
                if (a == null) continue;
                for (int k = 0; k < a.length(); k++) {
                    JSONObject o = a.optJSONObject(k);
                    if (o != null && q.has(o.optString("i")) && q.optInt(o.optString("i")) == o.optInt("d")) q.remove(o.optString("i"));
                }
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
        if (SYNC.equals(a)) {
            final Context ac = c.getApplicationContext();
            final PendingResult pr = goAsync();
            android.widget.Toast.makeText(ac, "Abgleich läuft …", android.widget.Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                boolean ok = true;
                try { LevaAlarm.quick(ac); } catch (Exception e) { ok = false; }
                try { LevaAlarm.refresh(ac); } catch (Exception e) { ok = false; }
                final boolean fine = ok;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    CalData.refreshEverything(ac);
                    StringBuilder tl = new StringBuilder();
                    try { for (JSONObject e : CalData.list(CalData.load(ac), selDay(ac))) { if (tl.length() > 0) tl.append(", "); tl.append(e.optString("x")).append(e.optInt("td") == 1 ? "*" : ""); } } catch (Exception ignored) {}
                    android.widget.Toast.makeText(ac, (fine ? "Abgeglichen ✓" : "Abgleich hat nicht geklappt – Internet prüfen") + (pend(ac).length() > 0 ? "\nNoch nicht bestätigte Haken: " + pend(ac).length() + (FamSync.lastErr.isEmpty() ? "" : " (" + FamSync.lastErr + ")") : ""), android.widget.Toast.LENGTH_LONG).show();
                    pr.finish();
                });
            }).start();
            return;
        }
        if (TAP.equals(a)) {
            handle(c, i.getStringExtra("op") == null ? "tick" : i.getStringExtra("op"), i.getStringExtra("id"), i.getIntExtra("d", 0), i.getStringExtra("to"));
            return;
        }
        if (TICK.equals(a) || Intent.ACTION_TIME_CHANGED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)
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

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, android.os.Bundle o) {
        draw(c, m, id);
        m.notifyAppWidgetViewDataChanged(new int[]{id}, R.id.wlist);
    }

    static void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_todo);
        String sd = selDay(c);
        boolean isT = sd.equals(today());
        Date sdt = CalData.cal(sd).getTime();
        String d = new SimpleDateFormat("EE dd.MM.", Locale.GERMANY).format(sdt).replaceFirst("^(\\p{L}+)\\.", "$1");
        Calendar tk = Calendar.getInstance(); tk.add(Calendar.DAY_OF_YEAR, 1); String tmw = CalData.iso(tk);
        tk.add(Calendar.DAY_OF_YEAR, -2); String yst = CalData.iso(tk);
        v.setTextViewText(R.id.wdate, (isT ? "Heute · " : sd.equals(tmw) ? "Morgen · " : sd.equals(yst) ? "Gestern · " : "") + d);
        CalData.bg(c, v, id);
        JSONArray it = items(c);
        int all = it == null ? 0 : it.length(), done = 0;
        if (it != null) for (int k = 0; k < it.length(); k++) if (it.optJSONObject(k) != null && it.optJSONObject(k).optInt("d") == 1) done++;
        int ta = textAlpha(c, id);
        v.setTextColor(R.id.wdate, TodoWidgetService.alpha(android.graphics.Color.parseColor("#22252B"), ta));
        v.setTextViewTextSize(R.id.wdate, android.util.TypedValue.COMPLEX_UNIT_SP, 15f * scale(c, id));
        v.setTextViewText(R.id.wcount, "");
        v.setViewVisibility(R.id.wcount, View.GONE);
        v.setTextColor(R.id.wcount, TodoWidgetService.alpha(android.graphics.Color.parseColor("#16A34A"), ta));
        // ein Stück pro Aufgabe, Farbe der zuständigen Person
        v.removeAllViews(R.id.wsegs);
        java.util.List<JSONObject> gl = grouped(c);
        JSONArray mem = members(c);
        if (false) {
            v.setViewVisibility(R.id.wsegs, View.VISIBLE);
            v.setViewVisibility(R.id.wbar, View.GONE);
            for (JSONObject o : gl) {
                RemoteViews sg = new RemoteViews(c.getPackageName(), R.layout.w_seg1);
                int c1 = android.graphics.Color.GRAY, c2;
                JSONArray own = o.optJSONArray("o");
                java.util.List<Integer> cs = new java.util.ArrayList<>();
                if (own != null && mem != null) for (int q = 0; q < own.length(); q++) for (int k = 0; k < mem.length(); k++) { JSONObject mm = mem.optJSONObject(k); if (mm != null && mm.optString("id").equals(own.optString(q))) { try { cs.add(android.graphics.Color.parseColor(mm.optString("c"))); } catch (Exception ignored) {} } }
                if (cs.isEmpty()) { JSONArray w = o.optJSONArray("w"); if (w != null) for (int q = 0; q < w.length(); q++) { try { cs.add(android.graphics.Color.parseColor(w.optJSONObject(q).optString("c"))); } catch (Exception ignored) {} } }
                if (!cs.isEmpty()) c1 = cs.get(0);
                c2 = cs.size() > 1 ? cs.get(1) : c1;
                boolean dn = o.optInt("d") == 1;
                sg.setInt(R.id.sl, "setColorFilter", dn ? c1 : TodoWidgetService.alpha(c1, 30));
                sg.setInt(R.id.sr, "setColorFilter", dn ? c2 : TodoWidgetService.alpha(c2, 30));
                v.addView(R.id.wsegs, sg);
            }
        } else {
            v.setViewVisibility(R.id.wsegs, View.GONE);
            v.setViewVisibility(R.id.wbar, View.GONE);
        }
        v.setTextViewText(R.id.wempty, it == null ? "Bitte die App kurz öffnen" : isT ? "Heute keine To-Dos 🎉" : "An diesem Tag keine To-Dos");

        if (android.os.Build.VERSION.SDK_INT >= 31) {
            TodoWidgetService.F f = new TodoWidgetService.F(c, id);
            f.onDataSetChanged();
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2);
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
        v.setOnClickPendingIntent(R.id.wsync, PendingIntent.getBroadcast(c, 34000 + id, new Intent(c, TodoWidget.class).setAction(SYNC), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        {
            Intent qa = new Intent(c, QuickAddActivity.class).putExtra("day", selDay(c)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            v.setOnClickPendingIntent(R.id.wplus, PendingIntent.getActivity(c, 33000 + id, qa, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        }
        // Knöpfe (Plus, Abgleich, Zahnrad) so breit wie ein Tages-Reiter – passt sich der Widget-Breite an
        int ww = 0;
        try {
            android.os.Bundle wo = m.getAppWidgetOptions(id);
            boolean land = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            ww = wo.getInt(land ? AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        } catch (Throwable ignored) {}
        // Immer 7 Tage (heute + 6); die Größe der Reiter und Knöpfe passt sich der Widget-Breite an
        final int nTabs = 7;
        final float tabSp = ww <= 0 ? 15f : Math.max(10f, Math.min(15f, ((ww - 16f - 24f - 34f) / 7f) * 0.30f));
        if (android.os.Build.VERSION.SDK_INT >= 31) try {
            if (ww > 0) {
                float tw = Math.max(26f, Math.min(64f, (ww - 8f - 8f - nTabs * 3f) / nTabs));
                float th = Math.max(30f, Math.min(40f, tw * 0.75f));
                int U = android.util.TypedValue.COMPLEX_UNIT_DIP;
                // W2: Plus oben in der Leiste, darunter ↻ und ⚙ als schmale Spalte – alle gleich breit
                float pw = Math.max(30f, Math.min(44f, tw * 0.8f));
                v.setViewLayoutWidth(R.id.wplus, pw, U);
                for (int bid : new int[]{R.id.wsync, R.id.wgear}) v.setViewLayoutWidth(bid, pw, U);
            }
        } catch (Throwable ignored) {}
        // Reiter fest Mo–So; jeder zeigt den nächsten passenden Tag ab heute (vergangene Tage = schon nächste Woche)
        v.removeAllViews(R.id.wtabs);
        String selT = selDay(c), todayS = CalData.today();
        SimpleDateFormat wdf = new SimpleDateFormat("EE", Locale.GERMANY);
        Calendar now0 = Calendar.getInstance();
        int todayIdx = (now0.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Mo = 0 … So = 6
        for (int ti = 0; ti < nTabs; ti++) {
            Calendar tc = Calendar.getInstance();
            tc.add(Calendar.DAY_OF_YEAR, (ti - todayIdx + 7) % 7);
            String ds = CalData.iso(tc);
            RemoteViews tb = new RemoteViews(c.getPackageName(), R.layout.w_dtab);
            // T5: Wochentag klein oben, Tageszahl groß darunter; gewählter Tag dunkel; äußere Reiter folgen der Rahmenrundung
            String wd = wdf.format(tc.getTime()).replace(".", "").toUpperCase(Locale.GERMANY), dn = String.valueOf(tc.get(Calendar.DAY_OF_MONTH));
            // S3: Wochentag klein vor der Zahl, eine Zeile
            wd = wd.charAt(0) + wd.substring(1).toLowerCase(Locale.GERMANY);
            android.text.SpannableString sp = new android.text.SpannableString(wd + " " + dn);
            sp.setSpan(new android.text.style.RelativeSizeSpan(0.62f), 0, wd.length(), 0);
            sp.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), wd.length() + 1, sp.length(), 0);
            tb.setTextViewText(R.id.dtab, sp);
            tb.setTextViewTextSize(R.id.dtab, android.util.TypedValue.COMPLEX_UNIT_SP, tabSp);
            boolean on = ds.equals(selT), isTd = ds.equals(todayS);
            // gewählt = dunkel; heute (wenn ein anderer Tag gewählt ist) = dunkler Rahmen
            int bg = ti == 0 ? (on ? R.drawable.w_t5sl : isTd ? R.drawable.w_t5tl : R.drawable.w_t5l) : (on ? R.drawable.w_t5s : isTd ? R.drawable.w_t5t : R.drawable.w_t5);
            tb.setInt(R.id.dtab, "setBackgroundResource", bg);
            tb.setTextColor(R.id.dtab, android.graphics.Color.parseColor(on ? "#FFFFFF" : "#5B636C"));
            tb.setOnClickPendingIntent(R.id.dtab, CalMonthWidget.dayTap(c, ds, 31000 + ti));
            v.addView(R.id.wtabs, tb);
        }
        v.setOnClickPendingIntent(R.id.wempty, pi);
        Intent tap = new Intent(c, WidgetTap.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        PendingIntent tpl = PendingIntent.getActivity(c, 5, tap, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        v.setPendingIntentTemplate(R.id.wlist, tpl);
        m.updateAppWidget(id, v);
    }
}
