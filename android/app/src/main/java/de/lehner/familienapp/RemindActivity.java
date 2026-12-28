package de.lehner.familienapp;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Vollbild-Erinnerung vor LeVa-Terminen (30 bzw. 5 Minuten vorher).
 * Bleibt stehen, bis „Gesehen“ getippt wird. Vibriert (wie das Handy eingestellt ist);
 * nach 60 Sekunden ohne Bestätigung klingelt zusätzlich der Klingelton in der eingestellten Lautstärke.
 */
public class RemindActivity extends Activity {
    static final long RING_AFTER = 60 * 1000L;
    final Handler h = new Handler(Looper.getMainLooper());
    Vibrator vib; MediaPlayer mp;
    String id = "", t = "", txt = ""; int st = 30;
    final Runnable ring = this::startRing;

    float dp;
    int px(float v) { return Math.round(v * dp); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        show(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); show(i); }

    @Override public void onBackPressed() { /* nur über „Gesehen“ schließen */ }

    @Override protected void onDestroy() { stopAlert(); super.onDestroy(); }

    void show(Intent i) {
        stopAlert();
        id = s(i.getStringExtra("id")); t = s(i.getStringExtra("t")); txt = s(i.getStringExtra("x"));
        st = i.getIntExtra("st", 30);
        build();
        startVibe();
        h.postDelayed(ring, RING_AFTER);
    }

    static String s(String v) { return v == null ? "" : v; }

    /** Text zerlegen: Art (Bringen/Holen/Mobil), Nachname, Details. */
    static String[] parse(String x) {
        x = x.trim().replaceFirst("^🔑\\s*", "").replaceFirst("^\\d{1,2}:\\d\\d\\s*(?:[–-]\\s*\\d{1,2}:\\d\\d)?\\s*", "");
        String k = "", rest = x;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(Bringen|Abholen|Holen|Mobile Versorgung\\s*\\w*)\\s*:\\s*(.*)$", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(x);
        if (m.find()) { String w = m.group(1).toLowerCase(); k = w.startsWith("bring") ? "in" : w.startsWith("mobil") ? "mob" : "out"; rest = m.group(2); }
        String[] parts = rest.split("\\s*·\\s*");
        String name = parts.length > 0 ? parts[0] : rest;
        if (!k.isEmpty()) name = last(name);
        StringBuilder det = new StringBuilder();
        for (int q = 1; q < parts.length; q++) { if (det.length() > 0) det.append("\n"); det.append(parts[q]); }
        return new String[]{k, name, det.toString()};
    }

    static String last(String n) {
        String c = n.replaceAll("\\([^)]*\\)", "").trim();
        String[] ps = c.split("\\s*(?:\\+|&|,|\\bund\\b)\\s*");
        List<String> out = new ArrayList<>();
        boolean multi = ps.length > 1;
        for (String p : ps) { String[] w = p.trim().split("\\s+"); if (w.length < 2) multi = false; }
        if (multi) { for (String p : ps) { String[] w = p.trim().split("\\s+"); out.add(w[w.length - 1]); } return android.text.TextUtils.join(" + ", out); }
        String[] w = ps[ps.length - 1].trim().split("\\s+");
        return w.length == 0 || w[w.length - 1].isEmpty() ? n.trim() : w[w.length - 1];
    }

    static String icon(String d) {
        String l = d.toLowerCase();
        if (l.contains("€")) return "💶";
        if (l.contains("schlüssel")) return "🔑";
        if (l.matches(".*(katze|kater|hund|meer|kaninchen|hase|tier|vogel|wellensittich|hamster|ratte|maus|schildkr|fisch|pferd).*")) return "🐾";
        if (l.contains("futter")) return "🥣";
        if (l.contains("medik") || l.contains("tablette")) return "💊";
        return "•";
    }

    void build() {
        String[] p = parse(txt);
        String k = p[0], name = p[1], det = p[2];
        int red = Color.parseColor(st == 5 ? "#B8321C" : "#E8543A");
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(red);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(px(22), px(46), px(22), px(110));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        col.addView(tv(st == 5 ? "Gleich geht’s los · " + t + " Uhr" : "Erinnerung · in 30 Minuten · " + t + " Uhr", 16, false, 0xE6FFFFFF));

        int houseRes = "in".equals(k) ? R.drawable.w_tag_in : "out".equals(k) ? R.drawable.w_tag_out : 0;
        if (st == 5) {
            TextView ringV = tv("5\nMin", 34, true, Color.WHITE);
            ringV.setLineSpacing(0, .8f);
            GradientDrawable rg = new GradientDrawable(); rg.setShape(GradientDrawable.OVAL); rg.setStroke(px(5), Color.WHITE);
            ringV.setBackground(rg); ringV.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(118), px(118)); lp.topMargin = px(18); lp.bottomMargin = px(12);
            col.addView(ringV, lp);
            LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
            if (houseRes != 0) { ImageView iv = new ImageView(this); iv.setImageResource(houseRes); LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(px(32), px(32)); il.rightMargin = px(10); row.addView(iv, il); }
            row.addView(tv(name, 28, true, Color.WHITE));
            col.addView(row);
        } else {
            FrameLayout circ = new FrameLayout(this);
            GradientDrawable cg = new GradientDrawable(); cg.setShape(GradientDrawable.OVAL); cg.setColor(Color.WHITE);
            circ.setBackground(cg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(118), px(118)); lp.topMargin = px(18); lp.bottomMargin = px(12);
            if (houseRes != 0) { ImageView iv = new ImageView(this); iv.setImageResource(houseRes); circ.addView(iv, new FrameLayout.LayoutParams(px(72), px(72), Gravity.CENTER)); }
            else { TextView e = tv("📅", 50, false, Color.BLACK); e.setGravity(Gravity.CENTER); circ.addView(e, new FrameLayout.LayoutParams(-1, -1)); }
            col.addView(circ, lp);
            col.addView(tv(name, 28, true, Color.WHITE));
        }
        String sub = "in".equals(k) ? "Tier kommt · bringen" : "out".equals(k) ? "Tier geht · abholen" : "mob".equals(k) ? "Mobile Versorgung" : "";
        if (!sub.isEmpty()) col.addView(tv(sub, 15, false, 0xE6FFFFFF));

        if (!det.isEmpty()) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL); card.setGravity(Gravity.CENTER_HORIZONTAL);
            GradientDrawable kg = new GradientDrawable(); kg.setColor(Color.WHITE); kg.setCornerRadius(px(18));
            card.setBackground(kg); card.setPadding(px(10), px(10), px(10), px(6));
            for (String d : det.split("\n")) {
                if (d.trim().isEmpty()) continue;
                TextView chip = tv(icon(d) + "  " + d.trim(), 15, false, Color.parseColor("#8A2A17"));
                GradientDrawable chg = new GradientDrawable(); chg.setColor(Color.parseColor("#FBE4DC")); chg.setCornerRadius(px(12));
                chip.setBackground(chg); chip.setPadding(px(12), px(6), px(12), px(6));
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.bottomMargin = px(5);
                card.addView(chip, cl);
            }
            LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(-1, -2); kl.topMargin = px(18);
            col.addView(card, kl);
        }

        TextView ok = tv("Gesehen", 19, true, red);
        GradientDrawable og = new GradientDrawable(); og.setColor(Color.WHITE); og.setCornerRadius(px(18));
        ok.setBackground(og); ok.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams ol = new FrameLayout.LayoutParams(-1, px(62), Gravity.BOTTOM);
        ol.leftMargin = px(22); ol.rightMargin = px(22); ol.bottomMargin = px(34);
        ok.setOnClickListener(v -> seen());
        root.addView(ok, ol);
        setContentView(root);
        getWindow().setStatusBarColor(red); getWindow().setNavigationBarColor(red);
    }

    TextView tv(String s, float sp, boolean bold, int color) {
        TextView v = new TextView(this);
        v.setText(s); v.setTextSize(sp); v.setTextColor(color); v.setGravity(Gravity.CENTER);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    void startVibe() {
        try {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
            vib = Build.VERSION.SDK_INT >= 31 ? ((android.os.VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator() : (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib != null && vib.hasVibrator()) vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 900, 700}, 0));
        } catch (Exception ignored) {}
    }

    void startRing() {
        try {
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_RINGTONE);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            mp.setDataSource(this, u);
            mp.setLooping(true);
            mp.prepare();
            mp.start();
        } catch (Exception ignored) {}
    }

    void stopAlert() {
        h.removeCallbacks(ring);
        try { if (vib != null) vib.cancel(); } catch (Exception ignored) {}
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception ignored) {}
        mp = null;
    }

    void seen() {
        stopAlert();
        LevaAlarm.ack(this, id, t, st);
        if (st == 5) LevaAlarm.ack(this, id, t, 30);
        try { ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).cancel(("rem:" + id).hashCode()); } catch (Exception ignored) {}
        finish();
    }
}
