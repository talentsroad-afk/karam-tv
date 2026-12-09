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

/** Télécharge, met en cache et parse les playlists iptv-org. Gère aussi les favoris. */
final class PlaylistRepo {

    static final String BASE = "https://iptv-org.github.io/iptv/";

    static final String[] LABELS = {
            "★ Favoris", "Maroc", "Arabe", "Français", "Infos", "Sport",
            "Films", "Enfants", "Documentaires", "Musique", "Toutes les chaînes"
    };
    static final String[] PATHS = {
            null, "countries/ma.m3u", "languages/ara.m3u", "languages/fra.m3u",
            "categories/news.m3u", "categories/sports.m3u", "categories/movies.m3u",
            "categories/kids.m3u", "categories/documentary.m3u", "categories/music.m3u",
            "index.m3u"
    };
    static final int FAVORITES = 0;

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

    void load(String path, Callback cb) {
        io.execute(() -> {
            List<Channel> cached = memory.get(path);
            if (cached != null) {
                main.post(() -> cb.onResult(cached, false));
                return;
            }
            File file = new File(ctx.getFilesDir(), path.replace('/', '_'));
            try {
                download(BASE + path, file);
                List<Channel> list = parseFile(file);
                memory.put(path, list);
                main.post(() -> cb.onResult(list, false));
            } catch (Exception e) {
                if (file.exists()) {
                    try {
                        List<Channel> list = parseFile(file);
                        main.post(() -> cb.onResult(list, true));
                        return;
                    } catch (Exception ignored) {
                        // on tombe sur l'erreur ci-dessous
                    }
                }
                String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                main.post(() -> cb.onError(msg));
            }
        });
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

    /** @return true si la chaîne a été ajoutée, false si elle a été retirée. */
    boolean toggleFavorite(Channel c) {
        boolean added;
        if (favorites.remove(c.url) != null) {
            added = false;
        } else {
            favorites.put(c.url, c);
            added = true;
        }
        saveFavorites();
        return added;
    }

    private void loadFavorites() {
        String raw = prefs.getString("favorites", "");
        for (String line : raw.split("\n")) {
            if (line.isEmpty()) continue;
            Channel c = Channel.deserialize(line);
            if (c != null) favorites.put(c.url, c);
        }
    }

    private void saveFavorites() {
        StringBuilder sb = new StringBuilder();
        for (Channel c : favorites.values()) sb.append(c.serialize()).append('\n');
        prefs.edit().putString("favorites", sb.toString()).apply();
    }
}
