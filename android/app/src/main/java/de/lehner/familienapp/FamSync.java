package de.lehner.familienapp;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Schreibt ein Abhaken aus dem Widget sofort in die Familien-Daten (Firestore), ohne dass die App offen sein muss. */
public class FamSync {
    static final String KEY = "AIzaSyD-pc_cVDkRvFKmc-fibCA6bK98a7pmWMY";
    static final String PROJECT = "dart5-6abbc";

    static String http(String method, String url, String body, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000); c.setReadTimeout(15000);
        if ("PATCH".equals(method)) { c.setRequestMethod("POST"); c.setRequestProperty("X-HTTP-Method-Override", "PATCH"); }
        else c.setRequestMethod(method);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        if (body != null) { c.setDoOutput(true); try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); } }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) { byte[] b = new byte[4096]; int n; while ((n = in.read(b)) > 0) sb.append(new String(b, 0, n, "UTF-8")); in.close(); }
        if (code >= 400) throw new Exception("HTTP " + code + " " + sb);
        return sb.toString();
    }

    static synchronized String token(Context c) throws Exception {
        SharedPreferences p = c.getSharedPreferences(TodoWidget.PREF, Context.MODE_PRIVATE);
        String tok = p.getString("fs_tok", null), ref = p.getString("fs_ref", null);
        long exp = p.getLong("fs_exp", 0);
        if (tok != null && System.currentTimeMillis() < exp - 60000) return tok;
        JSONObject r;
        if (ref != null) {
            try {
                r = new JSONObject(http("POST", "https://securetoken.googleapis.com/v1/token?key=" + KEY, "{\"grant_type\":\"refresh_token\",\"refresh_token\":\"" + ref + "\"}", null));
                tok = r.optString("id_token"); ref = r.optString("refresh_token", ref);
                p.edit().putString("fs_tok", tok).putString("fs_ref", ref).putLong("fs_exp", System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000).commit();
                return tok;
            } catch (Exception ignored) {}
        }
        r = new JSONObject(http("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + KEY, "{\"returnSecureToken\":true}", null));
        tok = r.optString("idToken"); ref = r.optString("refreshToken");
        p.edit().putString("fs_tok", tok).putString("fs_ref", ref).putLong("fs_exp", System.currentTimeMillis() + r.optLong("expiresIn", 3600) * 1000).commit();
        return tok;
    }

    /** Aufgabe als erledigt / offen markieren. */
    static boolean setDone(Context c, String code, String me, String id, boolean done) {
        try {
            if (code == null || code.isEmpty() || id == null || id.isEmpty()) return false;
            String tok = token(c);
            long now = System.currentTimeMillis();
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date());
            JSONObject f = new JSONObject();
            f.put("doneOn", new JSONObject().put("stringValue", done ? day : ""));
            f.put("doneBy", new JSONObject().put("stringValue", done ? (me == null ? "" : me) : ""));
            f.put("doneTs", new JSONObject().put("integerValue", String.valueOf(done ? now : 0)));
            f.put("t", new JSONObject().put("integerValue", String.valueOf(now)));
            String path = "data/users/" + java.net.URLEncoder.encode(code.trim().toUpperCase(Locale.ROOT), "UTF-8") + "/lehners/todos/" + java.net.URLEncoder.encode(id, "UTF-8");
            String url = "https://firestore.googleapis.com/v1/projects/" + PROJECT + "/databases/(default)/documents/" + path
                    + "?updateMask.fieldPaths=doneOn&updateMask.fieldPaths=doneBy&updateMask.fieldPaths=doneTs&updateMask.fieldPaths=t&currentDocument.exists=true";
            http("PATCH", url, new JSONObject().put("fields", f).toString(), tok);
            lastErr = "";
            return true;
        } catch (Exception e) { String m = String.valueOf(e.getMessage()); lastErr = e.getClass().getSimpleName() + ": " + (m.length() > 120 ? m.substring(0, 120) : m); return false; }
    }

    static String base(String code) throws Exception {
        return "https://firestore.googleapis.com/v1/projects/" + PROJECT + "/databases/(default)/documents/data/users/"
                + java.net.URLEncoder.encode(code.trim().toUpperCase(Locale.ROOT), "UTF-8") + "/lehners/";
    }

    /** Reihenfolge des Tages (wie beim Ziehen in der App). */
    static boolean setOrder(Context c, String code, String day, java.util.List<String> ids) {
        try {
            if (code == null || code.isEmpty()) return false;
            String tok = token(c);
            org.json.JSONArray vals = new org.json.JSONArray();
            for (String i : ids) vals.put(new JSONObject().put("stringValue", i));
            JSONObject f = new JSONObject();
            f.put("ids", new JSONObject().put("arrayValue", new JSONObject().put("values", vals)));
            f.put("t", new JSONObject().put("integerValue", String.valueOf(System.currentTimeMillis())));
            f.put("_v", new JSONObject().put("integerValue", "1"));
            String url = base(code) + "settings/" + java.net.URLEncoder.encode("tord_" + day, "UTF-8") + "?updateMask.fieldPaths=ids&updateMask.fieldPaths=t&updateMask.fieldPaths=_v";
            http("PATCH", url, new JSONObject().put("fields", f).toString(), tok);
            return true;
        } catch (Exception e) { return false; }
    }

    /** Zuständigkeit einer Aufgabe ändern. */
    static boolean setOwners(Context c, String code, String id, java.util.List<String> whos) {
        try {
            if (code == null || code.isEmpty()) return false;
            String tok = token(c);
            org.json.JSONArray vals = new org.json.JSONArray();
            for (String i : whos) vals.put(new JSONObject().put("stringValue", i));
            JSONObject f = new JSONObject();
            f.put("whos", new JSONObject().put("arrayValue", new JSONObject().put("values", vals)));
            f.put("who", new JSONObject().put("stringValue", ""));
            f.put("t", new JSONObject().put("integerValue", String.valueOf(System.currentTimeMillis())));
            String url = base(code) + "todos/" + java.net.URLEncoder.encode(id, "UTF-8") + "?updateMask.fieldPaths=whos&updateMask.fieldPaths=who&updateMask.fieldPaths=t&currentDocument.exists=true";
            http("PATCH", url, new JSONObject().put("fields", f).toString(), tok);
            return true;
        } catch (Exception e) { return false; }
    }
    /** To-Do auf einen anderen Tag legen (Wochentagsliste und Datum). */
    static boolean setDay(Context c, String code, String id, String list, String due) {
        try {
            if (code == null || code.isEmpty()) return false;
            JSONObject f = new JSONObject();
            f.put("list", new JSONObject().put("stringValue", list));
            f.put("due", new JSONObject().put("stringValue", due));
            f.put("t", new JSONObject().put("integerValue", String.valueOf(System.currentTimeMillis())));
            String url = base(code) + "todos/" + java.net.URLEncoder.encode(id, "UTF-8") + "?updateMask.fieldPaths=list&updateMask.fieldPaths=due&updateMask.fieldPaths=t&currentDocument.exists=true";
            http("PATCH", url, new JSONObject().put("fields", f).toString(), token(c));
            return true;
        } catch (Exception e) { return false; }
    }
    /** JSON-Wert in Firestore-Schreibweise umwandeln. */
    static JSONObject fv(Object v) throws Exception {
        JSONObject r = new JSONObject();
        if (v == null || v == JSONObject.NULL) r.put("nullValue", JSONObject.NULL);
        else if (v instanceof Boolean) r.put("booleanValue", v);
        else if (v instanceof Integer || v instanceof Long) r.put("integerValue", String.valueOf(v));
        else if (v instanceof Number) r.put("doubleValue", ((Number) v).doubleValue());
        else if (v instanceof org.json.JSONArray) {
            org.json.JSONArray a = (org.json.JSONArray) v, out = new org.json.JSONArray();
            for (int i = 0; i < a.length(); i++) out.put(fv(a.opt(i)));
            r.put("arrayValue", new JSONObject().put("values", out));
        } else if (v instanceof JSONObject) r.put("mapValue", new JSONObject().put("fields", fields((JSONObject) v)));
        else r.put("stringValue", String.valueOf(v));
        return r;
    }

    static JSONObject fields(JSONObject o) throws Exception {
        JSONObject f = new JSONObject();
        java.util.Iterator<String> it = o.keys();
        while (it.hasNext()) { String k = it.next(); f.put(k, fv(o.opt(k))); }
        return f;
    }

    /** Neuen Eintrag (To-Do oder Termin) anlegen – wie in der App. */
    static volatile String lastErr = "";
    static boolean create(Context c, String code, String coll, String id, JSONObject obj) {
        lastErr = "";
        try {
            if (code == null || code.isEmpty()) return false;
            String tok = token(c);
            String url = base(code) + coll + "/" + java.net.URLEncoder.encode(id, "UTF-8") + "?currentDocument.exists=false";
            http("PATCH", url, new JSONObject().put("fields", fields(obj)).toString(), tok);
            return true;
        } catch (Exception e) {
            String m = String.valueOf(e.getMessage());
            if (m.contains("409") || m.contains("ALREADY_EXISTS")) return true;
            lastErr = e.getClass().getSimpleName() + ": " + (m.length() > 140 ? m.substring(0, 140) : m);
            return false;
        }
    }
}
