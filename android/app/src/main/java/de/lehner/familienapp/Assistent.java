package de.lehner.familienapp;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/** Anschluss für den Assistenten auf diesem Handy: To-Dos von heute lesen, abhaken, auf morgen schieben, eigene Termine lesen und Neues eintragen (To-Do, Termin, Einkauf, Ausgabe). Andere Apps kommen nicht hinein. */
public class Assistent extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String was, String id, Bundle x) {
        if (!"de.lehner.assistent".equals(getCallingPackage())) throw new SecurityException("Nur der Assistent");
        Context c = getContext(); Bundle b = new Bundle();
        long ruf = android.os.Binder.clearCallingIdentity();
        try {
            if ("todos".equals(was)) b.putString("todos", todos(c));
            else if ("aufgaben".equals(was)) b.putString("aufgaben", aufgaben(c, id));
            else if ("haken".equals(was)) b.putBoolean("ok", haken(c, id, x != null && x.getBoolean("fertig", true)));
            else if ("morgen".equals(was)) b.putBoolean("ok", morgen(c, id));
            else if ("termine".equals(was)) { JSONObject cal = CalData.load(c); b.putString("termine", termine(cal, ich(TodoWidget.data(c)), CalData.today(), 28).toString()); b.putString("muell", muell(cal, CalData.today(), 70).toString()); }
            else if ("glaeser".equals(was)) b.putString("glaeser", glaeser(c, LevaAlarm.code(c)).toString());
            else if ("kalender".equals(was)) b.putString("kalender", kalender(CalData.load(c), CalData.today(), 90).toString());
            else if ("pruefen".equals(was)) b.putString("termin", pruefen(c, LevaAlarm.code(c), id).toString());
            else if ("aendern".equals(was)) b.putBoolean("ok", aendern(c, id, new JSONObject(x == null ? "{}" : x.getString("eintrag", "{}"))));
            else if ("neu".equals(was)) b.putBoolean("ok", neu(c, id, new JSONObject(x == null ? "{}" : x.getString("eintrag", "{}"))));
        } catch (Exception e) { b.putBoolean("ok", false); }
        finally { android.os.Binder.restoreCallingIdentity(ruf); }
        return b;
    }

    /** Immer heute, egal welcher Tag im Widget gewählt ist. null = App war lange nicht offen. */
    static JSONArray heute(Context c) {
        JSONObject d = TodoWidget.data(c), t = d == null ? null : d.optJSONObject("days");
        return t == null ? null : t.optJSONArray(TodoWidget.today());
    }
    static JSONObject finde(JSONArray a, String id) {
        if (a != null && id != null) for (int k = 0; k < a.length(); k++) { JSONObject o = a.optJSONObject(k); if (o != null && id.equals(o.optString("i"))) return o; }
        return null;
    }
    static int stand(Context c, JSONObject o) {
        String id = o.optString("i"); JSONObject p = TodoWidget.pend(c).optJSONObject(id), q = TodoWidget.queue(c);
        return p != null ? p.optInt("d") : q.has(id) ? q.optInt(id) : o.optInt("d");
    }

    /** Vorname des Inhabers dieses Handys, so wie er an den Terminen hängt. */
    static String ich(JSONObject d) {
        String me = d == null || d.optJSONObject("sync") == null ? "" : d.optJSONObject("sync").optString("me"); JSONArray mem = d == null ? null : d.optJSONArray("mem");
        if (!me.isEmpty() && mem != null) for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m != null && me.equals(m.optString("id"))) return m.optString("n").trim(); }
        return "";
    }
    /** Alles, woran der Magnet des Inhabers hängt: mit Uhrzeit ist es immer ein Termin, auch wenn es als To-Do angelegt ist. Ohne Uhrzeit nur echte Kalendereinträge. Kein Müll, keine Erinnerungen, nichts Abgehaktes. Mehrtägiges steht einmal drin. */
    static JSONArray termine(JSONObject cal, String ich, String ab, int tage) throws Exception {
        JSONArray r = new JSONArray(); java.util.Set<String> da = new java.util.HashSet<>(); Calendar k = CalData.cal(ab); if (ich.isEmpty()) return r;
        for (int n = 0; n <= tage; n++, k.add(Calendar.DAY_OF_YEAR, 1)) { String tag = CalData.iso(k);
            for (JSONObject o : CalData.list(cal, tag)) { String id = o.optString("i"), s = o.optString("s"), x = o.optString("x").trim(); JSONArray w = o.optJSONArray("w"); boolean mein = false;
                String zeit = o.optInt("ad") == 1 ? "" : o.optString("t"); if (o.optInt("m") == 1 || o.optInt("dn") == 1 || (zeit.isEmpty() && id.startsWith("td_")) || x.isEmpty() || x.startsWith("\u23F0")) continue;
                for (int q = 0; w != null && q < w.length(); q++) if (w.optJSONObject(q) != null && ich.equalsIgnoreCase(w.optJSONObject(q).optString("n").trim())) mein = true;
                if (!mein || !da.add(id + "|" + (s.isEmpty() ? tag : s))) continue;
                r.put(new JSONObject().put("id", id).put("titel", x).put("datum", s.isEmpty() ? tag : s).put("bis", o.optString("z")).put("zeit", zeit).put("ende", o.optString("e"))); } }
        return r;
    }

    /** Alle Termine und To-Dos mit Uhrzeit der nächsten Wochen, zum Aussuchen beim Ändern. Jeder Eintrag steht einmal drin. */
    static JSONArray kalender(JSONObject cal, String ab, int tage) throws Exception {
        JSONArray r = new JSONArray(); java.util.Set<String> da = new java.util.HashSet<>(); Calendar k = CalData.cal(ab);
        for (int n = 0; n <= tage && r.length() < 150; n++, k.add(Calendar.DAY_OF_YEAR, 1)) { String tag = CalData.iso(k);
            for (JSONObject o : CalData.list(cal, tag)) { String id = o.optString("i"), x = o.optString("x").trim(), zeit = o.optInt("ad") == 1 ? "" : o.optString("t");
                if (id.isEmpty() || x.isEmpty() || o.optInt("m") == 1 || o.optInt("dn") == 1 || x.startsWith("\u23F0") || x.startsWith("\uD83C\uDF82") || (zeit.isEmpty() && id.startsWith("td_")) || !da.add(id)) continue;
                StringBuilder w = new StringBuilder(); JSONArray l = o.optJSONArray("w"); for (int q = 0; l != null && q < l.length(); q++) if (l.optJSONObject(q) != null) w.append(w.length() > 0 ? ", " : "").append(l.optJSONObject(q).optString("n").trim());
                r.put(new JSONObject().put("id", id).put("titel", x).put("datum", o.optString("s").isEmpty() ? tag : o.optString("s")).put("bis", o.optString("z")).put("zeit", zeit).put("ende", o.optString("e")).put("wer", w.toString())); } }
        return r;
    }
    static String ort(String id) { return id.startsWith("td_") ? "todos/" + id.substring(3) : "events/" + id; }
    static JSONObject hole(Context c, String code, String id) throws Exception {
        if (code.isEmpty() || id == null || !id.matches("[A-Za-z0-9_\\-]{2,80}")) return null;
        return new JSONObject(FamSync.http("GET", FamSync.base(code) + ort(id), null, FamSync.token(c))).optJSONObject("fields");
    }
    /** Genauer Stand aus der Datenbank. „serie“ = wiederholt sich, das ändert der Assistent nicht, weil es alle Tage träfe. */
    static JSONObject pruefen(Context c, String code, String id) throws Exception {
        JSONObject f = hole(c, code, id); if (f == null) return new JSONObject();
        boolean td = id.startsWith("td_"); JSONObject rep = f.optJSONObject("rep"), w = f.optJSONObject("weekly");
        boolean serie = td ? w != null && w.optBoolean("booleanValue") : rep != null && !rep.has("nullValue") && !(rep.has("stringValue") && rep.optString("stringValue").isEmpty()) && !(rep.has("booleanValue") && !rep.optBoolean("booleanValue"));
        return new JSONObject().put("id", id).put("titel", text(f.optJSONObject(td ? "text" : "title"))).put("datum", text(f.optJSONObject(td ? "due" : "date"))).put("bis", td ? "" : text(f.optJSONObject("endDate"))).put("zeit", text(f.optJSONObject("time")))
            .put("ende", td ? "" : text(f.optJSONObject("end"))).put("ort", td ? "" : text(f.optJSONObject("place"))).put("serie", serie)
            .put("todo", LevaAlarm.todoArt(f)).put("cat", text(f.optJSONObject("cat"))).put("members", new JSONArray(LevaAlarm.av(f, "members")));
    }
    static int min(String t) { return t.matches("\\d{1,2}:\\d\\d") ? Integer.parseInt(t.split(":")[0]) * 60 + Integer.parseInt(t.split(":")[1]) : -1; }
    /** Welche Felder sich ändern. Dauer und Anzahl der Tage bleiben gleich, wenn nichts anderes gesagt ist. */
    static JSONObject felder(JSONObject alt, JSONObject e, boolean td) throws Exception {
        JSONObject o = new JSONObject(); String titel = wert(e, "titel", 200), tag = muster(e, "datum", TAG), zeit = muster(e, "zeit", UHR), ende = muster(e, "ende", UHR); boolean ganz = e.optBoolean("ganztags", false);
        if (!titel.isEmpty()) o.put(td ? "text" : "title", titel);
        if (!tag.isEmpty() && !tag.equals(alt.optString("datum"))) { if (td) o.put("due", tag).put("list", "wd" + (CalData.cal(tag).get(Calendar.DAY_OF_WEEK) - 1));
            else { o.put("date", tag); String bis = alt.optString("bis"); if (!bis.isEmpty() && TAG.matcher(alt.optString("datum")).matches()) { long d = Math.round((CalData.cal(bis).getTimeInMillis() - CalData.cal(alt.optString("datum")).getTimeInMillis()) / 864e5); Calendar k = CalData.cal(tag); k.add(Calendar.DAY_OF_YEAR, (int) d); o.put("endDate", CalData.iso(k)); } } }
        if (ganz && !td) o.put("time", "").put("end", "");
        else { if (!zeit.isEmpty()) { o.put("time", zeit); int a = min(alt.optString("zeit")), b = min(alt.optString("ende")), n = min(zeit); if (!td && ende.isEmpty() && b >= 0) { int neu = a >= 0 && b > a ? n + b - a : -1; o.put("end", neu > n && neu < 1440 ? String.format(Locale.ROOT, "%02d:%02d", neu / 60, neu % 60) : ""); } }
            if (!td && !ende.isEmpty()) o.put("end", ende); }
        if (!td && !wert(e, "ort", 80).isEmpty()) o.put("place", wert(e, "ort", 80));
        return o;
    }
    /** Ändert den vorhandenen Eintrag, es entsteht nie ein zweiter. */
    static boolean aendern(Context c, String id, JSONObject e) throws Exception {
        String code = LevaAlarm.code(c); JSONObject alt = pruefen(c, code, id); if (!alt.has("id") || alt.optBoolean("serie")) return false;
        JSONObject o = felder(alt, e, id.startsWith("td_")); if (o.length() == 0) return true; o.put("t", System.currentTimeMillis());
        StringBuilder u = new StringBuilder(FamSync.base(code) + ort(id) + "?currentDocument.exists=true"); java.util.Iterator<String> it = o.keys(); while (it.hasNext()) u.append("&updateMask.fieldPaths=").append(it.next());
        FamSync.http("PATCH", u.toString(), new JSONObject().put("fields", FamSync.fields(o)).toString(), FamSync.token(c));
        try { zeigen(c, id, alt, o); } catch (Throwable ignored) { }
        return true;
    }
    /** Gleich überall zeigen: Kalender-Widgets, To-Do-Widget und die offene App. */
    static void zeigen(Context c, String id, JSONObject alt, JSONObject o) throws Exception {
        boolean td = id.startsWith("td_"); String titel = o.has("title") || o.has("text") ? o.optString("title", o.optString("text")) : null, tag = o.has("date") || o.has("due") ? o.optString("date", o.optString("due")) : null, zeit = o.has("time") ? o.optString("time") : null, ende = o.has("end") ? o.optString("end") : null;
        CalData.patchEvent(c, id, titel, tag, zeit, ende);
        if (td) TodoWidget.patchTodo(c, id.substring(3), titel, zeit, null, tag); else { TodoWidget.patchEvent(c, id, titel, tag, zeit); String d0 = alt.optString("datum"), b0 = alt.optString("bis"); java.util.List<String> wer = new java.util.ArrayList<>(); JSONArray m = alt.optJSONArray("members"); for (int k = 0; m != null && k < m.length(); k++) wer.add(m.optString(k));
            if (b0.isEmpty() || b0.equals(d0)) TodoWidget.ordneEvent(c, id, titel == null ? alt.optString("titel") : titel, tag == null ? d0 : tag, zeit == null ? alt.optString("zeit") : zeit, wer, alt.optInt("todo", -1), alt.optString("cat")); }
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> CalData.refreshEverything(c));
        MainActivity.nachladen();
    }

    /** Die nächsten Abholtage mit Tonne oder Sack, heute zuerst. */
    static JSONArray muell(JSONObject cal, String ab, int tage) throws Exception {
        JSONArray r = new JSONArray(); Calendar k = CalData.cal(ab);
        for (int n = 0; n <= tage && r.length() < 8; n++, k.add(Calendar.DAY_OF_YEAR, 1)) { String tag = CalData.iso(k); java.util.Set<String> t = new java.util.LinkedHashSet<>();
            for (JSONObject o : CalData.list(cal, tag)) if (o.optInt("m") == 1 && !o.optString("x").trim().isEmpty()) t.add(o.optString("x").trim());
            if (!t.isEmpty()) r.put(new JSONObject().put("titel", android.text.TextUtils.join(" + ", t)).put("datum", tag)); }
        return r;
    }

    /** Alles, was an diesem Tag im To-Do-Widget steht, auch die Termine darin und die Aufgaben der anderen. Ohne „liste“ kennt das Widget den Tag nicht. */
    static String aufgaben(Context c, String tag) throws Exception {
        JSONObject d = TodoWidget.data(c), r = new JSONObject().put("tag", tag == null ? "" : tag); JSONArray a = d == null || d.optJSONObject("days") == null || tag == null ? null : d.optJSONObject("days").optJSONArray(tag); if (a == null) return r.toString();
        String ich = d.optJSONObject("sync") == null ? "" : d.optJSONObject("sync").optString("me"); JSONArray l = new JSONArray();
        for (int k = 0; k < a.length(); k++) { JSONObject o = a.optJSONObject(k); if (o == null) continue; JSONArray wer = o.optJSONArray("o"), w = o.optJSONArray("w"), namen = new JSONArray(); boolean mein = false;
            for (int q = 0; wer != null && q < wer.length(); q++) if (wer.optString(q).equals(ich)) mein = true;
            for (int q = 0; w != null && q < w.length(); q++) if (w.optJSONObject(q) != null) namen.put(w.optJSONObject(q).optString("n").trim());
            l.put(new JSONObject().put("text", o.optString("f", o.optString("x"))).put("zeit", o.optString("t")).put("wer", namen).put("mein", mein || wer == null || wer.length() == 0).put("termin", o.optString("i").startsWith("ev_")).put("fertig", stand(c, o) == 1)); }
        return r.put("liste", l).toString();
    }

    static String todos(Context c) throws Exception {
        JSONObject d = TodoWidget.data(c), r = new JSONObject().put("tag", TodoWidget.today());
        JSONArray a = heute(c);
        if (d == null || a == null) return r.toString();
        String ich = d.optJSONObject("sync") == null ? "" : d.optJSONObject("sync").optString("me");
        JSONArray l = new JSONArray();
        for (int k = 0; k < a.length(); k++) {
            JSONObject o = a.optJSONObject(k); if (o == null) continue;
            JSONArray wer = o.optJSONArray("o"); int n = wer == null ? 0 : wer.length(); boolean mein = false;
            for (int q = 0; q < n; q++) if (wer.optString(q).equals(ich)) mein = true;
            if (n > 0 && !mein) continue;                                                    // nur für andere
            l.put(new JSONObject().put("id", o.optString("i")).put("text", o.optString("f", o.optString("x"))).put("zeit", o.optString("t"))
                .put("gemeinsam", n != 1).put("fertig", stand(c, o) == 1).put("schiebbar", o.optInt("r") == 1));
        }
        return r.put("ich", ich).put("liste", l).toString();
    }

    static boolean haken(Context c, String id, boolean fertig) {
        JSONObject o = finde(heute(c), id); if (o == null) return false;
        if ((stand(c, o) == 1) == fertig) return true;
        boolean echt = o.optInt("r") == 1;
        TodoWidget.toggle(c, id, fertig ? 0 : 1); TodoWidget.setPend(c, id, fertig ? 1 : 0, echt);
        TodoWidget.refreshAll(c); MainActivity.flushWidget();
        JSONObject sy = TodoWidget.data(c).optJSONObject("sync");
        if (echt && sy != null) { final Context ac = c.getApplicationContext(); final String code = sy.optString("c"), ich = sy.optString("me");
            new Thread(() -> { if (!FamSync.setDone(ac, code, ich, id, fertig)) LevaAlarm.kickQuick(ac); }).start(); }
        return true;
    }

    /** Nur einfache To-Dos. Erst in der Datenbank, dann hier: klappt es nicht, bleibt alles, wie es war. */
    static boolean morgen(Context c, String id) {
        JSONObject o = finde(heute(c), id); if (o == null || o.optInt("r") != 1 || stand(c, o) == 1) return false;
        Calendar k = Calendar.getInstance(); k.add(Calendar.DAY_OF_YEAR, 1);
        String tag = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(k.getTime()), liste = "wd" + (k.get(Calendar.DAY_OF_WEEK) - 1);
        if (!FamSync.setDay(c, LevaAlarm.code(c), id, liste, tag)) return false;
        TodoWidget.patchTodo(c, id, null, null, null, tag);
        return true;
    }

    static final java.util.regex.Pattern TAG = java.util.regex.Pattern.compile("20\\d\\d-[01]\\d-[0-3]\\d"), UHR = java.util.regex.Pattern.compile("[0-2]\\d:[0-5]\\d");
    static String wert(JSONObject e, String k, int max) { String t = e.isNull(k) ? "" : e.optString(k, "").trim(); return t.length() > max ? t.substring(0, max) : t; }
    static String muster(JSONObject e, String k, java.util.regex.Pattern m) { String t = wert(e, k, 10); return m.matcher(t).matches() ? t : ""; }

    /** Vornamen aus dem Gesprochenen zu Familienmitgliedern. „ich“ = Inhaber dieses Handys, „alle“ = ganze Familie, nichts Passendes = ich. */
    static JSONArray wer(JSONObject d, String ich, JSONArray namen) throws Exception {
        JSONArray mem = d.optJSONArray("mem"), r = new JSONArray(); java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        if (namen != null && mem != null) for (int i = 0; i < namen.length(); i++) { String n = namen.optString(i).trim().toLowerCase(Locale.GERMANY);
            if (n.equals("ich") && !ich.isEmpty()) ids.add(ich);
            for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m == null) continue; String v = m.optString("n").trim().toLowerCase(Locale.GERMANY);
                if (n.equals("alle") || (!n.isEmpty() && (v.equals(n) || v.split("\\s+")[0].equals(n)))) ids.add(m.optString("id")); } }
        if (ids.isEmpty() && !ich.isEmpty()) ids.add(ich);
        for (String i : ids) r.put(i); return r;
    }

    /** Die Kennung kommt vom Assistenten: Ein zweiter Versuch legt deshalb nichts doppelt an. */
    static boolean neu(Context c, String id, JSONObject e) throws Exception {
        JSONObject d = TodoWidget.data(c); String code = LevaAlarm.code(c);
        if (d == null || code.isEmpty() || id == null || !id.matches("as[a-z0-9]{6,24}")) return false;
        String ich = d.optJSONObject("sync") == null ? "" : d.optJSONObject("sync").optString("me"), art = wert(e, "art", 10), text = wert(e, "text", 200);
        long jetzt = System.currentTimeMillis(); String tag = muster(e, "datum", TAG);
        if (art.equals("einkauf")) {
            JSONArray l = e.optJSONArray("dinge"); String liste = liste(c, code, wert(e, "liste", 40)); if (l == null || l.length() == 0 || liste.isEmpty()) return false;
            boolean ok = true;
            for (int k = 0; k < Math.min(l.length(), 30); k++) { String t = l.optString(k).trim(); if (t.isEmpty()) continue;
                ok &= FamSync.create(c, code, "shop", id + "x" + k, new JSONObject().put("list", liste).put("text", t.length() > 120 ? t.substring(0, 120) : t).put("done", false).put("ts", jetzt + k).put("by", ich).put("_v", 1).put("t", jetzt)); }
            return ok;
        }
        if (art.equals("kasse")) {
            double b = Math.round(e.optDouble("betrag", 0) * 100) / 100.0; if (!(b > 0 && b < 100000)) return false;
            String kat = wert(e, "kategorie", 40);
            return FamSync.create(c, code, "money", id, new JSONObject().put("date", tag.isEmpty() ? CalData.today() : tag).put("amount", b).put("store", wert(e, "laden", 60)).put("category", kat.isEmpty() ? "Sonstiges" : kat)
                .put("note", text).put("payer", ich.isEmpty() ? JSONObject.NULL : ich).put("photo", "").put("_v", 1).put("t", jetzt));
        }
        if (art.equals("trinken")) {
            int n = e.optInt("anzahl", 1), ml = e.optInt("ml", 0); if (n < 1 || n > 12 || ml < 10 || ml > 3000) return false;
            String gid = wert(e, "gefaess", 60), name = wert(e, "name", 30), typ = wert(e, "typ", 10), zeit = muster(e, "zeit", UHR); boolean heute = tag.isEmpty() || tag.equals(CalData.today());
            if (zeit.isEmpty()) zeit = heute ? new SimpleDateFormat("HH:mm", Locale.GERMANY).format(new java.util.Date()) : "12:00";
            JSONArray w = wer(d, ich, e.optJSONArray("wer")); if (w.length() == 0) return false; boolean ok = true;
            for (int q = 0; q < w.length(); q++) for (int k = 0; k < n; k++)
                ok &= FamSync.create(c, code, "meals", id + "x" + q + "x" + k, trinken(gid, name, typ, ml, w.optString(q), heute ? CalData.today() : tag, zeit, jetzt + k));
            return ok;
        }
        boolean termin = art.equals("termin"); if (!termin && !art.equals("todo") || text.isEmpty()) return false;
        if (tag.isEmpty()) { if (termin) return false; tag = CalData.today(); }
        String zeit = muster(e, "zeit", UHR); JSONArray w = wer(d, ich, e.optJSONArray("wer")); JSONObject o = new JSONObject();
        if (termin) o.put("title", text).put("date", tag).put("endDate", "").put("time", zeit).put("end", muster(e, "ende", UHR)).put("place", wert(e, "ort", 80)).put("note", "").put("cat", "").put("members", w);
        else o.put("list", "wd" + (CalData.cal(tag).get(Calendar.DAY_OF_WEEK) - 1)).put("due", tag).put("text", text).put("time", zeit).put("who", "").put("whos", w).put("doneOn", "").put("weekly", false).put("order", -1);
        o.put("_v", 1).put("t", jetzt); String wo = termin ? "events" : "todos";
        if (!FamSync.create(c, code, wo, id, o)) return false;
        // Gleich in den Widgets zeigen, die App holt sich den Eintrag aus der Datenbank
        java.util.List<String> wl = new java.util.ArrayList<>(); for (int k = 0; k < w.length(); k++) wl.add(w.optString(k));
        try { QuickAddActivity.local(c, termin, id, text, tag, zeit, wl); } catch (Throwable ignored) { }
        return true;
    }

    /** Genau so, wie die App ein angetipptes Glas speichert: je Glas und Person ein Eintrag. */
    static JSONObject trinken(String gid, String name, String typ, int ml, String wer, String tag, String zeit, long t) throws Exception {
        return new JSONObject().put("kind", "drink").put("date", tag).put("time", zeit).put("gid", gid).put("gtype", typ.matches("glas|becher|tasse|flasche") ? typ : "glas").put("name", name.isEmpty() ? "Glas" : name)
            .put("ml", ml).put("members", new JSONArray().put(wer)).put("kcal", 0).put("portion", 1).put("_v", 1).put("t", t);
    }
    /** Die eigenen Gläser und Flaschen aus den Einstellungen, sonst die drei vorgegebenen. */
    static JSONArray glaeser(Context c, String code) throws Exception {
        JSONArray r = new JSONArray(), a = code.isEmpty() ? null : new JSONObject(FamSync.http("GET", FamSync.base(code) + "glasses?pageSize=100", null, FamSync.token(c))).optJSONArray("documents");
        for (int k = 0; a != null && k < a.length(); k++) { JSONObject x = a.optJSONObject(k), f = x.optJSONObject("fields"); if (f == null) continue; String id = x.optString("name"); id = id.substring(id.lastIndexOf('/') + 1);
            int ml = (int) Math.round(zahl(f.optJSONObject("ml"))); if (ml <= 0) continue; r.put(new JSONObject().put("id", id).put("name", text(f.optJSONObject("name"))).put("ml", ml).put("typ", text(f.optJSONObject("type")))); }
        if (r.length() == 0) { String[] i = {"_s", "_m", "_l"}, n = {"Kleines Glas", "Mittleres Glas", "Großes Glas"}; int[] m = {200, 250, 300}; for (int k = 0; k < 3; k++) r.put(new JSONObject().put("id", i[k]).put("name", n[k]).put("ml", m[k]).put("typ", "glas")); }
        return r;
    }
    static double zahl(JSONObject v) { return v == null ? 0 : v.has("integerValue") ? v.optDouble("integerValue", 0) : v.has("doubleValue") ? v.optDouble("doubleValue", 0) : pzahl(v.optString("stringValue")); }
    static double pzahl(String t) { try { return Double.parseDouble(t.trim().replace(',', '.')); } catch (Exception e) { return 0; } }
    static String text(JSONObject v) { return v == null ? "" : v.optString("stringValue").trim(); }

    /** Genannte Einkaufsliste, sonst die erste, wie in der App. */
    static String liste(Context c, String code, String name) throws Exception {
        JSONArray a = new JSONObject(FamSync.http("GET", FamSync.base(code) + "lists?pageSize=100", null, FamSync.token(c))).optJSONArray("documents"); if (a == null) return "";
        String erste = "", n = name.toLowerCase(Locale.GERMANY); double alt = Double.MAX_VALUE;
        for (int k = 0; k < a.length(); k++) { JSONObject x = a.optJSONObject(k), f = x.optJSONObject("fields"); if (f == null) continue; String id = x.optString("name"); id = id.substring(id.lastIndexOf('/') + 1);
            JSONObject t = f.optJSONObject("t0"); double z = t == null ? 0 : t.has("integerValue") ? t.optDouble("integerValue", 0) : t.optDouble("doubleValue", 0);
            if (!n.isEmpty() && f.optJSONObject("name") != null && f.optJSONObject("name").optString("stringValue").trim().toLowerCase(Locale.GERMANY).equals(n)) return id;
            if (z < alt) { alt = z; erste = id; } }
        return erste;
    }

    @Override public String getType(Uri u) { return null; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
