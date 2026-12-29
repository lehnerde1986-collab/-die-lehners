package de.lehner.familienapp;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class PushService extends FirebaseMessagingService {
    @Override
    public void onNewToken(String t) { Push.prefs(this).edit().putString("tok", t).apply(); }

    @Override
    public void onMessageReceived(RemoteMessage m) {
        Map<String, String> d = m.getData();
        if (d != null && "sync".equals(d.get("k"))) { TodoWidget.applySync(getApplicationContext(), d.get("c"), d.get("id"), "1".equals(d.get("d")), d.get("occ")); return; }
        if (d != null && "poll".equals(d.get("k"))) { try { LevaAlarm.quick(getApplicationContext()); } catch (Exception ignored) {} return; }
        if (d != null && "handoff".equals(d.get("k"))) { try { LevaAlarm.handoff(getApplicationContext(), d.get("id")); } catch (Exception ignored) {} return; }
        if (d == null || !"chat".equals(d.get("k"))) return;
        Push.makeChannel(this);
        Push.show(this, d.get("chat"), d.get("pv"));
    }
}
