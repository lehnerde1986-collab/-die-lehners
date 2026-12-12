package de.lehner.familienapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Base64;

import org.json.JSONObject;

import java.math.BigInteger;
import java.security.AlgorithmParameters;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Push-Nachrichten: Token holen, Vorschau entschlüsseln, Benachrichtigung zeigen, Zähler am App-Symbol. */
public class Push {
    static final String CH = "chat";

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("lhpush", Context.MODE_PRIVATE); }

    static void makeChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "Chat-Nachrichten", NotificationManager.IMPORTANCE_HIGH);
            ch.enableVibration(true);
            ch.setShowBadge(true);
            ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }

    static void fetchToken(Context c) {
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(t -> { if (t != null) prefs(c).edit().putString("tok", t).apply(); });
        } catch (Throwable ignored) { /* Firebase noch nicht eingerichtet */ }
    }

    static byte[] b64u(String s) { return Base64.decode(s, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP); }

    /** Entschlüsselt die Vorschau (ECDH P-256 + AES-GCM, kompatibel zu WebCrypto). */
    static JSONObject decrypt(Context c, String pv) {
        try {
            String pk = prefs(c).getString("pk", "");
            if (pk.isEmpty() || pv == null || pv.isEmpty()) return null;
            JSONObject k = new JSONObject(pk), w = new JSONObject(pv), e = w.getJSONObject("e");
            AlgorithmParameters ap = AlgorithmParameters.getInstance("EC");
            ap.init(new ECGenParameterSpec("secp256r1"));
            ECParameterSpec spec = ap.getParameterSpec(ECParameterSpec.class);
            KeyFactory kf = KeyFactory.getInstance("EC");
            PrivateKey prv = kf.generatePrivate(new ECPrivateKeySpec(new BigInteger(1, b64u(k.getString("d"))), spec));
            PublicKey pub = kf.generatePublic(new ECPublicKeySpec(new ECPoint(new BigInteger(1, b64u(e.getString("x"))), new BigInteger(1, b64u(e.getString("y")))), spec));
            KeyAgreement ka = KeyAgreement.getInstance("ECDH");
            ka.init(prv);
            ka.doPhase(pub, true);
            byte[] sec = ka.generateSecret();
            Cipher ci = Cipher.getInstance("AES/GCM/NoPadding");
            ci.init(Cipher.DECRYPT_MODE, new SecretKeySpec(sec, 0, 32, "AES"), new GCMParameterSpec(128, Base64.decode(w.getString("iv"), Base64.DEFAULT)));
            byte[] pt = ci.doFinal(Base64.decode(w.getString("ct"), Base64.DEFAULT));
            return new JSONObject(new String(pt, "UTF-8"));
        } catch (Throwable t) { return null; }
    }

    static void show(Context c, String chat, String pv) {
        if (MainActivity.resumed && chat != null && chat.equals(MainActivity.openChat)) return;
        JSONObject o = decrypt(c, pv);
        String title = o != null ? o.optString("t", "Familien APP") : "Familien APP";
        String body = o != null ? o.optString("b", "Neue Nachricht") : "Neue Nachricht";
        String tag = "cx" + (chat == null ? "" : chat);
        SharedPreferences p = prefs(c);
        int n = p.getInt("n_" + tag, 0) + 1;
        p.edit().putInt("n_" + tag, n).apply();
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        open.putExtra("open", "chat:" + (chat == null ? "" : chat));
        PendingIntent pi = PendingIntent.getActivity(c, tag.hashCode(), open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        nb.setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
          .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi)
          .setNumber(p.getInt("badge", 0) + 1).setCategory(Notification.CATEGORY_MESSAGE)
          .setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        if (n > 1) nb.setSubText(n + " neue Nachrichten");
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(tag.hashCode(), nb.build());
        setBadge(c, p.getInt("badge", 0) + 1);
    }

    static void setBadge(Context c, int n) {
        SharedPreferences p = prefs(c);
        p.edit().putInt("badge", Math.max(0, n)).apply();
        if (n <= 0) {
            SharedPreferences.Editor ed = p.edit();
            for (String k : p.getAll().keySet()) if (k.startsWith("n_")) ed.remove(k);
            ed.apply();
        }
        try {
            Intent i = new Intent("android.intent.action.BADGE_COUNT_UPDATE");
            i.putExtra("badge_count", Math.max(0, n));
            i.putExtra("badge_count_package_name", c.getPackageName());
            i.putExtra("badge_count_class_name", MainActivity.class.getName());
            c.sendBroadcast(i);
        } catch (Throwable ignored) {}
    }
}
