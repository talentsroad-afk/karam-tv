package com.karam.tv;

/** Une chaîne lue depuis une playlist M3U. */
public final class Channel {
    public final String name;
    public final String url;
    public final String logo;
    public final String group;
    public final String userAgent;
    public final String referrer;

    public Channel(String name, String url, String logo, String group, String userAgent, String referrer) {
        this.name = nz(name);
        this.url = nz(url);
        this.logo = nz(logo);
        this.group = nz(group).replace(";", " · ");
        this.userAgent = nz(userAgent);
        this.referrer = nz(referrer);
    }

    private static String nz(String s) {
        return s == null ? "" : s.trim();
    }

    /** Sérialisation simple pour les favoris (une ligne, champs séparés par des tabulations). */
    String serialize() {
        return clean(name) + "\t" + clean(url) + "\t" + clean(logo) + "\t" + clean(group)
                + "\t" + clean(userAgent) + "\t" + clean(referrer);
    }

    static Channel deserialize(String line) {
        String[] p = line.split("\t", -1);
        if (p.length < 6 || p[1].isEmpty()) return null;
        return new Channel(p[0], p[1], p[2], p[3], p[4], p[5]);
    }

    private static String clean(String s) {
        return s.replace('\t', ' ').replace('\n', ' ');
    }
}
