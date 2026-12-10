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
        // 1) Autorisation « sources inconnues » pour Karam TV
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            new android.app.AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Autorisation nécessaire")
                    .setMessage("Pour se mettre à jour, Karam TV doit pouvoir installer des applis.\n\n"
                            + "Sur l'écran suivant, active Karam TV, puis reviens et relance la mise à jour.")
                    .setPositiveButton("Ouvrir les réglages", (d, w) -> openUnknownSources(a))
                    .setNegativeButton("Annuler", null)
                    .show();
            return;
        }

        // 2) Téléchargement avec progression
        android.app.ProgressDialog dialog = new android.app.ProgressDialog(a,
                android.R.style.Theme_Material_Dialog_Alert);
        dialog.setTitle("Mise à jour de Karam TV");
        dialog.setMessage("Téléchargement…");
        dialog.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        dialog.setMax(100);
        dialog.setCancelable(false);
        dialog.show();

        new Thread(() -> {
            try {
                File dir = new File(a.getCacheDir(), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new Exception("Dossier inaccessible");
                File apk = new File(dir, "KaramTV.apk");
                download(BASE + "KaramTV.apk", apk, pct -> a.runOnUiThread(() -> dialog.setProgress(pct)));
                a.runOnUiThread(() -> {
                    dialog.dismiss();
                    launchInstaller(a, apk);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    dialog.dismiss();
                    Toast.makeText(a, "Échec de la mise à jour : " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private static void launchInstaller(Activity a, File apk) {
        Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", apk);
        Intent[] attempts = {
                new Intent(Intent.ACTION_INSTALL_PACKAGE).setData(uri),
                new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive"),
        };
        for (Intent i : attempts) {
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                a.startActivity(i);
                return;
            } catch (Exception ignored) {
                // on essaie la méthode suivante
            }
        }
        Toast.makeText(a, "Impossible d'ouvrir l'installateur. Mets à jour via Downloader.",
                Toast.LENGTH_LONG).show();
    }

    private static void openUnknownSources(Activity a) {
        Intent[] attempts = {
                new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())),
                new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())),
                new Intent(Settings.ACTION_SECURITY_SETTINGS),
        };
        for (Intent i : attempts) {
            try {
                a.startActivity(i);
                return;
            } catch (Exception ignored) {
                // écran absent sur ce téléviseur, on essaie le suivant
            }
        }
        Toast.makeText(a, "Paramètres → Applications → Accès spécial → Installer des applis inconnues → Karam TV",
                Toast.LENGTH_LONG).show();
    }

    private interface Progress {
        void on(int percent);
    }

    private static void download(String url, File dest, Progress progress) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url + "?t=" + System.currentTimeMillis()).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(60_000);
        c.setUseCaches(false);
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            int total = c.getContentLength();
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[32 * 1024];
                int n;
                long read = 0;
                int last = -1;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    read += n;
                    if (total > 0) {
                        int pct = (int) (read * 100 / total);
                        if (pct != last) {
                            last = pct;
                            progress.on(pct);
                        }
                    }
                }
            }
        } finally {
            c.disconnect();
        }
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
