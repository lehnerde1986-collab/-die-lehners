package de.lehner.familienapp;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Schnell-Anlegen vom Widget (Vorschlag S1): To-Do oder Termin, Was?, Für wen, Datum, Uhrzeit,
 * „＋ Foto“ (erst beim Antippen: Kamera / Galerie) und „＋ Notiz“. Speichert direkt in die Familien-Daten,
 * ohne die App zu öffnen.
 */
public class QuickAddActivity extends Activity {
    static final int TEAL = 0xFF14A3A0, DARK = 0xFF22252B, GREY = 0xFFF1F3F5, PILL = 0xFFEEF1F4;
    static final int REQ_CAM = 41, REQ_GAL = 42, MAXPH = 4;

    /** Zustand überlebt das Neuerstellen der Ansicht (z. B. nach der Kamera). */
    static class St { boolean ev; String text = "", date = "", time = "", note = ""; List<String> who = new ArrayList<>(); List<String> ph = new ArrayList<>(); boolean phOpen, noteOpen; }
    static St st;

    final Handler h = new Handler(Looper.getMainLooper());
    float dp;
    int px(float v) { return Math.round(v * dp); }

    LinearLayout card, whoRow, phPanel, phThumbs;
    Flow pills;
    TextView segTd, segEv, err, save;
    EditText what, note;
    JSONArray mem;
    String code = "", me = "";
    boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        final Context ac0 = getApplicationContext();
        Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
            try { java.io.StringWriter sw = new java.io.StringWriter(); ex.printStackTrace(new java.io.PrintWriter(sw)); String t = sw.toString();
                ac0.getSharedPreferences(TodoWidget.PREF, Context.MODE_PRIVATE).edit().putString("qa_crash", t.length() > 600 ? t.substring(0, 600) : t).commit(); } catch (Throwable ignored) {}
            if (prev != null) prev.uncaughtException(th, ex);
        });
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        JSONObject d = TodoWidget.data(this);
        mem = d == null ? null : d.optJSONArray("mem");
        JSONObject sy = d == null ? null : d.optJSONObject("sync");
        if (sy != null) { code = sy.optString("c"); me = sy.optString("me"); }
        if (b == null || st == null) {
            st = new St();
            String day = getIntent().getStringExtra("day");
            st.date = day == null || day.isEmpty() ? CalData.today() : day;
            if (!me.isEmpty()) st.who.add(me);
        }
        build();
    }

    @Override public void onBackPressed() { close(); }

    @Override protected void onPause() { super.onPause(); keep(); }

    void keep() { if (st == null) return; if (what != null) st.text = what.getText().toString(); if (note != null) st.note = note.getText().toString(); }

    static GradientDrawable round(int fill, float r, int stroke, int sw) {
        GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(r); if (sw > 0) g.setStroke(sw, stroke); return g;
    }

    TextView tv(String s, float sp, int col, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(col); if (bold) t.setTypeface(Typeface.DEFAULT_BOLD); return t;
    }

    TextView pill(String s, int fill, int col) {
        TextView t = tv(s, 13, col, false);
        t.setPadding(px(11), px(6), px(11), px(6));
        t.setBackground(round(fill, px(99), 0, 0));
        t.setSingleLine(true);
        return t;
    }

    void build() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x88000000);
        root.setOnClickListener(v -> close());
        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(false);
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(12), px(12), px(12), px(12));
        card.setBackground(round(Color.WHITE, px(18), 0, 0));
        card.setClickable(true);
        sc.addView(card, new FrameLayout.LayoutParams(-1, -2));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        lp.setMargins(px(12), px(56), px(12), px(12));
        root.addView(sc, lp);
        setContentView(root);

        // Kopf: To-Do / Termin + Schließen
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        segTd = seg("✓ To-Do"); segEv = seg("📅 Termin");
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1); sl.setMarginEnd(px(6));
        top.addView(segTd, sl);
        top.addView(segEv, new LinearLayout.LayoutParams(0, -2, 1));
        TextView x = tv("×", 18, Color.WHITE, true);
        x.setGravity(Gravity.CENTER);
        x.setBackground(round(TEAL, px(99), 0, 0));
        x.setContentDescription("Schließen");
        x.setOnClickListener(v -> close());
        LinearLayout.LayoutParams xl = new LinearLayout.LayoutParams(px(32), px(32)); xl.setMarginStart(px(8));
        top.addView(x, xl);
        card.addView(top);
        segTd.setOnClickListener(v -> { st.ev = false; paint(); });
        segEv.setOnClickListener(v -> { st.ev = true; paint(); });

        what = new EditText(this);
        what.setHint("Was?");
        what.setText(st.text);
        what.setTextSize(15);
        what.setTextColor(DARK);
        what.setHintTextColor(0xFF8A919A);
        what.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        what.setBackground(round(GREY, px(10), 0, 0));
        what.setPadding(px(11), px(10), px(11), px(10));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2); wl.topMargin = px(10);
        card.addView(what, wl);

        whoRow = new LinearLayout(this);
        whoRow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(whoRow);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2); hl.topMargin = px(10);
        card.addView(hs, hl);

        pills = new Flow(this, px(6));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, -2); pl.topMargin = px(10);
        card.addView(pills, pl);

        phPanel = new LinearLayout(this);
        phPanel.setOrientation(LinearLayout.VERTICAL);
        LinearLayout btns = new LinearLayout(this);
        TextView cam = pill("📷 Kamera", TEAL, Color.WHITE), gal = pill("🖼️ Galerie", TEAL, Color.WHITE);
        cam.setGravity(Gravity.CENTER); gal.setGravity(Gravity.CENTER);
        cam.setPadding(px(8), px(9), px(8), px(9)); gal.setPadding(px(8), px(9), px(8), px(9));
        cam.setOnClickListener(v -> camera()); gal.setOnClickListener(v -> gallery());
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, -2, 1); bl.setMarginEnd(px(6));
        btns.addView(cam, bl); btns.addView(gal, new LinearLayout.LayoutParams(0, -2, 1));
        phPanel.addView(btns);
        phThumbs = new LinearLayout(this);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2); tl.topMargin = px(8);
        phPanel.addView(phThumbs, tl);
        LinearLayout.LayoutParams ppl = new LinearLayout.LayoutParams(-1, -2); ppl.topMargin = px(8);
        card.addView(phPanel, ppl);

        note = new EditText(this);
        note.setHint("Notiz");
        note.setText(st.note);
        note.setTextSize(14);
        note.setTextColor(DARK);
        note.setHintTextColor(0xFF8A919A);
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        note.setMinLines(2);
        note.setGravity(Gravity.TOP);
        note.setBackground(round(GREY, px(10), 0, 0));
        note.setPadding(px(11), px(9), px(11), px(9));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2); nl.topMargin = px(8);
        card.addView(note, nl);

        err = tv("", 13, 0xFFC62828, false);
        err.setVisibility(View.GONE);
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2); el.topMargin = px(8);
        card.addView(err, el);

        save = tv("Speichern", 15, Color.WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setPadding(0, px(11), 0, px(11));
        save.setBackground(round(TEAL, px(12), 0, 0));
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams svl = new LinearLayout.LayoutParams(-1, -2); svl.topMargin = px(10);
        card.addView(save, svl);

        paint();
        try {
            android.content.SharedPreferences pp = getSharedPreferences(TodoWidget.PREF, Context.MODE_PRIVATE);
            String cr = pp.getString("qa_crash", null), lg = pp.getString("qa_log", null);
            if (cr != null || lg != null) { fail((cr != null ? "Letzter Fehler: " + cr : "") + (lg != null ? "\nLetzter Ablauf: " + lg : "")); pp.edit().remove("qa_crash").remove("qa_log").commit(); }
        } catch (Exception ignored) {}
        if (st.text.isEmpty()) { what.requestFocus(); h.postDelayed(() -> { InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE); if (im != null) im.showSoftInput(what, 0); }, 250); }
    }

    TextView seg(String s) {
        TextView t = tv(s, 14, DARK, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(8), 0, px(8));
        return t;
    }

    /** Alles neu zeichnen, was sich durch Antippen ändert. */
    void paint() {
        keep();
        segTd.setBackground(round(st.ev ? Color.WHITE : 0xFFE3F5F4, px(10), st.ev ? 0xFFE1E5EA : TEAL, px(1.5f)));
        segEv.setBackground(round(st.ev ? 0xFFE3F5F4 : Color.WHITE, px(10), st.ev ? TEAL : 0xFFE1E5EA, px(1.5f)));
        save.setText(busy ? "Speichert …" : st.ev ? "Termin speichern" : "To-Do speichern");

        whoRow.removeAllViews();
        List<String> ids = new ArrayList<>();
        if (mem != null) for (int k = 0; k < mem.length(); k++) {
            JSONObject m = mem.optJSONObject(k); if (m == null) continue;
            final String id = m.optString("id"); ids.add(id);
            int col = CalData.col(m.optString("c"));
            boolean on = st.who.contains(id);
            FrameLayout ring = new FrameLayout(this);
            ring.setPadding(px(2), px(2), px(2), px(2));
            ring.setBackground(round(Color.WHITE, px(99), on ? col : Color.TRANSPARENT, px(2.5f)));
            TextView a = tv(initial(m.optString("n")), 13, Color.WHITE, true);
            a.setGravity(Gravity.CENTER);
            a.setBackground(round(on ? col : CalData.pastel(col, .45f), px(99), 0, 0));
            ring.addView(a, new FrameLayout.LayoutParams(px(30), px(30)));
            ring.setContentDescription(m.optString("n") + (on ? ", ausgewählt" : ""));
            ring.setOnClickListener(v -> { if (st.who.contains(id)) st.who.remove(id); else st.who.add(id); paint(); });
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-2, -2); rl.setMarginEnd(px(6));
            whoRow.addView(ring, rl);
        }
        if (ids.size() >= 2) {
            final List<String> two = ids.subList(0, 2);
            boolean both = st.who.size() == 2 && st.who.containsAll(two);
            TextView bt = pill("Beide", both ? DARK : PILL, both ? Color.WHITE : DARK);
            bt.setOnClickListener(v -> { st.who.clear(); if (!both) st.who.addAll(two); paint(); });
            whoRow.addView(bt);
        }

        pills.removeAllViews();
        TextView dt = pill(dayText(st.date), DARK, Color.WHITE);
        dt.setTypeface(Typeface.DEFAULT_BOLD);
        dt.setOnClickListener(v -> pickDate());
        pills.addView(dt);
        TextView tm = pill(st.time.isEmpty() ? "🕒 Uhrzeit" : "🕒 " + st.time, st.time.isEmpty() ? PILL : 0xFFE3F5F4, DARK);
        tm.setOnClickListener(v -> pickTime());
        pills.addView(tm);
        String pf = st.ph.isEmpty() ? "＋ Foto" : "📷 " + st.ph.size() + (st.ph.size() == 1 ? " Foto" : " Fotos");
        TextView fo = pill(pf, st.phOpen ? TEAL : PILL, st.phOpen ? Color.WHITE : DARK);
        fo.setOnClickListener(v -> { st.phOpen = !st.phOpen; paint(); });
        pills.addView(fo);
        TextView no = pill(st.noteOpen ? "📝 Notiz" : "＋ Notiz", st.noteOpen ? TEAL : PILL, st.noteOpen ? Color.WHITE : DARK);
        no.setOnClickListener(v -> { st.noteOpen = !st.noteOpen; paint(); if (st.noteOpen) note.requestFocus(); });
        pills.addView(no);

        phPanel.setVisibility(st.phOpen ? View.VISIBLE : View.GONE);
        note.setVisibility(st.noteOpen || !st.note.isEmpty() ? View.VISIBLE : View.GONE);
        phThumbs.removeAllViews();
        for (int k = 0; k < st.ph.size(); k++) {
            final int ix = k;
            FrameLayout f = new FrameLayout(this);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try { byte[] by = Base64.decode(st.ph.get(k).substring(st.ph.get(k).indexOf(',') + 1), Base64.DEFAULT); iv.setImageBitmap(BitmapFactory.decodeByteArray(by, 0, by.length)); } catch (Exception ignored) {}
            iv.setClipToOutline(true);
            iv.setBackground(round(GREY, px(8), 0, 0));
            f.addView(iv, new FrameLayout.LayoutParams(px(56), px(56)));
            TextView del = tv("×", 12, Color.WHITE, true);
            del.setGravity(Gravity.CENTER);
            del.setBackground(round(0xCC22252B, px(99), 0, 0));
            del.setContentDescription("Foto entfernen");
            del.setOnClickListener(v -> { st.ph.remove(ix); paint(); });
            f.addView(del, new FrameLayout.LayoutParams(px(20), px(20), Gravity.TOP | Gravity.END));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-2, -2); fl.setMarginEnd(px(6));
            phThumbs.addView(f, fl);
        }
        phThumbs.setVisibility(st.ph.isEmpty() ? View.GONE : View.VISIBLE);
    }

    static String initial(String n) { n = n == null ? "" : n.trim(); return n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase(Locale.GERMANY); }

    static String dayText(String iso) {
        if (iso.equals(CalData.today())) return "Heute";
        Calendar t = Calendar.getInstance(); t.add(Calendar.DAY_OF_MONTH, 1);
        if (iso.equals(CalData.iso(t))) return "Morgen";
        return new SimpleDateFormat("EE dd.MM.", Locale.GERMANY).format(CalData.cal(iso).getTime()).replaceFirst("^(\\p{L}+)\\.", "$1");
    }

    void pickDate() {
        Calendar k = CalData.cal(st.date);
        new DatePickerDialog(this, (v, y, m, d) -> { Calendar n = Calendar.getInstance(); n.set(y, m, d, 12, 0); st.date = CalData.iso(n); paint(); },
                k.get(Calendar.YEAR), k.get(Calendar.MONTH), k.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** Dasselbe Uhrzeit-Fenster wie in der App: Ziffern antippen, :15/:30/:45/:00, ±1 Std., „Keine Zeit“. */
    final char[] tpd = new char[4]; int tpPos; TextView[] tpSl = new TextView[4];

    void pickTime() {
        String v = st.time;
        if (!v.matches("\\d\\d:\\d\\d")) { Calendar n = Calendar.getInstance(); v = String.format(Locale.GERMANY, "%02d:00", (n.get(Calendar.HOUR_OF_DAY) + 1) % 24); }
        String dd = v.replace(":", "");
        for (int k = 0; k < 4; k++) tpd[k] = dd.charAt(k);
        tpPos = 0;
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(18), px(18), px(18), px(18));
        box.setBackground(round(0xFFF4F5F6, px(24), 0, 0));
        TextView hd = tv("Uhrzeit", 15, 0xFF5D636B, true);
        box.addView(hd);
        LinearLayout disp = new LinearLayout(this);
        disp.setGravity(Gravity.CENTER);
        for (int k = 0; k < 4; k++) {
            if (k == 2) { TextView c = tv(":", 34, 0xFF1F2328, true); c.setPadding(px(4), 0, px(4), 0); disp.addView(c); }
            final int ix = k;
            TextView sl = tv("", 34, 0xFF1F2328, false);
            sl.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            sl.setGravity(Gravity.CENTER);
            sl.setOnClickListener(x -> { tpPos = ix; tpPaint(); });
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(px(52), px(64)); ll.setMargins(px(3), 0, px(3), 0);
            disp.addView(sl, ll);
            tpSl[k] = sl;
        }
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2); dl.setMargins(0, px(8), 0, px(14));
        box.addView(disp, dl);
        String[][] rows = {{"1", "2", "3", "15"}, {"4", "5", "6", "30"}, {"7", "8", "9", "45"}, {"−1h", "0", "+1h", "00"}};
        for (String[] r : rows) {
            LinearLayout row = new LinearLayout(this);
            for (int c = 0; c < 4; c++) {
                final String k = r[c];
                boolean min = c == 3, hr = k.endsWith("h");
                TextView b = tv(k, hr ? 19 : 22, min ? 0xFFA3ACB6 : 0xFF1F2328, false);
                b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                b.setGravity(Gravity.CENTER);
                b.setBackground(round(min ? 0xFF1F2328 : hr ? 0xFFE1E3E6 : 0xFFECEEF0, px(14), 0, 0));
                b.setOnClickListener(x -> {
                    if (min) { tpd[2] = k.charAt(0); tpd[3] = k.charAt(1); tpPos = 0; }
                    else if (hr) { int h0 = ((tpd[0] - '0') * 10 + (tpd[1] - '0') + (k.startsWith("+") ? 1 : -1) + 24) % 24; String s2 = String.format(Locale.GERMANY, "%02d", h0); tpd[0] = s2.charAt(0); tpd[1] = s2.charAt(1); }
                    else tpDigit(k.charAt(0));
                    tpPaint();
                });
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, px(56), 1); bl.setMargins(px(4), px(4), px(4), px(4));
                row.addView(b, bl);
            }
            box.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView clr = tv("Keine Zeit", 15, 0xFF1F2328, true), cancel = tv("Abbrechen", 15, 0xFF1F2328, true), ok = tv("OK", 15, Color.WHITE, true);
        for (TextView b : new TextView[]{clr, cancel, ok}) { b.setGravity(Gravity.CENTER); b.setPadding(px(16), px(11), px(16), px(11)); }
        clr.setBackground(round(0xFFECEEF0, px(12), 0, 0));
        cancel.setBackground(round(0xFFECEEF0, px(12), 0, 0));
        ok.setBackground(round(0xFF5D6670, px(12), 0, 0));
        foot.addView(clr);
        foot.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.setMarginEnd(px(8));
        foot.addView(cancel, cl);
        foot.addView(ok);
        LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(-1, -2); fl.topMargin = px(12);
        box.addView(foot, fl);
        clr.setOnClickListener(x -> { st.time = ""; dlg.dismiss(); paint(); });
        cancel.setOnClickListener(x -> dlg.dismiss());
        ok.setOnClickListener(x -> { st.time = "" + tpd[0] + tpd[1] + ":" + tpd[2] + tpd[3]; dlg.dismiss(); paint(); });
        dlg.setContentView(box);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            dlg.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - px(32), px(360)), ViewGroup.LayoutParams.WRAP_CONTENT);
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        }
        InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (im != null && what != null) im.hideSoftInputFromWindow(what.getWindowToken(), 0);
        tpPaint();
        dlg.show();
        if (dlg.getWindow() != null) dlg.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - px(32), px(360)), ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    void tpDigit(char n) {
        int v = n - '0';
        if (tpPos == 0) { if (v > 2) { tpd[0] = '0'; tpd[1] = n; tpPos = 2; } else { tpd[0] = n; if (v == 2 && tpd[1] > '3') tpd[1] = '3'; tpPos = 1; } }
        else if (tpPos == 1) { if (tpd[0] == '2' && v > 3) return; tpd[1] = n; tpPos = 2; }
        else if (tpPos == 2) { if (v > 5) { tpd[2] = '0'; tpd[3] = n; tpPos = 0; } else { tpd[2] = n; tpPos = 3; } }
        else { tpd[3] = n; tpPos = 0; }
    }

    void tpPaint() {
        for (int k = 0; k < 4; k++) {
            tpSl[k].setText(String.valueOf(tpd[k]));
            tpSl[k].setBackground(round(Color.WHITE, px(14), tpPos == k ? 0xFF5D6670 : 0xFFECEEF0, px(tpPos == k ? 2 : 1)));
        }
    }

    Uri camUri;
    void camera() {
        if (st.ph.size() >= MAXPH) { fail("Höchstens 4 Fotos – erst eins mit × entfernen."); return; }
        try {
            File dir = new File(getCacheDir(), "cam"); dir.mkdirs();
            File f = new File(dir, "schnell.jpg");
            camUri = androidx.core.content.FileProvider.getUriForFile(this, "de.lehner.familienapp.files", f);
            Intent i = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
            i.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, camUri);
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(ClipData.newRawUri("", camUri));
            keep();
            startActivityForResult(i, REQ_CAM);
        } catch (Exception e) { fail("Kamera ließ sich nicht öffnen."); }
    }

    void gallery() {
        if (st.ph.size() >= MAXPH) { fail("Höchstens 4 Fotos – erst eins mit × entfernen."); return; }
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            keep();
            startActivityForResult(Intent.createChooser(i, "Foto wählen"), REQ_GAL);
        } catch (Exception e) { fail("Galerie ließ sich nicht öffnen."); }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || st == null) return;
        List<Uri> us = new ArrayList<>();
        if (req == REQ_CAM) us.add(Uri.fromFile(new File(new File(getCacheDir(), "cam"), "schnell.jpg")));
        else if (data != null) {
            if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) us.add(data.getClipData().getItemAt(k).getUri());
            else if (data.getData() != null) us.add(data.getData());
        }
        final List<Uri> todo = us;
        new Thread(() -> {
            List<String> out = new ArrayList<>();
            for (Uri u : todo) { String s = shrink(u); if (s != null) out.add(s); }
            h.post(() -> {
                for (String s : out) if (st.ph.size() < MAXPH) st.ph.add(s);
                if (out.isEmpty()) fail("Foto konnte nicht gelesen werden.");
                st.phOpen = true;
                paint();
            });
        }).start();
    }

    /** Foto verkleinern (längste Seite 1000 px, richtig gedreht) und als data:-Bild zurückgeben. */
    String shrink(Uri u) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(in, null, o); }
            int max = Math.max(o.outWidth, o.outHeight), smp = 1;
            while (max / (smp * 2) >= 1000) smp *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options(); o2.inSampleSize = smp;
            Bitmap b;
            try (InputStream in = getContentResolver().openInputStream(u)) { b = BitmapFactory.decodeStream(in, null, o2); }
            if (b == null) return null;
            int rot = 0;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                int ori = new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
                rot = ori == 6 ? 90 : ori == 3 ? 180 : ori == 8 ? 270 : 0;
            } catch (Exception ignored) {}
            float sc = Math.min(1f, 1000f / Math.max(b.getWidth(), b.getHeight()));
            Matrix m = new Matrix(); m.postScale(sc, sc); if (rot != 0) m.postRotate(rot);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            r.compress(Bitmap.CompressFormat.JPEG, 72, bo);
            return "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return null; }
    }

    void fail(String s) { err.setText(s); err.setVisibility(View.VISIBLE); }

    void close() { st = null; finish(); }

    static String newId() { return "x" + Long.toString(System.currentTimeMillis(), 36) + Long.toString((long) (Math.random() * 60466176L), 36); }

    void log(String x) {
        try { android.content.SharedPreferences pp = getApplicationContext().getSharedPreferences(TodoWidget.PREF, Context.MODE_PRIVATE);
            String o = pp.getString("qa_log", ""); pp.edit().putString("qa_log", (o.length() > 300 ? o.substring(o.length() - 300) : o) + x + " › ").commit(); } catch (Exception ignored) {}
    }

    void save() {
        log("Tippen");
        if (busy) return;
        keep();
        err.setVisibility(View.GONE);
        final String title = st.text.trim();
        if (title.isEmpty()) { fail("Bitte oben eintragen, was es ist."); what.requestFocus(); return; }
        if (code.isEmpty()) { fail("Bitte die Familien-APP einmal öffnen, dann klappt das Speichern von hier."); return; }
        final boolean ev = st.ev;
        final String date = st.date, time = st.time, nt = st.note.trim();
        final List<String> who = new ArrayList<>(st.who), ph = new ArrayList<>(st.ph);
        // Fotos zusammen unter dem Firestore-Limit halten
        long tot = 0; List<String> keepPh = new ArrayList<>();
        for (String p : ph) { if (tot + p.length() > 850000) break; tot += p.length(); keepPh.add(p); }
        final String id = newId();
        JSONObject o = new JSONObject();
        try {
            JSONArray w = new JSONArray(); for (String s : who) w.put(s);
            JSONArray pa = new JSONArray(); for (String s : keepPh) pa.put(s);
            long now = System.currentTimeMillis();
            if (ev) {
                o.put("title", title).put("date", date).put("endDate", "").put("time", time).put("end", "").put("place", "").put("note", nt).put("cat", "").put("members", w);
                if (pa.length() > 0) o.put("pages", pa);
            } else {
                o.put("list", "wd" + (CalData.cal(date).get(Calendar.DAY_OF_WEEK) - 1)).put("due", date).put("text", title).put("time", time).put("who", "").put("whos", w)
                        .put("doneOn", "").put("weekly", false).put("order", -1);
                if (!nt.isEmpty()) o.put("note", nt);
                if (pa.length() > 0) o.put("photos", pa);
            }
            o.put("_v", 1).put("t", now);
        } catch (Exception e) { fail("Konnte nicht vorbereitet werden."); return; }
        busy = true; paint();
        final Context ac = getApplicationContext();
        // Sicherheitsnetz: auch für die App merken – sie legt es beim nächsten Öffnen an, falls es noch fehlt
        try { TodoWidget.addAct(ac, new JSONObject().put("op", "new").put("c", ev ? "events" : "todos").put("id", id).put("o", o)); log("gemerkt"); } catch (Throwable e) { log("merken-Fehler " + e); }
        try { log("Widget " + local(ac, ev, id, title, date, time, who, true)); } catch (Throwable e) { log("Widget-Fehler " + e); }
        new Thread(() -> {
            boolean ok0 = false;
            try { ok0 = FamSync.create(ac, code, ev ? "events" : "todos", id, o); } catch (Throwable e) { FamSync.lastErr = String.valueOf(e); }
            final boolean ok = ok0;
            final String why = FamSync.lastErr;
            log(ok ? "gespeichert" : "Fehler " + why);
            if (ok) { try { TodoWidget.retryNew(ac, code); } catch (Throwable ignored) {} getApplicationContext().getSharedPreferences(TodoWidget.PREF, Context.MODE_PRIVATE).edit().remove("qa_log").commit(); }
            h.post(() -> {
                busy = false;
                if (ok) Toast.makeText(ac, (ev ? "Termin" : "To-Do") + " angelegt für " + dayText(date), Toast.LENGTH_SHORT).show();
                else Toast.makeText(ac, (ev ? "Termin" : "To-Do") + " gemerkt – wird übertragen, sobald es klappt (" + why + ")", Toast.LENGTH_LONG).show();
                close();
            });
        }).start();
    }

    /** Sofort im eigenen Widget zeigen, bis die App die Daten neu schickt. */
    static void local(Context c, boolean ev, String id, String title, String date, String time, List<String> who) { local(c, ev, id, title, date, time, who, true); }

    static boolean local(Context c, boolean ev, String id, String title, String date, String time, List<String> who, boolean refresh) {
        try {
            JSONObject d = TodoWidget.data(c);
            JSONArray mem = d == null ? null : d.optJSONArray("mem");
            JSONArray w = new JSONArray(), o = new JSONArray();
            int first = 0xFF14A3A0;
            if (mem != null) for (int k = 0; k < mem.length(); k++) {
                JSONObject m = mem.optJSONObject(k);
                if (m != null && who.contains(m.optString("id"))) { w.put(new JSONObject().put("n", m.optString("n")).put("c", m.optString("c"))); o.put(m.optString("id")); if (w.length() == 1) first = CalData.col(m.optString("c")); }
            }
            if (title == null || title.trim().isEmpty() || date == null || date.isEmpty()) return false;
            if (!ev && d != null && d.optJSONObject("days") != null) {
                JSONObject days = d.optJSONObject("days");
                if (has(days, id, false) || !days.has(date)) return false;
                JSONArray a = days.optJSONArray(date);
                if (a == null) return false;
                for (int k = 0; k < a.length(); k++) { JSONObject x = a.optJSONObject(k); if (x != null && title.trim().equalsIgnoreCase(x.optString("f").trim())) return false; }
                String[] sh = shortOf(title);
                a.put(new JSONObject().put("i", id).put("x", sh[0]).put("f", title).put("det", sh[1]).put("k", sh[2]).put("o", o).put("p", new JSONArray())
                        .put("t", time).put("d", 0).put("w", w).put("r", 1));
                TodoWidget.saveData(c, d);
            }
            if (ev) synchronized (CalData.class) {
                // frisch laden und sofort schreiben (gleiche Sperre wie die App), damit nichts Älteres darüber geschrieben wird
                JSONObject cd = CalData.load(c);
                if (cd != null) {
                    if (cd.optJSONObject("days") == null) cd.put("days", new JSONObject());
                    JSONObject days = cd.optJSONObject("days");
                    if (has(days, id, true)) return false;
                    JSONArray a = days.optJSONArray(date); if (a == null) { a = new JSONArray(); days.put(date, a); }
                    a.put(new JSONObject().put("x", title).put("t", time).put("e", "").put("c", String.format("#%06X", first & 0xFFFFFF)).put("ad", time.isEmpty() ? 1 : 0)
                            .put("s", "").put("z", "").put("w", w).put("i", id).put("dn", 0).put("m", 0).put("td", 0).put("p", ""));
                    c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE).edit().putString("cal", cd.toString()).commit();
                }
            }
            if (refresh) new Handler(Looper.getMainLooper()).post(() -> CalData.refreshEverything(c));
            return true;
        } catch (Exception ignored) { return false; }
    }

    /** Wie wgShort() in der App: kurze Anzeige (Nachname), Details, Art (in/out/mob/bin) – damit auch frisch im Widget angelegte Einträge gleich mit Tür-Symbol erscheinen. */
    static String[] shortOf(String t) {
        String x = t == null ? "" : t.trim();
        x = x.replaceFirst("^(\\d{1,2}:\\d\\d)\\s*(?:[–-]\\s*\\d{1,2}:\\d\\d)?\\s*", "");
        String key = "";
        if (x.startsWith("🔑")) { key = "🔑 "; x = x.replaceFirst("^🔑\\s*", ""); }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(Bringen|Abholen|Holen)\\s*:\\s*([^·]+?)\\s*(?:·\\s*([\\s\\S]*))?$", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(x);
        if (m.find()) return new String[]{key + lastName(m.group(2)), m.group(3) == null ? "" : m.group(3).trim(), m.group(1).toLowerCase(java.util.Locale.GERMANY).startsWith("bring") ? "in" : "out"};
        m = java.util.regex.Pattern.compile("^Mobile Versorgung\\s*(morgens|abends|mittags)?\\s*:\\s*([^·]+?)\\s*(?:·\\s*([\\s\\S]*))?$", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(x);
        if (m.find()) return new String[]{key + lastName(m.group(2)) + (m.group(1) != null ? " " + m.group(1).toLowerCase(java.util.Locale.GERMANY) : ""), "Mobile Versorgung" + (m.group(3) != null ? " · " + m.group(3).trim() : ""), "mob"};
        m = java.util.regex.Pattern.compile("^Mülltonne rausstellen\\s*:\\s*(.+)$", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(x);
        if (m.find()) return new String[]{m.group(1).replaceAll("\\s*\\+\\s*", " + ") + " raus", "", "bin"};
        int i = x.indexOf(" · ");
        if (i > 0 && i < 40) return new String[]{key + x.substring(0, i), x.substring(i + 3), ""};
        return new String[]{key + x, "", ""};
    }

    static String lastName(String n) {
        String s = String.valueOf(n == null ? "" : n).replaceAll("\\([^)]*\\)", "");
        java.util.List<String[]> P = new java.util.ArrayList<>();
        for (String p : s.split("\\s*(?:\\+|&|,|\\bund\\b)\\s*")) { String[] w = p.trim().isEmpty() ? new String[0] : p.trim().split("\\s+"); if (w.length > 0) P.add(w); }
        if (P.isEmpty()) return s.trim();
        boolean allMulti = P.size() > 1; for (String[] w : P) if (w.length < 2) allMulti = false;
        if (allMulti) { StringBuilder b = new StringBuilder(); for (String[] w : P) { if (b.length() > 0) b.append(" + "); b.append(w[w.length - 1]); } return b.toString(); }
        String[] w = P.get(P.size() - 1); return w[w.length - 1];
    }

    /** Gibt es den Eintrag schon (auch als Termin-Ableger ev_<id>_…)? */
    static boolean has(JSONObject days, String id, boolean ev) {
        java.util.Iterator<String> ks = days.keys();
        while (ks.hasNext()) {
            JSONArray a = days.optJSONArray(ks.next());
            if (a == null) continue;
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.optJSONObject(k); if (o == null) continue;
                String i = o.optString("i");
                if (i.equals(id) || i.startsWith("ev_" + id + "_") || i.startsWith("td_" + id)) return true;
            }
        }
        return false;
    }

    /** Einfaches Zeilen-Umbrechen für die Pillen, damit nichts abgeschnitten wird. */
    static class Flow extends ViewGroup {
        final int gap;
        Flow(Context c, int gap) { super(c); this.gap = gap; }
        @Override protected void onMeasure(int ws, int hs) {
            int W = MeasureSpec.getSize(ws), x = 0, y = 0, rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                v.measure(MeasureSpec.makeMeasureSpec(W, MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED);
                if (x > 0 && x + v.getMeasuredWidth() > W) { x = 0; y += rowH + gap; rowH = 0; }
                x += v.getMeasuredWidth() + gap; rowH = Math.max(rowH, v.getMeasuredHeight());
            }
            setMeasuredDimension(W, y + rowH);
        }
        @Override protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int W = r - l, x = 0, y = 0, rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View v = getChildAt(i);
                if (v.getVisibility() == GONE) continue;
                if (x > 0 && x + v.getMeasuredWidth() > W) { x = 0; y += rowH + gap; rowH = 0; }
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
                x += v.getMeasuredWidth() + gap; rowH = Math.max(rowH, v.getMeasuredHeight());
            }
        }
    }
}
