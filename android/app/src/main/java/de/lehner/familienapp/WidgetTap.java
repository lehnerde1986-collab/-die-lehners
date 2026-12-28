package de.lehner.familienapp;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Antippen im Aufgaben-Widget. Erledigt alles sofort und schließt sich wieder; bei Bildern zeigt es nur das Bild groß. */
public class WidgetTap extends Activity {
    List<String> keys = new ArrayList<>();
    int idx = 0;
    ImageView img; TextView cnt;
    float downX, downY; boolean drag;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = getIntent();
        String op = i == null ? null : i.getStringExtra("op");
        String id = i == null ? null : i.getStringExtra("id");
        if (op == null) op = "tick";
        if ("grip".equals(op)) {
            startActivity(new Intent(this, MainActivity.class).putExtra("open", "todo:today").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish(); overridePendingTransition(0, 0); return;
        }
        if ("cal".equals(op)) {
            startActivity(new Intent(this, MainActivity.class).putExtra("open", "cal:" + TodoWidget.selDay(getApplicationContext())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish(); overridePendingTransition(0, 0); return;
        }
        if ("day".equals(op)) {
            String day = i.getStringExtra("date");
            android.content.Context ac = getApplicationContext();
            android.content.SharedPreferences tp = ac.getSharedPreferences(TodoWidget.PREF, MODE_PRIVATE);
            long now = System.currentTimeMillis();
            boolean dbl = day != null && day.equals(tp.getString("tapDay", "")) && now - tp.getLong("tapTs", 0) < 1600;
            tp.edit().putString("tapDay", dbl ? "" : (day == null ? "" : day)).putLong("tapTs", now).commit();
            if (dbl) {
                startActivity(new Intent(this, MainActivity.class).putExtra("open", "cal:" + day).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } else if (day != null) {
                TodoWidget.setSel(ac, day);
                haptic();
                TodoWidget.refreshAll(ac);
                CalData.refreshAll(ac);
            }
            finish(); overridePendingTransition(0, 0); return;
        }
        if ("img".equals(op)) { showImages(id, i.getIntExtra("n", 0)); return; }
        try { TodoWidget.handle(getApplicationContext(), op, id, i.getIntExtra("d", 0), i.getStringExtra("to")); } catch (Exception ignored) {}
        if ("tick".equals(op) || "up".equals(op) || "down".equals(op) || "to".equals(op)) haptic();
        finish();
        overridePendingTransition(0, 0);
    }

    void haptic() {
        try {
            android.os.Vibrator v = android.os.Build.VERSION.SDK_INT >= 31
                ? ((android.os.VibratorManager) getSystemService(VIBRATOR_MANAGER_SERVICE)).getDefaultVibrator()
                : (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_CLICK));
        } catch (Exception ignored) {}
    }

    void showImages(String id, int n) {
        try {
            JSONArray it = TodoWidget.items(this);
            if (it != null) for (int k = 0; k < it.length(); k++) {
                JSONObject o = it.optJSONObject(k);
                if (o != null && o.optString("i").equals(id)) { JSONArray p = o.optJSONArray("p"); if (p != null) for (int q = 0; q < p.length(); q++) keys.add(p.optString(q)); }
            }
        } catch (Exception ignored) {}
        if (keys.isEmpty()) { finish(); return; }
        idx = Math.max(0, Math.min(keys.size() - 1, n));
        Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.BLACK));
        w.setStatusBarColor(Color.BLACK); w.setNavigationBarColor(Color.BLACK);
        float dp = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        img.setAdjustViewBounds(true);
        img.setClipToOutline(true);
        GradientDrawable rd = new GradientDrawable(); rd.setCornerRadius(18 * dp); rd.setColor(Color.TRANSPARENT);
        img.setBackground(rd);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        int m = Math.round(12 * dp);
        lp.setMargins(m, Math.round(80 * dp), m, Math.round(60 * dp));
        root.addView(img, lp);
        TextView x = new TextView(this);
        x.setText("✕"); x.setTextColor(Color.WHITE); x.setTextSize(22); x.setGravity(Gravity.CENTER);
        GradientDrawable xb = new GradientDrawable(); xb.setShape(GradientDrawable.OVAL); xb.setColor(0x33FFFFFF); x.setBackground(xb);
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(Math.round(48 * dp), Math.round(48 * dp), Gravity.TOP | Gravity.START);
        xl.setMargins(Math.round(16 * dp), Math.round(28 * dp), 0, 0);
        root.addView(x, xl);
        x.setOnClickListener(v -> { finish(); overridePendingTransition(0, android.R.anim.fade_out); });
        cnt = new TextView(this);
        cnt.setTextColor(Color.WHITE); cnt.setTextSize(16); cnt.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(48 * dp), Gravity.TOP);
        cl.topMargin = Math.round(28 * dp);
        root.addView(cnt, cl);
        root.setOnTouchListener((v, e) -> swipe(e));
        img.setOnTouchListener((v, e) -> swipe(e));
        setContentView(root);
        show(0);
    }

    void show(int dir) {
        int maxPx = Math.max(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        Bitmap b = WidgetPhotos.load(this, keys.get(idx), maxPx);
        if (b != null) img.setImageBitmap(b);
        cnt.setText(keys.size() > 1 ? (idx + 1) + " / " + keys.size() : "");
        if (dir != 0) {
            img.setTranslationX(dir * getResources().getDisplayMetrics().widthPixels * 0.35f);
            img.setAlpha(0.4f);
            img.animate().translationX(0).alpha(1f).setDuration(260).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        }
    }

    boolean swipe(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: downX = e.getRawX(); downY = e.getRawY(); drag = false; return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                if (Math.abs(dx) > 12 || Math.abs(dy) > 12) drag = true;
                if (Math.abs(dx) >= Math.abs(dy)) { boolean edge = (idx == 0 && dx > 0) || (idx == keys.size() - 1 && dx < 0); img.setTranslationX(edge ? dx * 0.3f : dx); img.setTranslationY(0); }
                else if (dy > 0) { img.setTranslationY(dy); img.setScaleX(1 - Math.min(0.2f, dy / 2000f)); img.setScaleY(img.getScaleX()); }
                return true;
            }
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: {
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                int w = getResources().getDisplayMetrics().widthPixels;
                if (Math.abs(dy) > Math.abs(dx) && dy > 160) { finish(); overridePendingTransition(0, android.R.anim.fade_out); return true; }
                if (dx < -w * 0.18f && idx < keys.size() - 1) { idx++; img.setTranslationX(0); show(1); }
                else if (dx > w * 0.18f && idx > 0) { idx--; img.setTranslationX(0); show(-1); }
                else img.animate().translationX(0).translationY(0).scaleX(1).scaleY(1).setDuration(220).start();
                return true;
            }
        }
        return true;
    }
}
