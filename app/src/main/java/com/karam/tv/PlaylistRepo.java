package com.karam.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Télécharge, met en cache, fusionne les playlists. Gère favoris et liste perso. */
final class PlaylistRepo {

    static final String BASE = "https://iptv-org.github.io/iptv/";

    /** Liste en cours de lecture, partagée avec PlayerActivity. */
    static List<Channel> nowPlaying = Collections.emptyList();

    interface Callback {
        void onResult(List<Channel> channels, boolean fromCache);
        void onError(String message);
    }

    private static PlaylistRepo instance;

    static synchronized PlaylistRepo get(Context ctx) {
        if (instance == null) instance = new PlaylistRepo(ctx.getApplicationContext());
        return instance;
    }

    private final Context ctx;
    private final SharedPreferences prefs;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, List<Channel>> memory = new HashMap<>();
    private final LinkedHashMap<String, Channel> favorites = new LinkedHashMap<>();

    private PlaylistRepo(Context ctx) {
        this.ctx = ctx;
        this.prefs = ctx.getSharedPreferences("karamtv", Context.MODE_PRIVATE);
        loadFavorites();
    }

    SharedPreferences prefs() {
        return prefs;
    }

    String customUrl() {
        return prefs.getString("customUrl", "");
    }

    void setCustomUrl(String url) {
        prefs.edit().putString("customUrl", url).apply();
        io.execute(() -> memory.remove(url));
    }

    void load(Category category, Callback cb) {
        final List<String> urls = new ArrayList<>();
        if (Category.CUSTOM.equals(category.id)) {
            urls.add(customUrl());
        } else {
            for (String p : category.paths) urls.add(p.startsWith("http") ? p : BASE + p);
        }
        final boolean sort = category.isMerged();
        final boolean withSnrt = "ma".equals(category.id) || "nilesat".equals(category.id);

        io.execute(() -> {
            LinkedHashMap<String, Channel> merged = new LinkedHashMap<>();
            if (withSnrt) for (Channel c : Official.snrt()) merged.put(c.url, c);
            boolean anyCache = false;
            int ok = 0;
            String lastError = "Erreur réseau";
            for (String url : urls) {
                try {
                    Result r = fetch(url);
                    ok++;
                    anyCache |= r.fromCache;
                    for (Channel c : r.list) {
                        if (!merged.containsKey(c.url)) merged.put(c.url, c);
                    }
                } catch (Exception e) {
                    lastError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                }
            }
            List<Channel> list = bestQuality(new ArrayList<>(merged.values()));
            if (sort) Collections.sort(list, (a, b) -> a.name.compareToIgnoreCase(b.name));
            if (ok == 0) {
                final String msg = lastError;
                main.post(() -> cb.onError(msg));
            } else {
                final boolean cached = anyCache;
                main.post(() -> cb.onResult(list, cached));
            }
        });
    }

    private static final java.util.regex.Pattern RES = java.util.regex.Pattern.compile("(\\d{3,4})p");

    /** Quand une chaîne existe en plusieurs qualités (480p, 720p, 1080p…), on garde la meilleure. */
    static List<Channel> bestQuality(List<Channel> in) {
        LinkedHashMap<String, Channel> best = new LinkedHashMap<>();
        for (Channel c : in) {
            String key = c.name.replaceAll("\\(.*?\\)|\\[.*?\\]", "").replaceAll("(?i)\\b(hd|fhd|uhd|4k|sd)\\b", "")
                    .toLowerCase().replaceAll("[^\\p{L}\\p{N}]", "");
            if (key.isEmpty()) key = c.url;
            Channel prev = best.get(key);
            if (prev == null || quality(c) > quality(prev)) best.put(key, c);
        }
        return new ArrayList<>(best.values());
    }

    private static int quality(Channel c) {
        if (Official.is(c)) return 99999;   // le direct officiel SNRT passe avant les copies
        java.util.regex.Matcher m = RES.matcher(c.name);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (c.name.matches("(?i).*\\b(fhd|uhd|4k)\\b.*")) return 1080;
        return c.name.matches("(?i).*\\bhd\\b.*") ? 720 : 0;
    }

    private static final class Result {
        final List<Channel> list;
        final boolean fromCache;

        Result(List<Channel> list, boolean fromCache) {
            this.list = list;
            this.fromCache = fromCache;
        }
    }

    /** À appeler uniquement depuis le thread io. */
    private Result fetch(String url) throws Exception {
        List<Channel> mem = memory.get(url);
        if (mem != null) return new Result(mem, false);
        File file = new File(ctx.getFilesDir(), "pl_" + Integer.toHexString(url.hashCode()) + ".m3u");
        try {
            download(url, file);
            List<Channel> list = parseFile(file);
            memory.put(url, list);
            return new Result(list, false);
        } catch (Exception e) {
            if (file.exists()) return new Result(parseFile(file), true);
            throw e;
        }
    }

    private static void download(String url, File dest) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(30_000);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            File tmp = new File(dest.getPath() + ".tmp");
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
            if (!tmp.renameTo(dest)) throw new Exception("Écriture du cache impossible");
        } finally {
            c.disconnect();
        }
    }

    private static List<Channel> parseFile(File f) throws Exception {
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            return M3uParser.parse(r);
        }
    }

    // ---- Favoris ----

    List<Channel> favorites() {
        return new ArrayList<>(favorites.values());
    }

    boolean isFavorite(Channel c) {
        return favorites.containsKey(c.url);
    }

    /** @return true si ajoutée, false si retirée. */
    boolean toggleFavorite(Channel c) {
        boolean added;
        if (favorites.remove(c.url) != null) {
            added = false;
        } else {
            favorites.put(c.url, c);
            added = true;
        }
        StringBuilder sb = new StringBuilder();
        for (Channel f : favorites.values()) sb.append(f.serialize()).append('\n');
        prefs.edit().putString("favorites", sb.toString()).apply();
        return added;
    }

    private void loadFavorites() {
        String raw = prefs.getString("favorites", "");
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) continue;
            Channel c = Channel.deserialize(line);
            if (c != null) favorites.put(c.url, c);
        }
        for (String line : prefs.getString("recents", "").split("\n")) {
            if (line.isEmpty()) continue;
            Channel c = Channel.deserialize(line);
            if (c != null) recents.put(c.url, c);
        }
    }

    // ---- Récentes (30 dernières chaînes regardées, la plus récente en premier) ----

    private final LinkedHashMap<String, Channel> recents = new LinkedHashMap<>();

    List<Channel> recents() {
        return new ArrayList<>(recents.values());
    }

    void addRecent(Channel c) {
        LinkedHashMap<String, Channel> next = new LinkedHashMap<>();
        next.put(c.url, c);
        for (Channel r : recents.values()) {
            if (next.size() >= 30) break;
            if (!next.containsKey(r.url)) next.put(r.url, r);
        }
        recents.clear();
        recents.putAll(next);
        StringBuilder sb = new StringBuilder();
        for (Channel r : recents.values()) sb.append(r.serialize()).append('\n');
        prefs.edit().putString("recents", sb.toString()).apply();
    }
}
