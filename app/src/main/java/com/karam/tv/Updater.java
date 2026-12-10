package com.karam.tv;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Vérifie la dernière version sur GitHub Releases et l'installe depuis l'appli. */
final class Updater {

    static final String BASE = "https://github.com/talentsroad-afk/karam-tv/releases/download/latest/";

    interface Callback {
        void onUpdateAvailable(String versionName);
    }

    private Updater() {}

    /** @param upToDate appelé si aucune mise à jour (peut être null). */
    static void check(Activity activity, Callback cb, Runnable upToDate) {
        new Thread(() -> {
            try {
                String json = new String(get(BASE + "version.json"), StandardCharsets.UTF_8);
                Matcher code = Pattern.compile("\"versionCode\"\\s*:\\s*(\\d+)").matcher(json);
                Matcher name = Pattern.compile("\"versionName\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
                if (code.find() && Integer.parseInt(code.group(1)) > BuildConfig.VERSION_CODE) {
                    String v = name.find() ? name.group(1) : code.group(1);
                    activity.runOnUiThread(() -> cb.onUpdateAvailable(v));
                } else if (upToDate != null) {
                    activity.runOnUiThread(upToDate);
                }
            } catch (Exception ignored) {
                // pas de réseau ou pas de version.json : on ignore
            }
        }).start();
    }

    static void install(Activity a) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Autorise Karam TV à installer des applis, puis réessaie",
                    Toast.LENGTH_LONG).show();
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) {
                // certains téléviseurs n'ont pas cet écran
            }
            return;
        }
        Toast.makeText(a, "Téléchargement de la mise à jour…", Toast.LENGTH_LONG).show();
        new Thread(() -> {
            try {
                File dir = new File(a.getCacheDir(), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Dossier inaccessible");
                File apk = new File(dir, "KaramTV.apk");
                try (OutputStream out = new FileOutputStream(apk)) {
                    out.write(get(BASE + "KaramTV.apk"));
                }
                Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", apk);
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                a.runOnUiThread(() -> a.startActivity(i));
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a, "Échec de la mise à jour : " + e.getMessage(),
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private static byte[] get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(60_000);
        c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                return bos.toByteArray();
            }
        } finally {
            c.disconnect();
        }
    }
}
