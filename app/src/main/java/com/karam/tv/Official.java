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

    static final class Item {
        final String name;
        final String slug;

        Item(String name, String slug) {
            this.name = name;
            this.slug = slug;
        }

        String webUrl() {
            return SITE + slug;
        }

        Channel toChannel() {
            return new Channel(name, PREFIX + slug, "", "SNRT · officiel", "", "");
        }
    }

    private static final Item[] SNRT = {
            new Item("Al Aoula", "al-aoula"),
            new Item("Arryadia", ""),
            new Item("Athaqafia", "athaqafia"),
            new Item("Al Maghribia", "almaghribia"),
            new Item("Assadissa", "assadissa"),
            new Item("Tamazight", "tamazight"),
            new Item("Laâyoune TV", "laayoune"),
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
