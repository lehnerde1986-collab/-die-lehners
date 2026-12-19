package de.lehner.familienapp;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;

public abstract class CalBase extends AppWidgetProvider {
    static final String SEL = "de.lehner.familienapp.CAL_SEL";
    static final String NAV = "de.lehner.familienapp.CAL_NAV";

    abstract void draw(Context c, AppWidgetManager m, int id);

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id);
        m.notifyAppWidgetViewDataChanged(ids, R.id.clist);
        TodoWidget.scheduleMidnight(c);
    }

    @Override public void onEnabled(Context c) { TodoWidget.scheduleMidnight(c); }

    @Override
    public void onReceive(Context c, Intent i) {
        super.onReceive(c, i);
        String a = i.getAction();
        int id = i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        if (SEL.equals(a) || NAV.equals(a)) {
            String key = (SEL.equals(a) ? "sel_" : "moff_") + id;
            int x = i.getIntExtra("x", 0);
            android.content.SharedPreferences p = c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE);
            int v = NAV.equals(a) ? (x == 0 ? 0 : Math.max(-1, Math.min(2, p.getInt(key, 0) + x))) : x;
            p.edit().putInt(key, v).putString(key + "_d", CalData.today()).apply();
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            draw(c, m, id);
            m.notifyAppWidgetViewDataChanged(new int[]{id}, R.id.clist);
        }
    }

    /** Gespeicherter Wert gilt nur am selben Tag (nach Mitternacht zurück auf heute). */
    static int state(Context c, String key) {
        android.content.SharedPreferences p = c.getSharedPreferences(CalData.PREF, Context.MODE_PRIVATE);
        if (!CalData.today().equals(p.getString(key + "_d", ""))) return 0;
        return p.getInt(key, 0);
    }
}
