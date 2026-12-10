package com.karam.tv;

import android.app.Activity;
import android.content.Intent;

import java.util.ArrayList;
import java.util.List;

/**
 * Chaînes officielles de la SNRT (Al Aoula, Athaqafia…) : pas de flux libre public,
 * on les lit donc avec le lecteur officiel de snrtlive.ma, intégré en plein écran dans Karam TV.
 */
final class Official {

    static final String PREFIX = "official:snrt:";
    private static final String SITE = "https://www.snrtlive.ma/fr/";
    private static final String PLAYER = "https://snrt.player.easybroadcast.io/events/";

    static final class Item {
        final String name;
        final String slug;
        final String player;   // identifiant du lecteur officiel SNRT (EasyBroadcast)

        Item(String name, String slug, String player) {
            this.name = name;
            this.slug = slug;
            this.player = player;
        }

        /** Lecteur vidéo officiel seul (sans le reste du site) → lecture directe en plein écran. */
        String webUrl() {
            return player.isEmpty() ? SITE + slug : PLAYER + player;
        }

        Channel toChannel() {
            return new Channel(name, PREFIX + slug, "", "SNRT · direct officiel", "", "");
        }
    }

    private static final Item[] SNRT = {
            new Item("Al Aoula", "al-aoula", "73_aloula_w1dqfwm"),
            new Item("Athaqafia", "athaqafia", "73_arrabia_hthcj4p"),
            new Item("Al Maghribia", "almaghribia", "73_almaghribia_83tz85q"),
            new Item("Assadissa", "assadissa", "73_assadissa_7b7u5n1"),
            new Item("Tamazight", "tamazight", "73_tamazight_tccybxt"),
            new Item("Laâyoune TV", "laayoune", "73_laayoune_pgagr52"),
    };

    private Official() {}

    static boolean is(Channel c) {
        return c.url.startsWith(PREFIX);
    }

    static int count() {
        return SNRT.length;
    }

    static Item item(int i) {
        return SNRT[Math.max(0, Math.min(i, SNRT.length - 1))];
    }

    static List<Channel> snrt() {
        List<Channel> out = new ArrayList<>();
        for (Item it : SNRT) out.add(it.toChannel());
        return out;
    }

    static void open(Activity a, Channel c) {
        String slug = c.url.substring(PREFIX.length());
        int idx = 0;
        for (int i = 0; i < SNRT.length; i++) if (SNRT[i].slug.equals(slug) && SNRT[i].name.equals(c.name)) idx = i;
        a.startActivity(new Intent(a, WebPlayerActivity.class).putExtra(WebPlayerActivity.EXTRA_INDEX, idx));
    }
}
