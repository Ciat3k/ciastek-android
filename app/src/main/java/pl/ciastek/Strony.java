package pl.ciastek;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Strony, których nazwę wystarczy powiedzieć, i rozpoznawanie adresów takich jak "onet kropka pl". */
final class Strony {
    private static final Map<String, String> ZNANE = new HashMap<>();
    static {
        String[] s = {"github", "github.com", "git hub", "github.com", "gmail", "mail.google.com", "dysk google", "drive.google.com",
                "mapy google", "maps.google.com", "youtube", "youtube.com", "facebook", "facebook.com", "messenger", "messenger.com",
                "instagram", "instagram.com", "tiktok", "tiktok.com", "twitter", "x.com", "reddit", "reddit.com", "discord", "discord.com/app",
                "twitch", "twitch.tv", "kick", "kick.com", "netflix", "netflix.com", "spotify", "open.spotify.com",
                "wikipedia", "pl.wikipedia.org", "claude", "claude.ai", "chatgpt", "chatgpt.com", "chat gpt", "chatgpt.com",
                "gemini", "gemini.google.com", "ai studio", "aistudio.google.com", "allegro", "allegro.pl", "olx", "olx.pl",
                "amazon", "amazon.pl", "aliexpress", "pl.aliexpress.com", "temu", "temu.com", "vinted", "vinted.pl", "x kom", "x-kom.pl",
                "media expert", "mediaexpert.pl", "ceneo", "ceneo.pl", "fiverr", "fiverr.com", "roblox", "roblox.com",
                "steam", "store.steampowered.com", "epic games", "store.epicgames.com", "modrinth", "modrinth.com",
                "curseforge", "curseforge.com", "minecraft wiki", "minecraft.wiki", "librus", "portal.librus.pl", "filmweb", "filmweb.pl",
                "onet", "onet.pl", "wp", "wp.pl", "interia", "interia.pl", "canva", "canva.com"};
        for (int i = 0; i < s.length; i += 2) ZNANE.put(s[i], s[i + 1]);
    }
    static final Pattern WPROST = Pattern.compile("(?:na )?(?:(?:tę|ta|moją|internetową) )*(?:stron\\S+|witryn\\S+)(?: internetow\\S+)?\\s+(.+)");

    private Strony() {}

    /** Adres bez https albo null. */
    static String adres(String opis) {
        opis = opis.toLowerCase(Tekst.PL).trim().replaceAll("\\s+kropka\\s+|\\s*\\.\\s+", ".").replaceFirst("^https?://", "").replaceAll("[ .!?/]+$", "");
        Matcher m = Pattern.compile("(?:[\\p{L}\\d][\\p{L}\\d-]*\\.)+\\p{L}{2,}(?:/\\S*)?").matcher(opis);
        if (m.matches()) return opis;
        if (ZNANE.containsKey(opis)) return ZNANE.get(opis);
        double naj = .85;
        String wynik = null;
        for (Map.Entry<String, String> e : ZNANE.entrySet()) {
            if (e.getKey().length() < 4 || opis.split(" ").length > e.getKey().split(" ").length) continue;
            double o = Tekst.podobienstwo(opis, e.getKey());
            if (o >= naj) {
                naj = o;
                wynik = e.getValue();
            }
        }
        return wynik;
    }
}
