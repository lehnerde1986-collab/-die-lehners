package de.lehner.familienapp;

import android.content.Context;
import android.content.Intent;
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
            for (int k = 0; k < it.length(); k++) { JSONObject o = it.optJSONObject(k); if (o != null && o.optInt("d") != 1) rows.add(o); }
        }
        public void onDestroy() { rows.clear(); }
        public int getCount() { return rows.size(); }
        public RemoteViews getViewAt(int p) {
            RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_row);
            if (p >= rows.size()) return r;
            JSONObject o = rows.get(p);
            r.setTextViewText(R.id.rtext, o.optString("x"));
            String t = o.optString("t");
            r.setTextViewText(R.id.rtime, t);
            r.setViewVisibility(R.id.rtime, t.isEmpty() ? View.GONE : View.VISIBLE);
            r.setOnClickFillInIntent(R.id.rrow, new Intent());
            return r;
        }
        public RemoteViews getLoadingView() { return null; }
        public int getViewTypeCount() { return 1; }
        public long getItemId(int p) { return p; }
        public boolean hasStableIds() { return false; }
    }
}
