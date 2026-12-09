package com.karam.tv;

/** Une catégorie = une ou plusieurs playlists iptv-org fusionnées. */
final class Category {

    static final String FAVORITES = "fav";
    static final String CUSTOM = "custom";

    final String id;
    final String label;
    final String[] paths;

    Category(String id, String label, String... paths) {
        this.id = id;
        this.label = label;
        this.paths = paths;
    }

    boolean isMerged() {
        return paths.length > 1;
    }

    private static final String[] ARAB_COUNTRIES = {
            "ma", "dz", "tn", "ly", "eg", "sd", "mr", "sa", "ae", "qa",
            "kw", "bh", "om", "ye", "jo", "lb", "sy", "iq", "ps"
    };

    private static String[] nilesat() {
        String[] p = new String[ARAB_COUNTRIES.length + 1];
        p[0] = "languages/ara.m3u";
        for (int i = 0; i < ARAB_COUNTRIES.length; i++) p[i + 1] = "countries/" + ARAB_COUNTRIES[i] + ".m3u";
        return p;
    }

    static final Category[] ALL = {
            new Category(FAVORITES, "★  Favoris"),
            new Category("nilesat", "🛰  Nilesat · Arabe", nilesat()),
            new Category("ma", "Maroc", "countries/ma.m3u"),
            new Category("dz", "Algérie", "countries/dz.m3u"),
            new Category("tn", "Tunisie", "countries/tn.m3u"),
            new Category("eg", "Égypte", "countries/eg.m3u"),
            new Category("sa", "Arabie saoudite", "countries/sa.m3u"),
            new Category("ae", "Émirats", "countries/ae.m3u"),
            new Category("qa", "Qatar", "countries/qa.m3u"),
            new Category("lb", "Liban", "countries/lb.m3u"),
            new Category("fr", "Français", "languages/fra.m3u"),
            new Category("news", "Infos", "categories/news.m3u"),
            new Category("sports", "Sport", "categories/sports.m3u"),
            new Category("movies", "Films", "categories/movies.m3u"),
            new Category("series", "Séries", "categories/series.m3u"),
            new Category("ent", "Divertissement", "categories/entertainment.m3u"),
            new Category("kids", "Enfants", "categories/kids.m3u"),
            new Category("docs", "Documentaires", "categories/documentary.m3u"),
            new Category("music", "Musique", "categories/music.m3u"),
            new Category("religious", "Religion", "categories/religious.m3u"),
            new Category("all", "🌍  Toutes", "index.m3u"),
            new Category(CUSTOM, "＋  Ma liste"),
    };

    static int indexOf(String id) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].id.equals(id)) return i;
        return -1;
    }
}
