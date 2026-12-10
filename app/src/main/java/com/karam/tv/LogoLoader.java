package com.karam.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Chargeur de logos sans dépendance (cache mémoire + 4 threads). */
final class LogoLoader {

    interface Listener {
        void onLoaded(boolean ok);
    }

    private static LogoLoader instance;

    static synchronized LogoLoader get() {
        if (instance == null) instance = new LogoLoader();
        return instance;
    }

    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private final Set<String> failed = Collections.synchronizedSet(new HashSet<>());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final Handler main = new Handler(Looper.getMainLooper());

    Bitmap cached(String url) {
        return url == null || url.isEmpty() ? null : cache.get(url);
    }

    void load(String url, ImageView view, Listener listener) {
        view.setTag(url);
        if (url == null || url.isEmpty() || failed.contains(url)) {
            view.setImageDrawable(null);
            listener.onLoaded(false);
            return;
        }
        Bitmap hit = cache.get(url);
        if (hit != null) {
            view.setImageBitmap(hit);
            listener.onLoaded(true);
            return;
        }
        view.setImageDrawable(null);
        listener.onLoaded(false);
        pool.execute(() -> {
            if (!url.equals(view.getTag())) return;
            Bitmap bmp = fetch(url);
            if (bmp == null) {
                failed.add(url);
                return;
            }
            cache.put(url, bmp);
            main.post(() -> {
                if (url.equals(view.getTag())) {
                    view.setImageBitmap(bmp);
                    listener.onLoaded(true);
                }
            });
        });
    }

    private static Bitmap fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(5_000);
            c.setReadTimeout(8_000);
            byte[] data;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                data = bos.toByteArray();
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
            int sample = 1;
            while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(data, 0, data.length, opts);
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
