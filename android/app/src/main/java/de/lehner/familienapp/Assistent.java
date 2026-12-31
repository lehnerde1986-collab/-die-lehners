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

/** Anschluss für den Assistenten auf diesem Handy: To-Dos von heute lesen, abhaken, auf morgen schieben. Andere Apps kommen nicht hinein. */
public class Assistent extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String was, String id, Bundle x) {
        if (!"de.lehner.assistent".equals(getCallingPackage())) throw new SecurityException("Nur der Assistent");
        Context c = getContext(); Bundle b = new Bundle();
        long ruf = android.os.Binder.clearCallingIdentity();
        try {
            if ("todos".equals(was)) b.putString("todos", todos(c));
            else if ("haken".equals(was)) b.putBoolean("ok", haken(c, id, x != null && x.getBoolean("fertig", true)));
            else if ("morgen".equals(was)) b.putBoolean("ok", morgen(c, id));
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

    @Override public String getType(Uri u) { return null; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
