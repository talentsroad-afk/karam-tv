package com.karam.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Teste les flux et retient les chaînes hors service (HS) ou masquées à la main. */
final class Health {

    interface Listener {
        void onProgress(int done, int total, int dead);
        void onDone(int dead);
    }

    private static final long DEAD_TTL = 3L * 24 * 3600 * 1000;  // une chaîne HS est retestée après 3 jours
    private static final long ALIVE_TTL = 6L * 3600 * 1000;      // une chaîne OK n'est pas retestée pendant 6 h
    private static final String UA = "VLC/3.0.20 LibVLC/3.0.20";

    private static Health instance;

    static synchronized Health get(Context ctx) {
        if (instance == null) instance = new Health(ctx.getApplicationContext());
        return instance;
    }

    private final SharedPreferences prefs;
    private final Map<String, Long> dead = new HashMap<>();
    private final Set<String> hidden = new LinkedHashSet<>();
    private final Map<String, Long> alive = new ConcurrentHashMap<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile int generation = 0;
    private ExecutorService pool;

    private Health(Context ctx) {
        prefs = ctx.getSharedPreferences("karamtv_health", Context.MODE_PRIVATE);
        for (String line : prefs.getString("dead", "").split("\n")) {
            int t = line.lastIndexOf('\t');
            if (t <= 0) continue;
            try {
                dead.put(line.substring(0, t), Long.parseLong(line.substring(t + 1)));
            } catch (NumberFormatException ignored) {
                // ligne corrompue
            }
        }
        for (String line : prefs.getString("hidden", "").split("\n")) {
            if (!line.isEmpty()) hidden.add(line);
        }
    }

    // ---- état ----

    synchronized boolean isDead(String url) {
        Long t = dead.get(url);
        if (t == null) return false;
        if (System.currentTimeMillis() - t > DEAD_TTL) {
            dead.remove(url);
            return false;
        }
        return true;
    }

    synchronized void markDead(String url, boolean persist) {
        dead.put(url, System.currentTimeMillis());
        alive.remove(url);
        if (persist) saveDead();
    }

    synchronized void markAlive(String url) {
        alive.put(url, System.currentTimeMillis());
        if (dead.remove(url) != null) saveDead();
    }

    synchronized boolean isHidden(String url) {
        return hidden.contains(url);
    }

    synchronized void hide(String url) {
        hidden.add(url);
        StringBuilder sb = new StringBuilder();
        for (String u : hidden) sb.append(u).append('\n');
        prefs.edit().putString("hidden", sb.toString()).apply();
    }

    synchronized int deadCount() {
        return dead.size();
    }

    synchronized int hiddenCount() {
        return hidden.size();
    }

    synchronized void resetAll() {
        dead.clear();
        hidden.clear();
        alive.clear();
        prefs.edit().clear().apply();
    }

    private synchronized void saveDead() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Long> e : dead.entrySet()) {
            sb.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        }
        prefs.edit().putString("dead", sb.toString()).apply();
    }

    // ---- vérification en arrière-plan ----

    void cancel() {
        generation++;
        if (pool != null) pool.shutdownNow();
        pool = null;
    }

    void check(List<Channel> channels, Listener listener) {
        cancel();
        final int gen = generation;
        long now = System.currentTimeMillis();
        List<Channel> todo = new ArrayList<>();
        for (Channel c : channels) {
            if (!c.url.startsWith("http") || isHidden(c.url) || isDead(c.url)) continue;
            Long ok = alive.get(c.url);
            if (ok != null && now - ok < ALIVE_TTL) continue;
            todo.add(c);
        }
        final int total = todo.size();
        if (total == 0) {
            main.post(() -> listener.onDone(0));
            return;
        }
        final AtomicInteger done = new AtomicInteger();
        final AtomicInteger deadNow = new AtomicInteger();
        final ExecutorService p = Executors.newFixedThreadPool(6);
        pool = p;
        for (Channel c : todo) {
            p.execute(() -> {
                if (gen != generation) return;
                boolean ok = probe(c);
                if (gen != generation) return;
                if (ok) {
                    markAlive(c.url);
                } else {
                    markDead(c.url, false);
                    deadNow.incrementAndGet();
                }
                int d = done.incrementAndGet();
                main.post(() -> {
                    if (gen != generation) return;
                    listener.onProgress(d, total, deadNow.get());
                    if (d == total) {
                        saveDead();
                        listener.onDone(deadNow.get());
                    }
                });
            });
        }
        p.shutdown();
    }

    private static boolean probe(Channel c) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(c.url).openConnection();
            conn.setConnectTimeout(7_000);
            conn.setReadTimeout(7_000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", c.userAgent.isEmpty() ? UA : c.userAgent);
            if (!c.referrer.isEmpty()) conn.setRequestProperty("Referer", c.referrer);
            int code = conn.getResponseCode();
            if (code >= 300 && code < 400) return true; // redirection vers un autre protocole : on laisse le lecteur gérer
            if (code >= 400) return false;
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[256];
                return in.read(buf) > 0;
            }
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
