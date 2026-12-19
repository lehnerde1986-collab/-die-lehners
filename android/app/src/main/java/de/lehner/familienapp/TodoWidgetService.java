package de.lehner.familienapp;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class TodoWidgetService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) { return new F(getApplicationContext()); }

    static class F implements RemoteViewsFactory {
        final Context c;
        final List<JSONObject> rows = new ArrayList<>();
        F(Context c) { this.c = c; }
        public void onCreate() {}
        public void onDataSetChanged() {
            rows.clear();
            JSONArray it = TodoWidget.items(c);
            if (it == null) return;
            for (int k = 0; k < it.length(); k++) { JSONObject o = it.optJSONObject(k); if (o != null) rows.add(o); }
        }
        public void onDestroy() { rows.clear(); }
        public int getCount() { return rows.size(); }
        public RemoteViews getViewAt(int p) {
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_row);
            if (p >= rows.size()) return r;
            JSONObject o = rows.get(p);
            boolean done = o.optInt("d") == 1;
            String x = o.optString("x");
            if (done) {
                SpannableString sp = new SpannableString(x);
                sp.setSpan(new StrikethroughSpan(), 0, x.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                r.setTextViewText(R.id.rtext, sp);
                r.setTextColor(R.id.rtext, Color.parseColor("#9AA1AA"));
            } else {
                r.setTextViewText(R.id.rtext, x);
                r.setTextColor(R.id.rtext, Color.parseColor("#22252B"));
            }
            r.setImageViewResource(R.id.rbox, done ? R.drawable.w_box_on : R.drawable.w_box);
            String t = o.optString("t");
            r.setTextViewText(R.id.rtime, t);
            r.setViewVisibility(R.id.rtime, t.isEmpty() ? View.GONE : View.VISIBLE);
            SpannableStringBuilder wb = new SpannableStringBuilder();
            JSONArray w = o.optJSONArray("w");
            if (w != null) for (int k = 0; k < w.length(); k++) {
                JSONObject m = w.optJSONObject(k);
                if (m == null) continue;
                int col;
                try { col = Color.parseColor(m.optString("c", "#888888")); } catch (Exception e) { col = Color.GRAY; }
                if (wb.length() > 0) wb.append("   ");
                int st = wb.length();
                wb.append("●");
                wb.setSpan(new ForegroundColorSpan(col), st, wb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                wb.append(" ").append(m.optString("n"));
            }
            r.setTextViewText(R.id.rwho, wb);
            r.setViewVisibility(R.id.rwho, wb.length() == 0 ? View.GONE : View.VISIBLE);
            Intent fill = new Intent();
            fill.putExtra("id", o.optString("i"));
            fill.putExtra("d", done ? 1 : 0);
            r.setOnClickFillInIntent(R.id.rrow, fill);
            return r;
        }
        public RemoteViews getLoadingView() { return null; }
        public int getViewTypeCount() { return 1; }
        public long getItemId(int p) { return p; }
        public boolean hasStableIds() { return false; }
    }
}
