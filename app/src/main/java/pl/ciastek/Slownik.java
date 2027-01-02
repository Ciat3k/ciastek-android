package pl.ciastek;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Poprawia słowa źle odczytane z ekranu: "Rozwalteś" to "Rozwaliłeś". Rusza tylko te, których po polsku nie ma. Te same zasady co w lektor.py. */
final class Slownik {
    private static final String[] PODOBNE = {"iltjłfí", "oceaęóąćdhb", "rpnmvuńk", "gqyj", "zsżźś"};
    private static final Set<String> KONCOWKI = new HashSet<>(Arrays.asList("by byś my mi nie ci ją na go mu ty bym byście aby ta to te li ny wy ne ach cie cię a i u o w z".split(" ")));
    private static final String OBCE = "àèìòùåøæâîêôûëïșțöäüšžčđỷýÂÎÊÔÛËÏȘȚÖÄÜŠŽČÝậạăệẹěėñňőōỏớộọāēıħřťďľĺğűů", ZA_OBCE = "aeiouaóeaieoueistóąuśżćdyyAIEOUEISTÓĄUŚŻĆYąąąęęęęńńóóóóóóaeihrtdłlguu";

    private final Map<String, Integer> miejsce = new HashMap<>(300_000);
    private final Map<String, String> zOgonkami = new HashMap<>(90_000);      // bez ogonków -> najczęstsze takie słowo, gdy ma ogonki

    Slownik(BufferedReader r) throws IOException {
        for (String w; (w = r.readLine()) != null; ) {
            if (w.startsWith("#") || w.isEmpty()) continue;
            miejsce.put(w, miejsce.size());
            String b = bez(w);
            if (!b.equals(w)) zOgonkami.putIfAbsent(b, w);
        }
    }

    private static String bez(String s) {
        char[] z = s.toCharArray();
        for (int i = 0; i < z.length; i++) {
            int n = "ąćęłńóśźżéö".indexOf(z[i]);
            if (n >= 0) z[i] = "acelnoszzeo".charAt(n);
        }
        return new String(z);
    }

    static String bezObcych(String s) {
        char[] z = s.toCharArray();
        for (int i = 0; i < z.length; i++) {
            int n = OBCE.indexOf(z[i]);
            if (n >= 0) z[i] = ZA_OBCE.charAt(n);
        }
        return new String(z);
    }

    boolean zna(String s) { return miejsce.containsKey(s); }
    private int nr(String s) { return miejsce.getOrDefault(s, 9_999_999); }

    /** To słowo albo takie samo z brakującymi ogonkami. Ogonka, który widać, nigdy nie zdejmuje. */
    private String ogonki(String s) {
        String lepsze = zOgonkami.get(bez(s));
        for (int i = 0; lepsze != null && i < s.length(); i++) if (s.charAt(i) != lepsze.charAt(i) && s.charAt(i) > 127 && !("źż".indexOf(s.charAt(i)) >= 0 && "źż".indexOf(lepsze.charAt(i)) >= 0)) lepsze = null;
        if (!miejsce.containsKey(s)) return lepsze;
        return lepsze != null && s.length() > 2 && (nr(lepsze) + 1) * 20L < nr(s) ? lepsze : s;      // "byly" też bywa w napisach, ale "były" dużo częściej
    }

    private String czesc(String s, boolean ostro) {
        String w = ogonki(s);
        if (w == null) return null;
        int m = nr(w);
        if (w.length() == 1) return "iwzoau".contains(w) && !ostro ? w : null;
        return m < (w.length() < 4 ? ostro ? 150 : w.endsWith("ć") ? 3000 : 400 : w.length() == 4 ? 3000 : 60_000) ? w : null;
    }

    /** Zwykłe polskie słowo, a nie rzadkie ani nazwisko. */
    boolean czeste(String s) { return nr(s) < 20_000; }
    boolean zwykle(String s) { return nr(s) < 2500; }

    /** "ł" najczęściej wychodzi jako "t" albo "l", także kilka razy w jednym słowie. */
    private String zEl(String s) {
        List<Integer> gdzie = new ArrayList<>();
        for (int i = 0; i < s.length() && gdzie.size() < 5; i++) if ("tlf".indexOf(s.charAt(i)) >= 0) gdzie.add(i);
        String naj = null;
        for (int maska = 1; maska < 1 << gdzie.size(); maska++) {
            StringBuilder w = new StringBuilder(s);
            for (int b = 0; b < gdzie.size(); b++) if ((maska >> b & 1) == 1) w.setCharAt(gdzie.get(b), 'ł');
            naj = lepsze(naj, w.toString());
        }
        for (int i : gdzie) if (s.charAt(i) == 't') naj = lepsze(naj, s.substring(0, i) + "łt" + s.substring(i + 1));
        return naj;
    }

    private String lepsze(String naj, String w) {
        String o = ogonki(w);
        return o != null && nr(o) < (naj == null ? 250_000 : nr(naj)) ? o : naj;
    }

    private static final String[][] PARY = {{"rm", "m"}, {"nm", "m"}, {"rn", "m"}, {"rń", "ń"}, {"rn", "n"}, {"łt", "ł"}, {"tł", "ł"}, {"łl", "ł"}, {"lł", "ł"}, {"h", "ł"}, {"ł", "h"}, {"ii", "i"}, {"lj", "j"}, {"il", "ł"}, {"vv", "w"}, {"wv", "w"}, {"zv", "z"}, {"ll", "l"}, {"śś", "ś"}};
    private static final String LITERY = "aąbcćdeęfghijklłmnńoóprsśtuwyzźż";

    /** "pozamiatarmy", "dobze", "Nech": dwie litery zamiast jednej albo jedna zgubiona. */
    private String literowka(String s) {
        String naj = null;
        for (String[] p : PARY) for (int i = s.indexOf(p[0]); i >= 0; i = s.indexOf(p[0], i + 1)) {
            String w = ogonki(s.substring(0, i) + p[1] + s.substring(i + p[0].length()));
            if (w != null && nr(w) < (naj == null ? 100_000 : nr(naj))) naj = w;
        }
        if (naj != null) return naj;
        for (int i = 0; i <= s.length(); i++) for (char c : LITERY.toCharArray()) {
            String w = s.substring(0, i) + c + s.substring(i);
            if (nr(w) < (naj == null ? 4000 : nr(naj))) naj = w;
        }
        return naj;
    }

    private static final Set<String> PRZEDROSTKI = new HashSet<>(Arrays.asList("po pod prze przy nad od na za do wy roz bez ob".split(" ")));
    private static final Map<String, String> SKLEJONE = new HashMap<>();
    static {
        for (String s : "aty=a ty;aco=a co;onim=o nim;oniej=o niej;znim=z nim;znimi=z nimi;znią=z nią;wnim=w nim;wgrę=w grę;wogóle=w ogóle;ijestem=i jestem;toma=to ma;tonie=to nie;ito=i to;ico=i co;ajak=a jak;ale=ale;lle=ile;iest=jest;cheę=chcę;choę=chcę;sip=się;sle=się;sięo=się;slę=się;nle=nie;ldę=idę;poco=po co;pojco=po co;naprawdą=naprawdę;lo=i o;le=ile;anie=a nie;sa=są;wasnie=właśnie;waśnie=właśnie;wiaśnie=właśnie;wiasnie=właśnie;własnie=właśnie;sięe=się;coš=coś".split(";"))
            SKLEJONE.put(s.substring(0, s.indexOf('=')), s.substring(s.indexOf('=') + 1));
    }

    private String jednaLitera(String s) {
        String naj = null;
        int ile = 30_000;
        for (int i = 0; i < s.length(); i++) for (String g : PODOBNE) {
            if (g.indexOf(s.charAt(i)) < 0) continue;
            for (char d : g.toCharArray()) {
                String w = s.substring(0, i) + d + s.substring(i + 1);
                if (nr(w) < ile) {
                    ile = nr(w);
                    naj = w;
                }
            }
        }
        return naj;
    }

    /** Poprawione małe słowo albo null, gdy nie wiadomo, co to jest. */
    String slowo(String s) {
        String w = ogonki(s), l = s.length() > 2 ? zEl(s) : null;
        if (zna(s) && s.length() > 2 && nr(s) > 40_000) {            // "dobze" też bywa w cudzych napisach
            String k = literowka(s);
            if (k != null && nr(k) * 150L < nr(s) && (l == null || nr(k) < nr(l))) return k;
        }
        if (w != null) return l != null && (nr(l) + 1) * (zna(s) ? 40L : 1L) < nr(w) ? l : w;
        if (l != null) return l;
        if (s.length() > 3 && (w = literowka(s)) != null) return w;
        String naj = null;
        int ile = Integer.MAX_VALUE;
        for (int i = 1; i < s.length(); i++) {
            String a = czesc(s.substring(0, i), false), b = czesc(s.substring(i), false);
            if (a == null || b == null || KONCOWKI.contains(b) && !(a.endsWith("ć") && b.matches("mu|go|ją|mi|ci")) && !(b.equals("o") && a.length() > 4 && a.matches(".*([ea]m|ć|my)")) || PRZEDROSTKI.contains(a) && nr(b) > 7000 || a.length() + b.length() < 4 || Math.max(a.length(), b.length()) < 3 && Math.min(a.length(), b.length()) < 2) continue;
            int n = nr(a) + nr(b) + (Math.min(a.length(), b.length()) == 1 ? 300 : 0);
            if (n < ile) {
                ile = n;
                naj = a + " " + b;
            }
        }
        if (naj == null && s.length() < 9) for (int i = 2; i < s.length() - 2; i++) {       // spacja odczytana jako litera
            String a = czesc(s.substring(0, i), true), b = czesc(s.substring(i + 1), true);
            if (a != null && b != null && nr(a) + nr(b) < ile) {
                ile = nr(a) + nr(b);
                naj = a + " " + b;
            }
        }
        if (naj != null) return naj;
        if (s.length() > 4) {
            w = jednaLitera(s);
            if (w != null) return w;
            for (int i = 1; i < 4; i++) {                            // sklejone i jeszcze z błędem
                if (s.length() - i < 6) break;
                String a = czesc(s.substring(0, i), i > 1), b = jednaLitera(s.substring(i));
                if (a != null && b != null) return a + " " + b;
            }
        }
        return null;
    }

    private static final Pattern SLOWO = Pattern.compile("([^\\p{L}\\p{N}]*)([\\p{L}\\p{N}]{2,})([^\\p{L}\\p{N}]*)");

    /** znane[0] = false, gdy w linijce zostało słowo, którego nie ma w słowniku. */
    String popraw(String tekst, boolean[] znane) {
        if (tekst.equals(tekst.toUpperCase(Tekst.PL))) return tekst;
        tekst = tekst.replaceAll("(?<![\\p{L}\\p{N}])2 ?(?=(?:jest|to|nie|się|ty|on|ona|ja)(?!\\p{L}))", "że ");
        StringBuilder o = new StringBuilder();
        boolean poczatek = true;
        for (String s : tekst.split("\\s+")) {
            Matcher m = SLOWO.matcher(s);
            if (m.matches()) {
                String r = bezObcych(m.group(2));
                if (r.matches(".*\\d.*") && r.matches(".*\\p{L}.*")) {
                    String l = r.replace('0', 'o').replace('1', 'l').replace('8', 'e').replace('9', 'e').replace('5', 's'), l2 = l;
                    for (char z : "żźz".toCharArray()) if (nr(l2.toLowerCase(Tekst.PL)) > nr(l.replace('2', z).toLowerCase(Tekst.PL))) l2 = l.replace('2', z);
                    l = l2;
                    if (nr(l.toLowerCase(Tekst.PL)) < 20_000) r = l;
                    else znane[0] = false;
                }
                if (r.matches("\\p{L}+")) {
                    boolean duza = Character.isUpperCase(r.charAt(0));
                    String male = r.toLowerCase(Tekst.PL);
                    String bezPierwszej = male.substring(1);
                    if (duza && male.length() > 3 && "zwoi".indexOf(male.charAt(0)) >= 0 && !zna(male) && !Wymowa.znane(male)
                            && (Wymowa.znane(bezPierwszej) || nr(bezPierwszej) < 20_000)) {      // "ZWaynem", "Waktach"
                        r = r.charAt(0) + " " + r.substring(1);
                    } else if (!duza || poczatek) {         // w środku zdania duża litera to imię
                        boolean tonie = male.equals("tonie") && !poczatek;       // "statek tonie" jest dobrze
                        String w = SKLEJONE.containsKey(male) && !tonie ? SKLEJONE.get(male) : slowo(male);
                        if (w != null && !w.replace(" ", "").equals(male) && zEl(male) == null && !bez(w).equals(bez(male))) znane[0] = false;      // zgadnięte, więc lepiej spojrzeć drugi raz
                        if (w == null) znane[0] = false;
                        else r = duza ? w.substring(0, 1).toUpperCase(Tekst.PL) + w.substring(1) : w;
                    }
                }
                s = m.group(1) + r + m.group(3);
            }
            poczatek = s.matches(".*[.?!…:-][^\\p{L}\\p{N}]*");
            o.append(o.length() > 0 ? " " : "").append(s);
        }
        return o.toString();
    }

    /** Im więcej liter w znanych słowach, tym lepszy odczyt. */
    double ocena(String tekst) {
        double o = 0;
        for (String s : Napisy.slowa(tekst)) o += zna(s) ? s.length() + .5 : -1.5 * s.length();
        return o;
    }
}
