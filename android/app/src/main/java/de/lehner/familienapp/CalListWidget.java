package de.lehner.familienapp;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

import java.util.Calendar;

public class CalListWidget extends CalBase {
    static void list(Context c, RemoteViews v, int id, String mode, String empty) {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            CalListService.F f = new CalListService.F(c, mode, id);
            f.onDataSetChanged();
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2);
            for (int k = 0; k < f.getCount(); k++) b.addItem(k, f.getViewAt(k));
            v.setRemoteAdapter(R.id.clist, b.build());
        } else {
            Intent svc = new Intent(c, CalListService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra("mode", mode);
            svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
            v.setRemoteAdapter(R.id.clist, svc);
        }
        v.setEmptyView(R.id.clist, R.id.cempty);
        v.setTextViewText(R.id.cempty, CalData.load(c) == null ? "Bitte die App kurz öffnen" : empty);
        Intent tpl = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setPendingIntentTemplate(R.id.clist, PendingIntent.getActivity(c, 20 + id % 1000, tpl, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
        v.setOnClickPendingIntent(R.id.cempty, CalData.open(c, "cal", 21));
    }

    @Override
    void draw(Context c, AppWidgetManager m, int id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.cal_list);
        CalData.bg(c, v, id);
        v.setTextViewText(R.id.cdate, CalData.dayLabel(Calendar.getInstance()));
        v.setOnClickPendingIntent(R.id.chead, CalData.open(c, "cal", 22));
        list(c, v, id, "list", "Keine Termine");
        v.setOnClickPendingIntent(R.id.wgear, CalData.config(c, id));
        m.updateAppWidget(id, v);
    }
}
