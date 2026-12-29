package de.lehner.familienapp;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Einstellung beim Aufziehen bzw. „Einstellungen“ am Widget: Transparenz des Hintergrunds. */
public class WidgetConfigActivity extends Activity {
    int id;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent() != null ? getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0) : 0;
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * dp);
        root.setPadding(pad, pad, pad, Math.round(18 * dp));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE); bg.setCornerRadius(24 * dp);
        root.setBackground(bg);
        TextView t = new TextView(this);
        t.setText("Widget-Hintergrund");
        t.setTextSize(21); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextColor(Color.parseColor("#22252B"));
        root.addView(t);
        TextView sub = new TextView(this);
        sub.setText("Nur der Hintergrund wird durchsichtig.");
        sub.setTextSize(14); sub.setTextColor(Color.parseColor("#6B7280"));
        sub.setPadding(0, Math.round(6 * dp), 0, Math.round(14 * dp));
        root.addView(sub);
        final TextView val = new TextView(this);
        val.setTextSize(16); val.setTypeface(Typeface.DEFAULT_BOLD); val.setTextColor(Color.parseColor("#22252B"));
        root.addView(val);
        SeekBar sb = new SeekBar(this);
        sb.setMax(10);
        int cur = CalData.tr(this, id);
        sb.setProgress(Math.round(cur / 10f));
        val.setText("Transparenz: " + cur + " %");
        sb.setPadding(0, Math.round(14 * dp), 0, Math.round(14 * dp));
        root.addView(sb, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout lbl = new LinearLayout(this);
        TextView l1 = new TextView(this); l1.setText("deckend"); l1.setTextColor(Color.parseColor("#6B7280"));
        TextView l2 = new TextView(this); l2.setText("durchsichtig"); l2.setTextColor(Color.parseColor("#6B7280")); l2.setGravity(Gravity.END);
        lbl.addView(l1, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        lbl.addView(l2, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        root.addView(lbl);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean u) {
                int v = p * 10;
                val.setText("Transparenz: " + v + " %");
                SharedPreferences pr = getSharedPreferences(CalData.PREF, MODE_PRIVATE);
                pr.edit().putInt("tr_" + id, v).commit();
                CalData.refreshEverything(getApplicationContext());
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        boolean isTodo = false;
        try { android.appwidget.AppWidgetProviderInfo inf = AppWidgetManager.getInstance(this).getAppWidgetInfo(id); isTodo = inf != null && inf.provider.getClassName().endsWith("TodoWidget"); } catch (Exception ignored) {}
        if (isTodo) {
            TextView t2 = new TextView(this);
            t2.setText("Schrift");
            t2.setTextSize(21); t2.setTypeface(Typeface.DEFAULT_BOLD); t2.setTextColor(Color.parseColor("#22252B"));
            t2.setPadding(0, Math.round(22 * dp), 0, 0);
            root.addView(t2);
            final TextView val2 = new TextView(this);
            val2.setTextSize(16); val2.setTypeface(Typeface.DEFAULT_BOLD); val2.setTextColor(Color.parseColor("#22252B"));
            val2.setPadding(0, Math.round(10 * dp), 0, 0);
            root.addView(val2);
            SeekBar sb2 = new SeekBar(this);
            sb2.setMax(7);
            int curA = TodoWidget.textAlpha(this, id);
            sb2.setProgress(Math.round((curA - 30) / 10f));
            val2.setText("Deckkraft der Schrift: " + curA + " %");
            sb2.setPadding(0, Math.round(14 * dp), 0, Math.round(14 * dp));
            root.addView(sb2, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout lb2 = new LinearLayout(this);
            TextView m1 = new TextView(this); m1.setText("zart"); m1.setTextColor(Color.parseColor("#6B7280"));
            TextView m2 = new TextView(this); m2.setText("kräftig"); m2.setTextColor(Color.parseColor("#6B7280")); m2.setGravity(Gravity.END);
            lb2.addView(m1, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            lb2.addView(m2, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            root.addView(lb2);
            sb2.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean u) {
                    int v = 30 + p * 10;
                    val2.setText("Deckkraft der Schrift: " + v + " %");
                    getSharedPreferences(CalData.PREF, MODE_PRIVATE).edit().putInt("ta_" + id, v).commit();
                    TodoWidget.refreshAll(getApplicationContext());
                }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            android.widget.CheckBox bold = new android.widget.CheckBox(this);
            bold.setText("To-Dos fett schreiben");
            bold.setTextSize(16); bold.setTextColor(Color.parseColor("#22252B"));
            bold.setChecked(TodoWidget.textBold(this, id));
            bold.setPadding(Math.round(6 * dp), Math.round(10 * dp), 0, Math.round(10 * dp));
            bold.setOnCheckedChangeListener((cb, on) -> { getSharedPreferences(CalData.PREF, MODE_PRIVATE).edit().putBoolean("tb_" + id, on).commit(); TodoWidget.refreshAll(getApplicationContext()); });
            root.addView(bold);
            {
                TextView t5 = new TextView(this);
                t5.setText("Größe");
                t5.setTextSize(21); t5.setTypeface(Typeface.DEFAULT_BOLD); t5.setTextColor(Color.parseColor("#22252B"));
                t5.setPadding(0, Math.round(18 * dp), 0, Math.round(4 * dp));
                root.addView(t5);
                final android.content.SharedPreferences gp = getSharedPreferences(CalData.PREF, MODE_PRIVATE);
                // Schrift 80–160 %, Abhak-Kästchen 80–200 %, Zeilenabstand 0–12 dp
                String[] sl = {"Schrift", "Abhak-Kästchen", "Zeilenabstand"};
                String[] key = {"fs_", "cb_", "lg_"};
                int[] lo = {80, 80, 0}, hi = {160, 200, 12};
                int[] curG = {gp.getInt("fs_" + id, Math.round(100 * TodoWidget.scale(this, id))), gp.getInt("cb_" + id, 100), gp.getInt("lg_" + id, 0)};
                for (int k = 0; k < 3; k++) {
                    final int kk = k;
                    final TextView lb = new TextView(this);
                    lb.setTextSize(15); lb.setTypeface(Typeface.DEFAULT_BOLD); lb.setTextColor(Color.parseColor("#5B636C"));
                    lb.setPadding(Math.round(6 * dp), Math.round(12 * dp), 0, 0);
                    final android.widget.SeekBar gsb = new android.widget.SeekBar(this);
                    gsb.setMax(hi[k] - lo[k]);
                    gsb.setProgress(Math.max(0, Math.min(hi[k] - lo[k], curG[k] - lo[k])));
                    final Runnable lab = () -> { int v = gsb.getProgress() + lo[kk]; lb.setText(sl[kk] + "   " + (kk == 2 ? (v <= 2 ? "eng" : v >= 9 ? "weit" : "mittel") + " (" + v + ")" : v + " %")); };
                    lab.run();
                    gsb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                        public void onProgressChanged(android.widget.SeekBar b, int pr, boolean u) { lab.run(); }
                        public void onStartTrackingTouch(android.widget.SeekBar b) {}
                        public void onStopTrackingTouch(android.widget.SeekBar b) { gp.edit().putInt(key[kk] + id, b.getProgress() + lo[kk]).putBoolean("dyn_" + id, false).commit(); TodoWidget.refreshAll(getApplicationContext()); }
                    });
                    root.addView(lb);
                    root.addView(gsb);
                }
                android.widget.CheckBox tap = new android.widget.CheckBox(this);
                tap.setText("Große Tippfläche zum Abhaken (auch knapp daneben tippen hakt ab)");
                tap.setTextSize(16); tap.setTextColor(Color.parseColor("#22252B"));
                tap.setChecked(gp.getBoolean("tap_" + id, false));
                tap.setPadding(Math.round(6 * dp), Math.round(12 * dp), 0, Math.round(10 * dp));
                tap.setOnCheckedChangeListener((cb, on) -> { gp.edit().putBoolean("tap_" + id, on).commit(); TodoWidget.refreshAll(getApplicationContext()); });
                root.addView(tap);
            }
            org.json.JSONArray mem = TodoWidget.members(this);
            {
                TextView t3 = new TextView(this);
                t3.setText("Reihenfolge im Widget");
                t3.setTextSize(21); t3.setTypeface(Typeface.DEFAULT_BOLD); t3.setTextColor(Color.parseColor("#22252B"));
                t3.setPadding(0, Math.round(18 * dp), 0, Math.round(2 * dp));
                root.addView(t3);
                TextView t4 = new TextView(this);
                t4.setText("Mit den Pfeilen nach oben oder unten schieben. Was oben steht, kommt im Widget zuerst.");
                t4.setTextSize(14); t4.setTextColor(Color.parseColor("#5B6472"));
                t4.setPadding(0, 0, 0, Math.round(8 * dp));
                root.addView(t4);
                final java.util.Map<String, String> names = new java.util.HashMap<>();
                final java.util.Map<String, Integer> cols = new java.util.HashMap<>();
                if (mem != null) for (int k = 0; k < mem.length(); k++) { org.json.JSONObject m = mem.optJSONObject(k); if (m == null) continue; names.put(m.optString("id"), "To-Dos von " + m.optString("n")); cols.put(m.optString("id"), CalData.col(m.optString("c"))); }
                names.put("_both", "Gemeinsame To-Dos"); cols.put("_both", Color.parseColor("#8A93A0"));
                names.put("_ev", "Termine & Geburtstage"); cols.put("_ev", Color.parseColor("#22252B"));
                final LinearLayout box = new LinearLayout(this);
                box.setOrientation(LinearLayout.VERTICAL);
                root.addView(box);
                final Runnable[] draw = new Runnable[1];
                draw[0] = () -> {
                    box.removeAllViews();
                    final java.util.List<String> ord = TodoWidget.groupOrder(getApplicationContext());
                    for (int k = 0; k < ord.size(); k++) {
                        final int pos = k;
                        LinearLayout row = new LinearLayout(this);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setPadding(Math.round(12 * dp), Math.round(4 * dp), Math.round(6 * dp), Math.round(4 * dp));
                        GradientDrawable rb = new GradientDrawable(); rb.setColor(Color.parseColor("#F1F3F6")); rb.setCornerRadius(12 * dp);
                        row.setBackground(rb);
                        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                        rlp.bottomMargin = Math.round(6 * dp);
                        TextView dot = new TextView(this);
                        GradientDrawable dd = new GradientDrawable(); dd.setShape(GradientDrawable.OVAL); dd.setColor(cols.containsKey(ord.get(k)) ? cols.get(ord.get(k)) : Color.GRAY);
                        dot.setBackground(dd);
                        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Math.round(12 * dp), Math.round(12 * dp)); dlp.rightMargin = Math.round(10 * dp);
                        row.addView(dot, dlp);
                        TextView nmv = new TextView(this);
                        nmv.setText((k + 1) + ".  " + (names.containsKey(ord.get(k)) ? names.get(ord.get(k)) : ord.get(k)));
                        nmv.setTextSize(16); nmv.setTextColor(Color.parseColor("#22252B"));
                        row.addView(nmv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
                        for (int q = 0; q < 2; q++) {
                            final int dir = q == 0 ? -1 : 1;
                            TextView ab = new TextView(this);
                            ab.setText(q == 0 ? "▲" : "▼");
                            ab.setTextSize(18); ab.setGravity(Gravity.CENTER);
                            boolean en = (pos + dir) >= 0 && (pos + dir) < ord.size();
                            ab.setTextColor(Color.parseColor(en ? "#22252B" : "#C3C7CD"));
                            GradientDrawable abg = new GradientDrawable(); abg.setColor(Color.WHITE); abg.setCornerRadius(10 * dp);
                            ab.setBackground(abg);
                            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Math.round(44 * dp), Math.round(40 * dp)); blp.leftMargin = Math.round(6 * dp);
                            if (en) ab.setOnClickListener(v -> {
                                java.util.List<String> n2 = new java.util.ArrayList<>(ord);
                                String x = n2.get(pos); n2.set(pos, n2.get(pos + dir)); n2.set(pos + dir, x);
                                getSharedPreferences(CalData.PREF, MODE_PRIVATE).edit().putString("gord", android.text.TextUtils.join(",", n2)).commit();
                                TodoWidget.refreshAll(getApplicationContext());
                                draw[0].run();
                            });
                            row.addView(ab, blp);
                        }
                        box.addView(row, rlp);
                    }
                };
                draw[0].run();
            }
        }
        Button ok = new Button(this);
        ok.setText("Fertig");
        ok.setAllCaps(false);
        ok.setTextSize(16);
        ok.setTextColor(Color.WHITE);
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(Color.parseColor("#4B5059")); bb.setCornerRadius(14 * dp);
        ok.setBackground(bb);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.round(50 * dp));
        lp.topMargin = Math.round(20 * dp);
        root.addView(ok, lp);
        ok.setOnClickListener(x -> finish());
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setBackground(root.getBackground());
        root.setBackground(null);
        sv.addView(root);
        setContentView(sv);
        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            getWindow().setLayout(Math.round(Math.min(getResources().getDisplayMetrics().widthPixels - 40 * dp, 420 * dp)), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
