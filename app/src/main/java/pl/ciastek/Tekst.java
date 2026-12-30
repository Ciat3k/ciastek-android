package pl.ciastek;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Praca na tekście: liczby, czas, podobieństwo nazw, imię Ciastka i kawałki JSON-a. Bez Androida. */
final class Tekst {
    private Tekst() {}

    static final Locale PL = new Locale("pl", "PL");
    private static final List<String> IMIONA = Arrays.asList(
            "ciastek", "ciastku", "ciastko", "ciastka", "ciastem", "ciasto", "ciacho", "ciastki", "ciastkiem", "ciasteczko", "ciasne");
    private static final List<String> WSTEPY = Arrays.asList(
            "hej", "ej", "no", "okej", "dobra", "cześć", "słuchaj", "a", "to");

    static final class Czas {
        final int sekundy;
        final String reszta;
        Czas(int sekundy, String reszta) { this.sekundy = sekundy; this.reszta = reszta; }
    }

    private static final Map<String, Double> LICZBY = new HashMap<>();
    static {
        String[] male = ("zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć dziesięć jedenaście dwanaście "
                + "trzynaście czternaście piętnaście szesnaście siedemnaście osiemnaście dziewiętnaście").split(" ");
        for (int i = 0; i < male.length; i++) LICZBY.put(male[i], (double) i);
        String[] duze = ("dwadzieścia trzydzieści czterdzieści pięćdziesiąt sześćdziesiąt siedemdziesiąt "
                + "osiemdziesiąt dziewięćdziesiąt").split(" ");
        for (int i = 0; i < duze.length; i++) LICZBY.put(duze[i], 20.0 + 10 * i);
        LICZBY.put("jedną", 1.0);
        LICZBY.put("jedna", 1.0);
        LICZBY.put("dwie", 2.0);
        LICZBY.put("sto", 100.0);
        LICZBY.put("pół", 0.5);
        LICZBY.put("półtorej", 1.5);
        LICZBY.put("półtora", 1.5);
    }

    static String male(String s) { return s.toLowerCase(PL); }

    /** Czy tytuł naprawdę występuje w tekście. Krótkie tytuły, jak "To", niczego nie dowodzą. */
    static boolean jestTytul(String tytul, String tekst) {
        String t = " " + golo(tytul) + " ", w = " " + golo(tekst) + " ";
        if (t.trim().length() < 5) return false;
        String zlepek = t.replace(" ", "");
        return w.contains(t) || zlepek.length() >= 8 && w.contains(" " + zlepek + " ");      // hashtag, np. #foxterandmax
    }

    private static final Pattern WZMIANKA = Pattern.compile("(?iu)\\b(guy|girl|dude|actor|actress|person|man|woman|lady|kid|he|she|aktor\\S*|facet|gość|typ|babka|laska|on|ona|ten|ta|to)\\b.{0,40}\\b(from|z)\\b"
            + "|\\b(podcast|song|soundtrack|music|piosenk\\S*|muzyk\\S*|nuta|better than|lepsz\\S* niż|like in|jak w)\\b");

    /** Czy któryś z wierszy po prostu podaje tytuł: sam albo z paroma słowami. Wzmianka o aktorze się nie liczy. */
    static boolean podanyTytul(String tytul, String wiersze) {
        int ile = 0;
        for (String w : wiersze.split("\n")) {
            if (!jestTytul(tytul, w) || WZMIANKA.matcher(w).find()) continue;
            if (golo(w).split(" ").length - golo(tytul).split(" ").length <= 5) return true;
            ile++;
        }
        return ile >= 2;
    }

    private static final Pattern SLUCHAJ = Pattern.compile("(?:włącz |zacznij |wejdź w |przejdź w |ustaw |naucz się )?tryb\\S* (?:cichego )?słuchani\\S*(?: włącz)?|(?:po ?słuchaj|wysłuchaj) mnie(?: (?:teraz|chwilę|tylko|po prostu|przez chwilę))*"
            + "|(?:tylko |po prostu )+(?:mnie )?(?:po)?słuchaj(?: mnie)?(?: (?:i )?nic nie mów)?|(?:po)?słuchaj(?: mnie)? (?:i |ale )?nic nie mów|nic nie mów,? (?:i )?tylko (?:mnie )?(?:po)?słuchaj(?: mnie)?|chcę się (?:komuś )?wygadać|muszę się (?:komuś )?wygadać");
    private static final Pattern PO_SLUCHANIU = Pattern.compile("(?:koniec|wyłącz|zakończ|skończ)(?: tryb\\S*)?(?: cichego)? słuchani\\S*|możesz (?:już |teraz )*(?:mówić|gadać|się odezwać|odezwać się)|(?:już )?(?:odezwij się|mów już)|(?:to|już) (?:już )?wszystko|(?:już )?skończyłem|(?:już )?skończyłam");
    private static final Pattern OPINIA = Pattern.compile("(?:i |no i |to )?(?:co|jak) (?:ty )?(?:o tym |na to )?(?:myślisz|sądzisz|uważasz|powiesz)(?: o tym| na to)?|(?:i |no i )?co ty na to|(?:i )?co mi (?:radzisz|poradzisz|doradzisz)");

    /** Tryb słuchania: "wlacz", a gdy już trwa: "koniec", "opinia" (pyta, co Ciastek o tym myśli), "polecenie" (zaczął od imienia) albo "" (mówi dalej). */
    static String sluchanie(String t, boolean trwa) {
        String k = male(t).replaceAll("[,.!?]", " ").replaceAll("\\s+", " ").trim();
        String bez = k.replaceFirst("^(?:(?:ej|hej|no|dobra|okej) )*ciast(?:ek|ku) ", "");
        if (!trwa) return SLUCHAJ.matcher(bez).matches() ? "wlacz" : "";
        if (PO_SLUCHANIU.matcher(bez).matches()) return "koniec";
        if (OPINIA.matcher(bez).matches()) return "opinia";
        return bez.equals(k) ? "" : "polecenie";
    }

    /** Czy pytanie po słuchaniu dotyczy tego, co przed chwilą mówił. Tylko wtedy nagranie trafia do AI. */
    static boolean oTymCoMowil(String k) {
        return male(k).matches(".*\\b(myślisz|sądzisz|uważasz|poradź|radzisz|poradzisz|doradź|rad[aęy]|o tym|na to|mówiłem|mówiłam|opowiadałem|opowiadałam|słyszałeś|streść|podsumuj|zrozumiałeś|zapamiętałeś)\\b.*");
    }

    /** Skleja nagrania (WAV 16 kHz, mono, nagłówek 44 bajty) w jedno. Gdy za długie, zostaje koniec. */
    static byte[] sklej(List<byte[]> nagrania, int najwyzej) {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        byte[] naglowek = null;
        for (byte[] w : nagrania) if (w != null && w.length > 44) {
            if (naglowek == null) naglowek = Arrays.copyOf(w, 44);
            else b.write(new byte[9600], 0, 9600);                   // 0,3 sekundy ciszy
            b.write(w, 44, (w.length - 44) & ~1);
        }
        if (naglowek == null) return null;
        byte[] d = b.toByteArray();
        if (d.length > najwyzej) d = Arrays.copyOfRange(d, d.length - (najwyzej & ~1), d.length);
        byte[] o = Arrays.copyOf(naglowek, 44 + d.length);
        System.arraycopy(d, 0, o, 44, d.length);
        for (int i = 0; i < 4; i++) {
            o[4 + i] = (byte) (36 + d.length >> 8 * i);
            o[40 + i] = (byte) (d.length >> 8 * i);
        }
        return o;
    }

    /** "co tak" -> "tak", "no nie" -> "nie", reszta -> "". */
    static String takNie(String k) {
        List<String> s = Arrays.asList(male(k).replaceAll("[,.!?]", " ").trim().split("\\s+"));
        if (s.size() > 4) return "";
        if (s.contains("nie") || s.contains("anuluj") || s.contains("zostaw")) return "nie";
        for (String x : s) if (Arrays.asList("tak", "jasne", "dawaj", "potwierdzam", "pewnie", "no", "okej", "wyłącz", "wyłączaj").contains(x)) return "tak";
        return "";
    }

    /** "masz wyłączyć komputer", "zgaś kompa" -> polecenie dla komputera albo "". */
    static String zasilaniePc(String k) {
        java.util.regex.Matcher m = Pattern.compile("(?:(?:masz|możesz|weź|proszę|chcę|żebyś|no|dobra|to|teraz|ciastek|ej|już|mi) )*(wyłącz\\S*|zgaś|zgasić|zamknij|zamknąć|zrestartuj|zrestartować|uruchom ponownie|zablokuj|zablokować)"
                + " (?:mi |mój |ten |swój |cały )*(?:komputer\\S*|komp|kompa|peceta|pc|windowsa)(?: (?:teraz|już|proszę|całkiem|całkowicie))*").matcher(male(k).replaceAll("[,.!?]", " ").replaceAll("\\s+", " ").trim());
        if (!m.matches()) return "";
        return m.group(1).startsWith("zablok") ? "zablokuj" : m.group(1).matches("zrestart.*|uruchom.*") ? "uruchom ponownie" : "wyłącz komputer";
    }

    private static String golo(String s) {
        return Normalizer.normalize(s.toLowerCase(PL).replace('ł', 'l'), Normalizer.Form.NFKD).replaceAll("\\p{M}", "").replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static Double liczbaSlowa(String s) {
        if (s.matches("\\d{1,6}")) return (double) Integer.parseInt(s);
        return LICZBY.get(s);
    }

    /** "pięćdziesiąt pięć" albo "55%" daje 55, a brak liczby daje -1. */
    static int liczba(String tekst) {
        double suma = 0;
        boolean jest = false;
        for (String s : tekst.replace('%', ' ').trim().split("\\s+")) {
            Double w = liczbaSlowa(s);
            if (w != null) { suma += w; jest = true; }
        }
        return jest ? (int) suma : -1;
    }

    /** "dwadzieścia pięć minut o pizzy" daje 1500 sekund i resztę "o pizzy". */
    static Czas czas(String tekst) {
        String[] slowa = tekst.trim().split("\\s+");
        double suma = 0, liczba = 0;
        boolean jest = false;
        int ostatnie = -1;
        for (int i = 0; i < slowa.length; i++) {
            Double w = liczbaSlowa(slowa[i]);
            if (w != null) { liczba += w; jest = true; continue; }
            int mnoznik = slowa[i].matches("s|sek|sekund[aęy]?") ? 1 : slowa[i].matches("min|minut[aęy]?") ? 60
                    : slowa[i].matches("godzin[aęy]?") ? 3600 : slowa[i].matches("kwadranse?") ? 900 : 0;
            if (mnoznik > 0) {
                suma += (jest ? liczba : 1) * mnoznik;
                liczba = 0;
                jest = false;
                ostatnie = i;
            }
        }
        String reszta = ostatnie < 0 ? "" : String.join(" ", Arrays.copyOfRange(slowa, ostatnie + 1, slowa.length));
        return new Czas((int) suma, reszta.replaceFirst("^(że|żeby|żebym|o)\\s+", ""));
    }

    static String opiszCzas(int s) {
        StringBuilder b = new StringBuilder();
        if (s >= 3600) b.append(s / 3600).append(" godz. ");
        if (s % 3600 >= 60) b.append(s % 3600 / 60).append(" min ");
        if (s % 60 > 0) b.append(s % 60).append(" sek.");
        return b.toString().trim();
    }

    private static final String[][] ZAPIS = {{"sch", "S"}, {"sh", "S"}, {"sz", "S"}, {"ch", "C"}, {"cz", "C"},
            {"ph", "f"}, {"ck", "k"}, {"qu", "kv"}, {"oo", "u"}, {"ou", "u"}, {"ee", "i"}, {"ea", "i"}, {"au", "a"},
            {"rz", "z"}, {"ie", "i"}, {"aj", "i"}, {"ej", "ei"}, {"ce", "se"}, {"ci", "si"}, {"cy", "si"}, {"c", "k"},
            {"w", "v"}, {"y", "i"}, {"x", "ks"}, {"th", "t"}, {"j", "i"}};

    /** Zapis zbliżony do wymowy, żeby "jutub" i "YouTube" albo "fejsbuk" i "Facebook" były blisko siebie. */
    static String brzmienie(String s) {
        s = Normalizer.normalize(s.toLowerCase(PL).replace('ł', 'l'), Normalizer.Form.NFKD).replaceAll("[^a-z0-9 ]", "");
        for (String[] z : ZAPIS) s = s.replace(z[0], z[1]);
        return s.replaceAll("(.)\\1+", "$1");
    }

    private static double podobne(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        int[] przed = new int[b.length() + 1], teraz = new int[b.length() + 1];
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++)
                teraz[j] = a.charAt(i - 1) == b.charAt(j - 1) ? przed[j - 1] + 1 : Math.max(przed[j], teraz[j - 1]);
            int[] t = przed;
            przed = teraz;
            teraz = t;
        }
        return 2.0 * przed[b.length()] / (a.length() + b.length());
    }

    /** Jak bardzo nazwa pasuje do tego, co usłyszano, od 0 do 1. */
    static double podobienstwo(String szukane, String nazwa) {
        String a = brzmienie(szukane).trim();
        String[] slowa = brzmienie(nazwa).trim().split("\\s+");
        String[] czego = a.split("\\s+");
        String zlaczone = a.replace(" ", "");
        double wynik = podobne(zlaczone, String.join("", slowa));
        if (zlaczone.length() >= 4)
            for (int i = 0; i + czego.length <= slowa.length; i++)
                wynik = Math.max(wynik, .97 * podobne(zlaczone,
                        String.join("", Arrays.copyOfRange(slowa, i, i + czego.length))));
        return wynik;
    }

    private static final Pattern OTWORZ = Pattern.compile("(?:(?:czy|możesz|mógłbyś|proszę|weź|chcę|żebyś|mi|teraz) )*"
            + "(?:otw[óo]rz\\S*|otwieraj|otwarł|włącz\\S*|uruch[oa]m\\S*|odpal\\S*|pokaż|wejdź|wejść|odwiedź|puść|zapuść|przejdź)"
            + "(?: mi| nam| teraz| proszę)*(?: na| w| do)?(?: aplikacj\\S+| apk\\S+| gr[ęe])?\\s+(.+?)(?: proszę| teraz| na telefonie)*");
    private static final Map<String, String> SKROTY = new HashMap<>();
    static {
        String[] s = {"tt", "tiktok", "te te", "tiktok", "tete", "tiktok", "ti ti", "tiktok", "tiktaka", "tiktok", "tik taka", "tiktok",
                "yt", "youtube", "jt", "youtube", "igrek te", "youtube", "ig", "instagram", "insta", "instagram", "instagrama", "instagram",
                "fb", "facebook", "ef be", "facebook", "fejs", "facebook", "fejsa", "facebook", "fejsbuk", "facebook", "fejsbuka", "facebook",
                "snap", "snapchat", "snapa", "snapchat", "snapy", "snapchat", "mess", "messenger", "messa", "messenger", "dc", "discord",
                "łotsap", "whatsapp", "łotsapa", "whatsapp", "łac ap", "whatsapp", "whatsappa", "whatsapp"};
        for (int i = 0; i < s.length; i += 2) SKROTY.put(s[i], s[i + 1]);
    }

    /** "odpal mi tt" -> "tiktok". null, gdy to nie prośba o otwarcie czegoś. */
    static String coOtworzyc(String k) {
        Matcher m = OTWORZ.matcher(k);
        if (!m.matches()) return null;
        String co = m.group(1).trim();
        return SKROTY.getOrDefault(co, co);
    }

    /** Czy każe Ciastkowi iść spać. "Nie mogę spać" i "o której mam iść spać" to zwykła rozmowa. */
    /** Zdania, które należą do nauczonych umiejętności, np. "dobranoc misiu". Ustawia to usługa. */
    static volatile java.util.function.Predicate<String> nieSpij = s -> false;

    static boolean spanie(String k) {
        if (male(k).contains("umiejętno") || nieSpij.test(male(k))) return false;
        List<String> s = Arrays.asList(male(k).replaceAll("[,.!?]", " ").trim().split("\\s+"));
        if (s.size() > 9) return false;
        for (String x : s) if (Arrays.asList("mogę", "chce", "chcę", "idę", "kładę", "miałem", "miałam", "powinienem", "powinnam", "której",
                "kiedy", "kto", "dlaczego", "czemu", "jak", "ile", "muszę", "lubię", "poszedł", "poszła", "nie", "mam").contains(x)) return false;
        for (String x : s) if (Arrays.asList("śpij", "zaśnij", "uśnij", "dobranoc", "zdrzemnij", "prześpij", "usypiaj", "zasypiaj").contains(x)) return true;
        int i = s.indexOf("spać");
        return i >= 0 && (s.size() <= 3 || s.contains("idź") || s.contains("idz") || s.contains("iść") || s.contains("możesz")
                || s.contains("wracaj") || s.contains("pora") || s.contains("czas") || s.contains("leć"));
    }

    /** To, co padło po imieniu, albo null, gdy imienia nie było. */
    static String poImieniu(String tekst, boolean wRozmowie) {
        String[] slowa = male(tekst).replace(",", " ").trim().split("\\s+");
        for (int i = 0; i < slowa.length; i++) {
            if (IMIONA.contains(slowa[i])) return String.join(" ", Arrays.copyOfRange(slowa, i + 1, slowa.length));
            if (wRozmowie && !WSTEPY.contains(slowa[i])) return null;
        }
        return null;
    }

    /** "mamy" -> "mamy", "mama"; "pawła" -> "paweł" i tak dalej. Kontakty są zapisane w mianowniku. */
    private static List<String> odmiany(String s) {
        List<String> l = new ArrayList<>();
        l.add(s);
        String[][] k = {{"y", "a"}, {"i", "a"}, {"i", "ia"}, {"a", ""}, {"ła", "eł"}, {"ka", "ek"}, {"ra", "er"}, {"tka", "tek"},
                {"ego", "y"}, {"ego", "i"}, {"iego", "i"}, {"ej", "a"}, {"iej", "a"}, {"ia", "ń"}, {"ćka", "ciek"}, {"szka", "szek"}};
        for (String[] x : k) if (s.length() > x[0].length() + 1 && s.endsWith(x[0])) l.add(s.substring(0, s.length() - x[0].length()) + x[1]);
        return l;
    }

    /** Jak bardzo nazwa kontaktu pasuje do odmienionego imienia, od 0 do 1. */
    static double pasujeOsoba(String kogo, String kontakt) {
        List<String> wersje = new ArrayList<>();
        wersje.add("");
        for (String s : male(kogo).trim().split("\\s+")) {
            List<String> nowe = new ArrayList<>();
            for (String w : wersje) for (String o : odmiany(s)) nowe.add((w + " " + o).trim());
            wersje = nowe.size() > 400 ? nowe.subList(0, 400) : nowe;
        }
        String n = male(kontakt).replaceAll("[^\\p{L}\\d ]", " ").replaceAll("\\s+", " ").trim();
        double naj = 0;
        for (String w : wersje) {
            if (n.equals(w)) return 1;
            if ((" " + n + " ").contains(" " + w + " ")) naj = Math.max(naj, .97);
            naj = Math.max(naj, .95 * podobienstwo(w, n));
        }
        return naj;
    }

    private static boolean rdzen(String[] slowa, String... rdzenie) {
        for (String s : slowa) for (String r : rdzenie) if (s.startsWith(r)) return true;
        return false;
    }

    /** "zamknij", "patrz" (tylko patrzy), "pytaj" (patrzy i odpowiada) albo null, gdy nie chodzi o ekran. */
    static String oczy(String k) {
        String t = male(k).replaceAll("[,.!?]", " ").trim();
        String[] s = t.split("\\s+");
        boolean ekran = rdzen(s, "ekran", "ekrań", "wyświetlacz"), oko = rdzen(s, "oczy", "oczu", "oczki");
        boolean patrzenie = rdzen(s, "zerk", "zerek", "spójrz", "spojrz", "spójż", "popatrz", "patrz", "obserw", "ogląd", "obejrz", "podgląd", "rzuć");
        if (oko && rdzen(s, "zamkn", "zamyk", "zasło", "wyłącz") || patrzenie && rdzen(s, "nie", "przesta", "skończ", "koniec")
                || t.contains("odwróć wzrok")) return "zamknij";
        if (oko && rdzen(s, "otw", "włącz")) return "patrz";
        if (!ekran) return null;
        boolean pyta = false;
        for (String x : s) pyta |= Arrays.asList("co", "czy", "powiedz", "przeczytaj", "opisz", "jak", "jaki", "jaka", "jakie", "gdzie", "ile",
                "kto", "dlaczego", "czemu", "pomóż", "wyjaśnij", "przetłumacz", "znajdź", "który", "która", "które").contains(x);
        if (patrzenie) return pyta ? "pytaj" : "patrz";
        return rdzen(s, "widz", "widać", "zobacz", "przeczyt", "opisz", "sprawdź", "przetłum") || t.matches("(a |no |to )?co (jest|mam|masz) .*") ? "pytaj" : null;
    }

    /** "włącz się", także trochę źle usłyszane, ale nigdy "wyłącz się". Po tym ukryty Ciastek wraca. */
    static boolean wracaj(String k) {
        String t = male(k).replaceAll("[,.!?]", " ").trim();
        String[] s = t.split("\\s+");
        if (s.length > 6 || rdzen(s, "wył", "nie")) return false;
        boolean imie = false;
        for (String x : s) imie |= IMIONA.contains(x);
        String bez = t.replaceAll("(^|\\s)(" + String.join("|", IMIONA) + "|hej|ej|no|dobra|już|teraz|możesz|proszę)(?=\\s|$)", " ").replaceAll("\\s+", " ").trim();
        if (bez.matches("(włącz|włączaj|włączyć|włącza|włączysz|łącz|obudź|pokaż) (się|sie)")) return true;
        return imie && bez.matches("wróć|wracaj|wstawaj|pobudka|chodź|chodź tu|gdzie jesteś|cześć|siema|dzień dobry");
    }

    /** Czy dwa rozpoznania mogą być tym samym nagraniem. Chroni przed tekstem, który nie ma z nim nic wspólnego. */
    static boolean toSamo(String a, String b) {
        String x = brzmienie(a).replace(" ", ""), y = brzmienie(b).replace(" ", "");
        return !x.isEmpty() && !y.isEmpty() && podobne(x, y) >= .42;
    }

    /** Komenda z dokładniejszego tekstu. Wiadomo już, że zdanie było do Ciastka, więc imienia może w nim nie być. */
    static String zPoprawki(String t) {
        String czysty = t.trim().replaceAll("[.!?]+$", "");
        String[] s = czysty.split("\\s+");
        if (s.length > 1 && male(s[s.length - 1]).matches("ciastek|ciastku")) return String.join(" ", Arrays.copyOf(s, s.length - 1)).replaceAll(",$", "");
        for (int i = 0; i < Math.min(3, s.length); i++) {
            String x = male(s[i]).replaceAll("[^\\p{L}]", "");
            if (IMIONA.contains(x)) return String.join(" ", Arrays.copyOfRange(s, i + 1, s.length));
            if (!WSTEPY.contains(x)) break;
        }
        return czysty;
    }

    private static final Pattern PROSTE = Pattern.compile("tak|nie|głośniej|ciszej|pauza|wstecz|wycisz|(włącz|wyłącz|zgaś) latarkę|"
            + "podskocz|zatańcz|która (jest )?godzina|idź spać|pulpit|(tak|nie) .{1,12}");

    /** Krótkie komendy, które mały model rozpoznaje dobrze, więc nie warto na nic czekać. */
    static boolean proste(String k) { return PROSTE.matcher(k).matches() || kupa(k); }

    /** Komendy, w których liczy się każde słowo, więc lepiej, żeby nagrania posłuchało AI. */
    static boolean swobodne(String k) {
        return Umiejetnosci.nauka(k) != null || k.matches("(zmień umiejętność|wyszukaj|szukaj|znajdź|zanotuj|zapisz|zapamiętaj|wpisz|kliknij|naciśnij|dotknij|zadzwoń|dzwoń|dodaj|odhacz|skreśl|"
                + "nawiguj|prowadź|przypomnij|minutnik|budzik|ustaw budzik|otwórz stronę|wejdź na stronę)( .*)?");
    }

    /** "mów głośniej", "mów na 50 procent", "twoja głośność na 80". Zwraca nową głośność albo -1, gdy nie o to chodzi. */
    static int glosnoscCiastka(String k, int teraz) {
        Matcher m = Pattern.compile("(?:ciastek )?(?:mów|gadaj|odzywaj się)(?: do mnie)?(?: trochę| dużo)? (głośniej|ciszej)(?: .{0,12})?").matcher(k);
        if (m.matches()) return Math.max(10, Math.min(250, teraz + (m.group(1).equals("ciszej") ? -1 : 1) * (k.contains("dużo") ? 60 : 30)));
        m = Pattern.compile("(?:mów|gadaj) (?:z głośnością |głośnością )?(?:na )(.+)|(?:ustaw )?(?:twoj\\S+|swoj\\S+) głośność (?:na )?(.+)|"
                + "(?:ustaw )?głośność (?:twojego głosu|swojego głosu|ciastka) (?:na )?(.+)").matcher(k);
        if (!m.matches()) return -1;
        int v = liczba(m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3));
        return v <= 0 ? -1 : Math.max(10, Math.min(250, v));
    }

    /** "ss", "zdjecie", "selfie" albo null. */
    static String zdjecie(String k) {
        String t = male(k).replaceAll("[,.!?]", " ").replaceAll("\\s+", " ").trim();
        String prosba = "(?:(?:możesz|proszę|weź|szybko|teraz|no|to|dobra) )*(?:zrób|zrobić|zrobisz|rób|cyknij|cyknąć|pstryknij|strzel|zrzuć|walnij|zapisz)?"
                + "(?: (?:mi|nam|sobie|mu|jej|im|teraz|proszę|szybko|szybkie|szybkiego|jakieś|jedno|ładne|tego|tu))*";
        if (t.matches(prosba + " ?(?:ss|s s|es es|eses|esesa|ssa|ss a|skrin\\S*|screen\\S*|zrzut(?: ekranu)?|zdjęcie ekranu|fotkę ekranu)(?: .{0,20})?")) return "ss";
        if (!t.matches(".*(zrób|zrobi|rób|cykn|pstrykn|strzel|walnij).*")) return null;
        if (t.matches(prosba + " (?:selfie|selfi|selfika|selfiaka|selfiacza)(?: .*)?") || t.matches(prosba + " (?:zdjęcie|fotkę) (?:przednim|z przodu|przednią).*")) return "selfie";
        return t.matches(prosba + " (?:zdjęcie|zdjęcia|zdjęć|fotkę|fotki|foto|fotę|fotografię)(?: .*)?") ? "zdjecie" : null;
    }

    /** Żart: "zesraj się" i "nie zesraj się", także źle usłyszane albo ocenzurowane gwiazdkami. */
    static boolean kupa(String k) {
        String t = male(k).replaceAll("[,.!?]", " ").replaceAll("\\s+", " ").trim();
        if (t.split(" ").length > 8) return false;
        return t.matches("(.* )?(ze ?sraj|ze ?srasz|ze ?srać|ze ?srał\\S*|ze ?sra|ze ?srań|ze ?sram|po ?sraj|sraj|z ?sraj|zesraj\\S*|z\\S?\\*+\\S*|s\\*+j?)( .*)?")
                || t.matches("(.* )?(zrób|walnij|strzel) (sobie )?(kupę|kupkę|klocka|kloca)( .*)?");
    }

    /** Czytanie na głos: "czytaj", "najwazniejsze", "dalej", "powtorz", "odnowa", "szybciej", "wolniej" albo null. */
    static String czytanie(String k) {
        String t = male(k).replaceAll("[,.!?]", " ").replaceAll("\\s+", " ").trim();
        if (t.matches("(czytaj |czytać )?(dalej|kontynuuj|wznów|wznów czytanie)( czytanie| czytać)?|kontynuuj czytanie")) return "dalej";
        if (t.matches("(powtórz|czytaj jeszcze raz|cofnij czytanie)( to| ostatnie| ostatnie zdanie| zdanie)?")) return "powtorz";
        if (t.matches("(czytaj|przeczytaj)( to)? od (nowa|początku)")) return "odnowa";
        if (t.matches("(czytaj |mów )?(trochę )?(szybciej|wolniej)")) return t.contains("szybciej") ? "szybciej" : "wolniej";
        if (t.matches(".*(notat|list[ęay]|zakup|pamięta|powiadomie|sms|wiadomoś).*")) return null;
        if (t.matches("(przeczytaj|czytaj|powiedz|daj)( mi)?( to)?( tylko)? (najważniejsze|skrót|w skrócie|streszczenie).*|(streść|streszcz|skróć)( mi)?( to| ekran| artykuł| ten| tę| stronę| tekst)?( .{0,20})?"))
            return "najwazniejsze";
        return t.matches("((możesz|możesz mi|proszę|weź) )?(przeczytaj|przeczytać|czytaj|poczytaj|czytać)( mi)?( to| ten| tę| tą| ta| cały| całą| całość| wszystko| ekran| z ekranu| na głos| tekst| artykuł| stronę| post| co jest na ekranie| proszę| teraz)*")
                ? "czytaj" : null;
    }

    /** Słowa sterujące w trakcie czytania: "stop", "pauza", "dalej", "powtórz", "szybciej", "wolniej" albo null. */
    static String sterowanie(String t) {
        for (String s : t.split("\\s+")) {
            if (s.matches("stop|przestań|wystarczy|cicho|stój")) return s;
            if (s.matches("pauza|powtórz|szybciej|wolniej")) return s;
        }
        return null;
    }

    /** "pomyśl dobrze: ..." i "rozwiąż ..." -> sama treść. null = zwykła rozmowa. */
    static String problem(String oryg) {
        Matcher m = Pattern.compile("(?iu)(?:(?:hej|no|dobra|weź|proszę|możesz) )*(?:pomyśl(?: teraz)? (?:dobrze|porządnie|mocno|dokładnie|głęboko|nad)|przemyśl(?: dobrze| dokładnie)?|"
                + "zastanów się (?:dobrze|porządnie|dokładnie|mocno)|rozkmiń|rozwiąż|rozwiązać|rozwiąż mi)(?: mi| to| jak| nad)?[\\s:,]*(.*)").matcher(oryg.trim());
        if (!m.matches()) return null;
        String co = m.group(1).replaceFirst("(?iu)^(?:taki |ten |złożony |trudny )*(?:problem|zadanie)[\\s:,]+(?=\\S)", "").trim();
        return co;
    }

    /** {opis, "zmiana" albo ""} dla "narysuj ..." i "zrób to samo, ale ...". null = nie chodzi o obrazek. */
    static String[] obrazek(String oryg, boolean jestPoprzedni) {
        String t = oryg.trim();
        Matcher m = Pattern.compile("(?iu)(?:(?:hej|no|dobra|weź|proszę|możesz|a teraz|teraz) )*(?:(?:narysuj|namaluj|narysować|namalować|naszkicuj)(?: mi)?(?: obrazek| obraz| rysunek)?"
                + "|(?:wygeneruj|stwórz|zrób|generuj|wygenerować|stworzyć|przygotuj)(?: mi)?(?: jakiś| jakąś| ładny| fajny)? (?:obrazek|obraz|rysunek|grafikę|ilustrację|tapetę))"
                + "(?: z| ze| jak| przedstawiający| na którym jest)?[\\s:,]+(.+)").matcher(t);
        if (m.matches()) return new String[]{m.group(1).trim(), ""};
        if (!jestPoprzedni) return null;
        m = Pattern.compile("(?iu)(?:(?:zrób|narysuj|namaluj) to samo[\\s,]*(?:ale|tylko|tylko że)?|(?:zmień|popraw|przerób) (?:ten |ostatni )?(?:obrazek|obraz|rysunek)[\\s,]*(?:tak żeby|żeby|na)?|"
                + "narysuj (?:go|ją|to) (?:jeszcze raz|inaczej))[\\s:,]*(.*)").matcher(t);
        return m.matches() ? new String[]{m.group(1).trim().isEmpty() ? "inna wersja tego samego" : m.group(1).trim(), "zmiana"} : null;
    }

    /** Co Ciastek ma zrobić. "" = samo imię albo powitanie, null = to nie do niego. */
    static String komenda(String t, boolean rozmowa, boolean spi) {
        String k = poImieniu(t, rozmowa), cale = male(t).trim();
        if (spanie(cale) && (k != null || rozmowa || !spi)) return "idź spać";
        if (k == null) return rozmowa ? cale : null;                 // w rozmowie imię nie jest potrzebne
        if (!k.isEmpty()) return k;
        String przed = cale.replaceFirst("\\s*\\S+$", "").trim();    // "odpal tiktoka ciastek": imię na końcu
        return przed.contains(" ") && !przed.matches("dzień dobry|dobry wieczór|no hej|no cześć") ? przed : "";
    }

    private static final Pattern STOP = Pattern.compile("(^|\\s)(stop|przestań|cicho|wystarczy|stój|cisza)(\\s|$)");

    /** Gdy Ciastek mówi, słyszy też sam siebie, więc wtedy trzeba powiedzieć też jego imię. */
    static boolean stop(String tekst, boolean mowi) {
        if (!STOP.matcher(tekst).find()) return false;
        for (String s : tekst.split("\\s+")) if (IMIONA.contains(s)) return true;
        return !mowi && tekst.trim().matches("(stop ?)+");             // "stój" czy "cicho" z filmu albo z telewizora to za mało
    }

    static String bezWstepu(String k) {
        return k.replaceFirst("^((dobra|dobrze|okej|no|to|weź|ej|hej|proszę|słuchaj|a|teraz) )+(?=\\S)", "");
    }

    // ----- JSON -----

    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c < 32) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    static final class Pole {
        final String wartosc;
        final boolean cale;
        Pole(String wartosc, boolean cale) { this.wartosc = wartosc; this.cale = cale; }
    }

    /** Wyciąga pole tekstowe, także z niedokończonego JSON-a. Zwraca null, gdy pola jeszcze nie ma. */
    static Pole pole(String json, String nazwa) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(nazwa) + "\"\\s*:\\s*\"").matcher(json);
        if (!m.find()) return null;
        StringBuilder b = new StringBuilder();
        for (int i = m.end(); i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '"') return new Pole(b.toString(), true);
            if (c != '\\') { b.append(c); continue; }
            if (++i >= json.length()) break;
            char d = json.charAt(i);
            if (d == 'u') {
                if (i + 4 >= json.length()) break;
                try { b.append((char) Integer.parseInt(json.substring(i + 1, i + 5), 16)); }
                catch (NumberFormatException e) { b.append('?'); }
                i += 4;
            } else b.append(d == 'n' ? '\n' : d == 't' ? '\t' : d == 'r' || d == 'b' || d == 'f' ? ' ' : d);
        }
        return new Pole(b.toString(), false);
    }

    static String wartosc(String json, String nazwa) {
        Pole p = pole(json, nazwa);
        return p == null ? "" : p.wartosc.trim();
    }

    /** Dokłada do listy zdania gotowe do wypowiedzenia i zwraca nową pozycję w tekście. */
    static int zdania(String tekst, int od, boolean cale, List<String> gotowe) {
        Matcher m = Pattern.compile("[.!?…]+(?=\\s)").matcher(tekst);
        while (true) {
            int start = od + (od == 0 ? 12 : 25);
            if (start >= tekst.length() || !m.find(start)) break;
            gotowe.add(tekst.substring(od, m.end()).trim());
            od = m.end();
        }
        if (cale && !tekst.substring(od).trim().isEmpty()) {
            gotowe.add(tekst.substring(od).trim());
            od = tekst.length();
        }
        return od;
    }

    static List<String> linie(String s) {
        List<String> l = new ArrayList<>();
        for (String x : s.split("\n")) if (!x.trim().isEmpty()) l.add(x.trim());
        return l;
    }
}
