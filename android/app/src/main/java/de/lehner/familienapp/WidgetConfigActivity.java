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
            bold.setText("Aufgaben fett schreiben");
            bold.setTextSize(16); bold.setTextColor(Color.parseColor("#22252B"));
            bold.setChecked(TodoWidget.textBold(this, id));
            bold.setPadding(Math.round(6 * dp), Math.round(10 * dp), 0, Math.round(10 * dp));
            bold.setOnCheckedChangeListener((cb, on) -> { getSharedPreferences(CalData.PREF, MODE_PRIVATE).edit().putBoolean("tb_" + id, on).commit(); TodoWidget.refreshAll(getApplicationContext()); });
            root.addView(bold);
            org.json.JSONArray mem = TodoWidget.members(this);
            if (mem != null && mem.length() > 1) {
                TextView t3 = new TextView(this);
                t3.setText("Zuerst anzeigen");
                t3.setTextSize(21); t3.setTypeface(Typeface.DEFAULT_BOLD); t3.setTextColor(Color.parseColor("#22252B"));
                t3.setPadding(0, Math.round(18 * dp), 0, Math.round(4 * dp));
                root.addView(t3);
                android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
                String curF = getSharedPreferences(CalData.PREF, MODE_PRIVATE).getString("first", "");
                java.util.List<String> ids = new java.util.ArrayList<>(); java.util.List<String> labels = new java.util.ArrayList<>();
                ids.add(""); labels.add("Automatisch: wer auf diesem Handy angemeldet ist");
                for (int k = 0; k < mem.length(); k++) { org.json.JSONObject m = mem.optJSONObject(k); if (m == null) continue; ids.add(m.optString("id")); labels.add("Aufgaben von " + m.optString("n") + " zuerst"); }
                for (int k = 0; k < ids.size(); k++) {
                    android.widget.RadioButton rb = new android.widget.RadioButton(this);
                    rb.setText(labels.get(k)); rb.setTextSize(16); rb.setTextColor(Color.parseColor("#22252B"));
                    rb.setId(1000 + k);
                    rb.setPadding(Math.round(6 * dp), Math.round(8 * dp), 0, Math.round(8 * dp));
                    rg.addView(rb);
                    if (ids.get(k).equals(curF == null ? "" : curF)) rb.setChecked(true);
                }
                rg.setOnCheckedChangeListener((g, cid) -> {
                    int k = cid - 1000;
                    if (k >= 0 && k < ids.size()) { getSharedPreferences(CalData.PREF, MODE_PRIVATE).edit().putString("first", ids.get(k)).commit(); TodoWidget.refreshAll(getApplicationContext()); }
                });
                root.addView(rg);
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
