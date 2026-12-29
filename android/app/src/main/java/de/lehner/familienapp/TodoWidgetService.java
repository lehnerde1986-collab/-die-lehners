package de.lehner.familienapp;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class TodoWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new F(getApplicationContext(), intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    static int alpha(int col, int pct) { return Color.argb(Math.round(Color.alpha(col) * pct / 100f), Color.red(col), Color.green(col), Color.blue(col)); }

    static class F implements RemoteViewsFactory {
        final Context c; final int wid;
        final List<JSONObject> rows = new ArrayList<>();
        JSONArray mem;
        float sc = 1f;
        F(Context c, int wid) { this.c = c; this.wid = wid; }
        public void onCreate() {}
        public void onDataSetChanged() {
            rows.clear();
            mem = TodoWidget.members(c);
            rows.addAll(TodoWidget.grouped(c));
            sc = TodoWidget.scale(c, wid);
            android.content.SharedPreferences sp = c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE);
            cbs = Math.max(0.8f, Math.min(2f, sp.getInt("cb_" + wid, 100) / 100f));
            lgap = Math.max(0, Math.min(12, sp.getInt("lg_" + wid, 0)));
            bigTap = sp.getBoolean("tap_" + wid, false);
        }
        float cbs = 1f; int lgap = 0; boolean bigTap = false;

        /** Abhak-Kästchen nach Einstellung: Größe, und bei „Große Tippfläche“ ein breiteres, unsichtbares Tippfeld drumherum. */
        void boxSize(RemoteViews r, float pad) {
            float dn = c.getResources().getDisplayMetrics().density;
            float box = 24f * cbs, w = bigTap ? box + 26f : box, h = bigTap ? Math.max(box, 40f) : box;
            float pp = pad * cbs, ex = (w - box) / 2f, ey = (h - box) / 2f;
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                r.setViewLayoutWidth(R.id.rbox, w, android.util.TypedValue.COMPLEX_UNIT_DIP);
                r.setViewLayoutHeight(R.id.rbox, h, android.util.TypedValue.COMPLEX_UNIT_DIP);
            } else { pp = pad; ex = 0; ey = 0; }
            r.setViewPadding(R.id.rbox, Math.round((pp + ex) * dn), Math.round((pp + ey) * dn), Math.round((pp + ex) * dn), Math.round((pp + ey) * dn));
            r.setViewPadding(R.id.rmain, 0, Math.round((1 + lgap) * dn), 0, Math.round((1 + lgap) * dn));
        }
        public void onDestroy() { rows.clear(); }
        public int getCount() { return rows.size(); }

        String memName(String id) {
            if (mem != null) for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m != null && id.equals(m.optString("id"))) return m.optString("n"); }
            return "";
        }
        int memCol(String id) {
            if (mem != null) for (int k = 0; k < mem.length(); k++) { JSONObject m = mem.optJSONObject(k); if (m != null && id.equals(m.optString("id"))) { try { return Color.parseColor(m.optString("c")); } catch (Exception e) { return Color.GRAY; } } }
            return Color.GRAY;
        }

        public RemoteViews getViewAt(int p) {
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_row);
            if (p >= rows.size()) return r;
            JSONObject o = rows.get(p);
            if (o.optBoolean("_bars")) {
                RemoteViews bv = new RemoteViews(c.getPackageName(), R.layout.w_bars);
                float dnb = c.getResources().getDisplayMetrics().density;
                int[] ids = {R.id.rb1, R.id.rb2};
                for (int z = 0; z < 2; z++) {
                    String x = o.optString("x" + z, "");
                    if (x.isEmpty()) { bv.setViewVisibility(ids[z], z == 1 ? View.INVISIBLE : View.GONE); continue; }
                    // Ansicht wird beim Tageswechsel wiederverwendet – sichtbar daher immer ausdrücklich setzen
                    bv.setViewVisibility(ids[z], View.VISIBLE);
                    bv.setTextViewText(ids[z], x);
                    bv.setTextViewTextSize(ids[z], android.util.TypedValue.COMPLEX_UNIT_SP, 11.5f * sc);
                    int bc; try { bc = Color.parseColor(o.optString("c" + z)); } catch (Exception e) { bc = Color.GRAY; }
                    if (android.os.Build.VERSION.SDK_INT >= 31) bv.setColorStateList(ids[z], "setBackgroundTintList", android.content.res.ColorStateList.valueOf(bc));
                    else bv.setInt(ids[z], "setBackgroundColor", bc);
                    bv.setOnClickFillInIntent(ids[z], new Intent().putExtra("op", "cal").putExtra("id", o.optString("e" + z)));
                }
                bv.setViewPadding(R.id.rbars, 0, Math.round(2 * dnb), p < 3 ? Math.round(48 * dnb) : 0, Math.round(2 * dnb));
                return bv;
            }
            int ta = TodoWidget.textAlpha(c, wid);
            boolean bold = TodoWidget.textBold(c, wid);
            final int SP = android.util.TypedValue.COMPLEX_UNIT_SP;
            r.setTextViewTextSize(R.id.rghl, SP, 11.5f * sc);
            r.setTextViewTextSize(R.id.rtext, SP, 14f * sc);
            r.setTextViewTextSize(R.id.rstrike, SP, 14f * sc);
            r.setTextViewTextSize(R.id.rtime, SP, 11.5f * sc);
            r.setTextViewTextSize(R.id.rdet, SP, 12.5f * sc);
            String id = o.optString("i");
            boolean done = o.optInt("d") == 1;
            // Gruppen-Überschrift
            if (o.optBoolean("_gh")) {
                r.setViewVisibility(R.id.rgh, View.VISIBLE);
                r.setTextViewText(R.id.rghl, o.optString("_gl"));
                r.setTextColor(R.id.rghl, alpha(Color.parseColor("#6A7380"), ta));
                r.setInt(R.id.rghdot, "setColorFilter", o.optInt("_gc", Color.GRAY));
            } else r.setViewVisibility(R.id.rgh, View.GONE);
            r.setViewVisibility(R.id.rsep, o.optBoolean("_sep") ? View.VISIBLE : View.GONE);
            // erste Zeile neben dem Plus-Knopf: Platz lassen, damit nichts dahinter verschwindet
            r.setViewVisibility(R.id.rtop, p == 0 ? View.VISIBLE : View.GONE);
            // die ersten Zeilen laufen neben der Knopf-Spalte (↻ / ⚙) – rechts Platz lassen, damit nichts dahinter verschwindet
            { int padE = p < 3 ? Math.round(48 * c.getResources().getDisplayMetrics().density) : 0; r.setViewPadding(R.id.rrow, 0, 0, padE, 0); }
            // Zeile
            String x = o.optString("x");
            r.setTextViewText(R.id.rtext, x);
            r.setTextViewText(R.id.rstrike, x);
            r.setTextColor(R.id.rtext, alpha(Color.parseColor(done ? "#7D858F" : "#22252B"), ta));
            r.setViewVisibility(R.id.rstrike, done ? View.VISIBLE : View.GONE);
            if (bold && !done) { SpannableStringBuilder b = new SpannableStringBuilder(x); b.setSpan(new StyleSpan(Typeface.BOLD), 0, x.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); r.setTextViewText(R.id.rtext, b); }
            r.setImageViewResource(R.id.rbox, done ? R.drawable.w_box_on : R.drawable.w_box);
            String t = o.optString("t");
            r.setTextViewText(R.id.rtime, t);
            r.setViewVisibility(R.id.rtime, t.isEmpty() ? View.GONE : View.VISIBLE);
            r.setTextColor(R.id.rtime, alpha(Color.parseColor(done ? "#9AA1AA" : "#5B6472"), ta));
            String k = o.optString("k");
            boolean tag = "in".equals(k) || "out".equals(k);
            String arr = "in".equals(k) ? "BRINGEN" : "out".equals(k) ? "HOLEN" : "bin".equals(k) ? "🗑" : "";
            r.setTextViewText(R.id.rarr, arr);
            r.setInt(R.id.rarr, "setBackgroundResource", tag ? ("in".equals(k) ? R.drawable.w_tag_g : R.drawable.w_tag_o) : 0);
            r.setTextColor(R.id.rarr, tag ? alpha(Color.WHITE, done ? 70 : 100) : alpha(Color.parseColor("#1E9E48"), ta));
            r.setFloat(R.id.rarr, "setTextSize", (tag ? 8.5f : 12f) * sc);
            r.setViewPadding(R.id.rarr, tag ? Math.round(6 * c.getResources().getDisplayMetrics().density) : 0, tag ? Math.round(2 * c.getResources().getDisplayMetrics().density) : 0, tag ? Math.round(6 * c.getResources().getDisplayMetrics().density) : 0, tag ? Math.round(2 * c.getResources().getDisplayMetrics().density) : 0);
            r.setFloat(R.id.rarr, "setAlpha", done && tag ? 0.55f : 1f);
            if (tag) {
                r.setImageViewResource(R.id.rtag, "in".equals(k) ? R.drawable.w_tag_in : R.drawable.w_tag_out);
                r.setInt(R.id.rtag, "setImageAlpha", done ? 120 : 255);
                r.setViewVisibility(R.id.rtag, View.VISIBLE);
                arr = "";
            } else r.setViewVisibility(R.id.rtag, View.GONE);
            r.setViewVisibility(R.id.rarr, arr.isEmpty() ? View.GONE : View.VISIBLE);
            r.setTextColor(R.id.rgrip, alpha(Color.parseColor("#B3B9C2"), ta));
            // Aufgeklappt
            boolean ex = id.equals(TodoWidget.expanded(c));
            r.setInt(R.id.rmain, "setBackgroundResource", ex ? R.drawable.w_sel : 0);
            r.setViewVisibility(R.id.rexp, ex ? View.VISIBLE : View.GONE);
            if (ex) {
                String det = o.optString("det");
                if ("in".equals(k)) det = "BRINGEN" + (t.isEmpty() ? "" : " · " + t + " UHR") + "\n" + det;
                else if ("out".equals(k)) det = "ABHOLEN" + (t.isEmpty() ? "" : " · " + t + " UHR") + "\n" + det;
                else if (det.isEmpty() && !o.optString("f").equals(x)) det = o.optString("f");
                det = det.trim();
                r.setTextViewText(R.id.rdet, det);
                r.setTextColor(R.id.rdet, alpha(Color.parseColor("#3A4350"), ta));
                r.setViewVisibility(R.id.rdet, det.isEmpty() ? View.GONE : View.VISIBLE);
                JSONArray ph = o.optJSONArray("p");
                int[] th = {R.id.rth1, R.id.rth2, R.id.rth3};
                int n = 0;
                float dens = c.getResources().getDisplayMetrics().density;
                int px = Math.min(150, Math.round(56 * dens));
                for (int q = 0; ph != null && q < ph.length() && n < 3; q++) {
                    Bitmap b = WidgetPhotos.thumb(c, ph.optString(q), px, 12 * dens * px / (56f * dens));
                    if (b == null) continue;
                    r.setImageViewBitmap(th[n], b);
                    r.setViewVisibility(th[n], View.VISIBLE);
                    Intent fi = new Intent().putExtra("op", "img").putExtra("id", id).putExtra("n", q);
                    r.setOnClickFillInIntent(th[n], fi);
                    n++;
                }
                for (int q = n; q < 3; q++) r.setViewVisibility(th[q], View.GONE);
                r.setViewVisibility(R.id.rthumbs, n > 0 ? View.VISIBLE : View.GONE);
                // Zuständigkeit: Knöpfe für die anderen Eltern bzw. „nur …“
                JSONArray own = o.optJSONArray("o");
                List<String> cur = new ArrayList<>();
                if (own != null) for (int q = 0; q < own.length(); q++) cur.add(own.optString(q));
                List<String> targets = new ArrayList<>();
                boolean only = cur.size() > 1;
                if (mem != null) for (int q = 0; q < mem.length(); q++) {
                    JSONObject m = mem.optJSONObject(q); if (m == null) continue;
                    String mid = m.optString("id");
                    if (only || !(cur.size() == 1 && cur.get(0).equals(mid))) targets.add(mid);
                }
                int[] to = {R.id.rto1, R.id.rto2};
                for (int q = 0; q < 2; q++) {
                    if (q < targets.size()) {
                        String mid = targets.get(q);
                        SpannableStringBuilder sb = new SpannableStringBuilder("●  ");
                        sb.setSpan(new ForegroundColorSpan(memCol(mid)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.append(only ? "nur " : "an ").append(memName(mid));
                        r.setTextViewText(to[q], sb);
                        r.setViewVisibility(to[q], View.VISIBLE);
                        r.setOnClickFillInIntent(to[q], new Intent().putExtra("op", "to").putExtra("id", id).putExtra("to", mid));
                    } else r.setViewVisibility(to[q], View.GONE);
                }
                if (done) { r.setViewVisibility(R.id.rup, View.GONE); r.setViewVisibility(R.id.rdown, View.GONE); r.setViewVisibility(R.id.rto1, View.GONE); r.setViewVisibility(R.id.rto2, View.GONE); }
                else { r.setViewVisibility(R.id.rup, View.VISIBLE); r.setViewVisibility(R.id.rdown, View.VISIBLE); }
                r.setOnClickFillInIntent(R.id.rup, new Intent().putExtra("op", "up").putExtra("id", id));
                r.setOnClickFillInIntent(R.id.rdown, new Intent().putExtra("op", "down").putExtra("id", id));
            }
            if (o.optBoolean("_ev")) {
                float dn = c.getResources().getDisplayMetrics().density;
                r.setImageViewResource(R.id.rbox, R.drawable.w_dot);
                int ec; try { ec = Color.parseColor(o.optString("c")); } catch (Exception e) { ec = Color.GRAY; }
                r.setInt(R.id.rbox, "setColorFilter", alpha(ec, done ? 45 : ta));
                boxSize(r, 7.5f);
                r.setViewVisibility(R.id.rgrip, View.GONE);
                r.setViewVisibility(R.id.rstrike, View.GONE);
                r.setTextColor(R.id.rtext, alpha(Color.parseColor(done ? "#7D858F" : "#22252B"), ta));
                Intent ci = new Intent().putExtra("op", "cal").putExtra("id", id);
                r.setOnClickFillInIntent(R.id.rbox, ci);
                r.setOnClickFillInIntent(R.id.rmain, ci);
                return r;
            }
            r.setInt(R.id.rbox, "setColorFilter", 0);
            boxSize(r, 3.5f);
            r.setViewVisibility(R.id.rgrip, View.GONE);
            r.setOnClickFillInIntent(R.id.rbox, new Intent().putExtra("op", "tick").putExtra("id", id).putExtra("d", done ? 1 : 0));
            r.setOnClickFillInIntent(R.id.rmain, new Intent().putExtra("op", "exp").putExtra("id", id));
            r.setOnClickFillInIntent(R.id.rgrip, new Intent().putExtra("op", "grip").putExtra("id", id));
            return r;
        }
        public RemoteViews getLoadingView() { return null; }
        public int getViewTypeCount() { return 2; }
        public long getItemId(int p) { return p; }
        public boolean hasStableIds() { return false; }
    }
}
