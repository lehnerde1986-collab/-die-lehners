package de.lehner.familienapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.Base64;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Bilder der Aufgaben (Tierkarte, Kostenaufstellung …) als Dateien fürs Widget und den Bildbetrachter. */
public class WidgetPhotos {
    static File dir(Context c) { File d = new File(c.getFilesDir(), "wph"); if (!d.exists()) d.mkdirs(); return d; }
    static File file(Context c, String key) { return new File(dir(c), key.replaceAll("[^a-zA-Z0-9_]", "") + ".jpg"); }

    static void store(Context c, String key, String url) {
        if (key == null || url == null) return;
        final File f = file(c, key);
        if (f.exists() && f.length() > 0) return;
        new Thread(() -> {
            try {
                byte[] data;
                if (url.startsWith("data:")) {
                    int i = url.indexOf(',');
                    data = Base64.decode(url.substring(i + 1), Base64.DEFAULT);
                } else if (url.startsWith("https://")) {
                    HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                    h.setConnectTimeout(10000); h.setReadTimeout(20000);
                    InputStream in = h.getInputStream();
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    byte[] b = new byte[8192]; int n; while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                    in.close(); data = bo.toByteArray();
                } else return;
                File tmp = new File(f.getPath() + ".tmp");
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(data); }
                tmp.renameTo(f);
                TodoWidget.refreshAll(c);
                cleanup(c);
            } catch (Exception ignored) {}
        }).start();
    }

    /** alte Bilder (älter als 10 Tage) wegräumen */
    static void cleanup(Context c) {
        try {
            long lim = System.currentTimeMillis() - 10L * 24 * 3600 * 1000;
            File[] fs = dir(c).listFiles();
            if (fs != null) for (File x : fs) if (x.lastModified() < lim) x.delete();
        } catch (Exception ignored) {}
    }

    static Bitmap load(Context c, String key, int maxPx) {
        try {
            File f = file(c, key);
            if (!f.exists()) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxPx) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            return BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Exception e) { return null; }
    }

    /** Vorschaubild: quadratisch, oben ausgeschnitten, runde Ecken */
    static Bitmap thumb(Context c, String key, int px, float radius) {
        Bitmap b = load(c, key, px * 2);
        if (b == null) return null;
        try {
            Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(out);
            float sc = Math.max(px / (float) b.getWidth(), px / (float) b.getHeight());
            Matrix m = new Matrix();
            m.setScale(sc, sc);
            m.postTranslate((px - b.getWidth() * sc) / 2f, 0);
            BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            sh.setLocalMatrix(m);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            p.setShader(sh);
            cv.drawRoundRect(new RectF(0, 0, px, px), radius, radius, p);
            return out;
        } catch (Exception e) { return null; }
    }
}
