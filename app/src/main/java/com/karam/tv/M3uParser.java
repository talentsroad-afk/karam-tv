package com.karam.tv;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parseur M3U compatible avec le format iptv-org (#EXTINF + #EXTVLCOPT). */
final class M3uParser {

    private static final Pattern ATTR = Pattern.compile("([a-zA-Z0-9-]+)=\"([^\"]*)\"");

    private M3uParser() {}

    static List<Channel> parse(BufferedReader reader) throws IOException {
        List<Channel> out = new ArrayList<>();
        String name = null, logo = null, group = null, ua = null, ref = null;
        String line;
        while ((line = reader.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty()) continue;

            if (line.startsWith("#EXTINF")) {
                name = displayName(line);
                logo = group = ua = ref = null;
                Matcher m = ATTR.matcher(line);
                while (m.find()) {
                    String key = m.group(1).toLowerCase();
                    String val = m.group(2);
                    switch (key) {
                        case "tvg-logo": logo = val; break;
                        case "group-title": group = val; break;
                        case "http-user-agent": ua = val; break;
                        case "http-referrer": ref = val; break;
                        default: break;
                    }
                }
            } else if (line.startsWith("#EXTVLCOPT:")) {
                String opt = line.substring("#EXTVLCOPT:".length());
                if (opt.startsWith("http-user-agent=")) ua = opt.substring("http-user-agent=".length());
                else if (opt.startsWith("http-referrer=")) ref = opt.substring("http-referrer=".length());
            } else if (!line.startsWith("#")) {
                if (name != null) out.add(new Channel(name, line, logo, group, ua, ref));
                name = logo = group = ua = ref = null;
            }
        }
        return out;
    }

    /** Le nom est après la virgule qui suit le dernier attribut entre guillemets. */
    private static String displayName(String extinf) {
        int lastQuote = extinf.lastIndexOf('"');
        int comma = extinf.indexOf(',', Math.max(lastQuote, 0));
        return comma >= 0 ? extinf.substring(comma + 1).trim() : "Sans nom";
    }
}
