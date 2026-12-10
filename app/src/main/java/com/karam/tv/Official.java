package com.karam.tv;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Chaînes officielles de la SNRT (Al Aoula, Arryadia…) : pas de flux libre public,
 * donc on ouvre l'appli officielle SNRT Live (ou son site) au lieu de lire un flux.
 */
final class Official {

    static final String PREFIX = "official:snrt:";
    private static final String SITE = "https://www.snrtlive.ma/fr/";

    private static final String[][] SNRT = {
            {"Al Aoula", "al-aoula"},
            {"Arryadia", ""},
            {"Athaqafia", "athaqafia"},
            {"Al Maghribia", "almaghribia"},
            {"Assadissa", "assadissa"},
            {"Tamazight", "tamazight"},
            {"Laâyoune TV", "laayoune"},
    };

    private Official() {}

    static boolean is(Channel c) {
        return c.url.startsWith(PREFIX);
    }

    static List<Channel> snrt() {
        List<Channel> out = new ArrayList<>();
        for (String[] s : SNRT) {
            out.add(new Channel(s[0], PREFIX + s[1], "", "SNRT · officiel (SNRT Live)", "", ""));
        }
        return out;
    }

    static void open(Activity a, Channel c) {
        // 1) L'appli SNRT Live installée sur la TV
        PackageManager pm = a.getPackageManager();
        String[] categories = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String cat : categories) {
            Intent probe = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(probe, 0)) {
                String label = String.valueOf(ri.loadLabel(pm)).toLowerCase(Locale.ROOT);
                String pkg = ri.activityInfo.packageName.toLowerCase(Locale.ROOT);
                if (label.contains("snrt") || pkg.contains("snrt")) {
                    Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(cat)
                            .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try {
                        a.startActivity(launch);
                        Toast.makeText(a, "Ouverture de SNRT Live → choisis " + c.name, Toast.LENGTH_LONG).show();
                        return;
                    } catch (Exception ignored) {
                        // on essaie la suite
                    }
                }
            }
        }
        // 2) Le site officiel
        String slug = c.url.substring(PREFIX.length());
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(SITE + slug)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        } catch (Exception ignored) {
            // pas de navigateur
        }
        // 3) Proposer d'installer SNRT Live
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=SNRT%20Live")));
        } catch (Exception e) {
            Toast.makeText(a, "Installe l'appli officielle « SNRT Live » pour regarder " + c.name,
                    Toast.LENGTH_LONG).show();
        }
    }
}
