package pl.ciastek;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Przypomnienia o miejscu: rozumienie zdań i zapytania do mapy OpenStreetMap. Bez Androida, więc da się to testować. */
final class Miejsca {
    private static final String BEDE = "(?:będę|wejdę|pójdę|dojdę|wrócę|przyjdę|zajdę|pojadę|dojadę|dotrę|znajdę się)\\s+(?:już |znowu |akurat )?(?:w|we|do|na|przy|koło|obok)\\s+";
    /** Co powiedział, jak się nazywa, filtr mapy. */
    private static final String[][] ZNANE = {
            {"sklep\\S*|spożywcz\\S*|market\\S*|supermarke\\S*|zakup\\S*", "sklep", "[\"shop\"~\"^(supermarket|convenience|grocery|general)$\"]"},
            {"biedron\\S*", "Biedronka", "[\"name\"~\"biedronka\",i]"}, {"lidl\\S*", "Lidl", "[\"name\"~\"^lidl\",i]"},
            {"żab\\S*|zab\\S*", "Żabka", "[\"name\"~\"^[żŻ]abka\",i]"}, {"dino\\S*", "Dino", "[\"name\"~\"^dino\\\\b\",i][\"shop\"]"},
            {"kaufland\\S*", "Kaufland", "[\"name\"~\"kaufland\",i]"}, {"auchan\\S*|oszo\\S*", "Auchan", "[\"name\"~\"auchan\",i]"},
            {"carrefour\\S*|karf\\S*", "Carrefour", "[\"name\"~\"carrefour\",i]"}, {"aldi\\S*", "Aldi", "[\"name\"~\"^aldi\",i]"},
            {"netto", "Netto", "[\"name\"~\"^netto\",i]"}, {"stokrot\\S*", "Stokrotka", "[\"name\"~\"stokrotka\",i]"},
            {"lewiatan\\S*", "Lewiatan", "[\"name\"~\"lewiatan\",i]"}, {"delikates\\S*", "Delikatesy", "[\"name\"~\"delikatesy\",i]"},
            {"rossman\\S*|rosman\\S*", "Rossmann", "[\"name\"~\"rossmann\",i]"}, {"hebe", "Hebe", "[\"name\"~\"^hebe\",i]"}, {"pepco", "Pepco", "[\"name\"~\"pepco\",i]"},
            {"action", "Action", "[\"name\"~\"^action\",i][\"shop\"]"}, {"castoram\\S*", "Castorama", "[\"name\"~\"castorama\",i]"},
            {"leroy\\S*( merlin\\S*)?", "Leroy Merlin", "[\"name\"~\"leroy\",i]"}, {"ikea|ikei|ikeę", "IKEA", "[\"name\"~\"^ikea\",i]"},
            {"media ?mar\\S*", "MediaMarkt", "[\"name\"~\"media ?markt\",i]"}, {"media ?ex?sper\\S*|media ?expert\\S*", "Media Expert", "[\"name\"~\"media ?expert\",i]"},
            {"empik\\S*", "Empik", "[\"name\"~\"empik\",i]"}, {"decathlon\\S*|dekatlon\\S*", "Decathlon", "[\"name\"~\"decathlon\",i]"},
            {"mcdonald\\S*|mak\\S{0,2}|makdonald\\S*", "McDonald's", "[\"name\"~\"mcdonald\",i]"}, {"apte\\S*", "apteka", "[\"amenity\"=\"pharmacy\"]"},
            {"piekar\\S*", "piekarnia", "[\"shop\"=\"bakery\"]"}, {"stacj\\S*( (paliw|benzynow)\\S*)?", "stacja paliw", "[\"amenity\"=\"fuel\"]"},
            {"paczkom\\S*", "paczkomat", "[\"amenity\"=\"parcel_locker\"]"}, {"poczt\\S*|poczcie", "poczta", "[\"amenity\"=\"post_office\"]"},
            {"bankom\\S*", "bankomat", "[\"amenity\"=\"atm\"]"}, {"fryzjer\\S*", "fryzjer", "[\"shop\"=\"hairdresser\"]"}};

    /** {miejsce tak, jak powiedział, co przypomnieć} albo null. */
    static String[] prosba(String oryg) {
        String t = oryg.trim().replaceAll("[.!]+$", "");
        Matcher m = Pattern.compile("(?iu)(?:.{0,20}\\s)?(?:jak|gdy|kiedy)\\s+(?:już )?" + BEDE + "(.+?)[,\\s]+(?:to\\s+)?(?:przypomnij|przypomnisz|powiedz)(?: mi)?[,\\s]+(.+)").matcher(t);
        if (m.matches()) return new String[]{czysto(m.group(1)), Kiedy.tresc(m.group(2))};
        m = Pattern.compile("(?iu)(?:.{0,20}\\s)?(?:przypomnij|przypomnisz)(?: mi)?\\s+(.+?)[,\\s]+(?:jak|gdy|kiedy)\\s+(?:już )?" + BEDE + "(.+)").matcher(t);
        if (m.matches()) return new String[]{czysto(m.group(2)), Kiedy.tresc(m.group(1))};
        m = Pattern.compile("(?iu)przypomnij(?: mi)? w miejscu ([^:]{2,40}):\\s*(.+)").matcher(t);
        return m.matches() ? new String[]{czysto(m.group(1)), Kiedy.tresc(m.group(2))} : null;
    }

    private static String czysto(String s) { return s.replaceAll("[\\t\\n|]+", " ").replaceAll("(?iu)^(jakimś|jakiejś|jakiegoś|tym|najbliższym|najbliższej)\\s+", "").replaceAll("[\\s,]+$", "").trim(); }

    /** {nazwa, filtr mapy}. Zapisane miejsca mają filtr "@szerokość,długość". Zapisane: "nazwa TAB lat,lon". */
    static String[] znajdz(String miejsce, List<String> zapisane) {
        String k = Tekst.male(miejsce).trim();
        for (String z : zapisane) {
            String[] c = z.split("\t");
            if (c.length == 2 && rdzen(k).equals(rdzen(Tekst.male(c[0])))) return new String[]{c[0], "@" + c[1]};
        }
        for (String[] z : ZNANE) if (k.matches("(" + z[0] + ")( .{0,15})?")) return new String[]{z[1], z[2]};
        if (k.matches("(dom|domu|szkoł\\S*|prac\\S*|babci\\S*|tut\\S*|siebie)")) return null;            // to trzeba najpierw zapisać
        String r = k.replaceAll("[^\\p{L}\\d ]", "").trim();
        if (r.length() < 3) return null;
        r = r.length() > 5 ? r.substring(0, r.length() - 2) : r;
        return new String[]{miejsce, "[\"name\"~\"" + r + "\",i]"};
    }

    /** "domu" i "dom", "szkole" i "szkoła" to to samo miejsce. */
    static String rdzen(String s) {
        s = s.trim();
        return s.startsWith("dom") && s.length() < 7 ? "dom" : s.startsWith("szko") ? "szko" : s.startsWith("prac") ? "prac" : s.length() > 5 ? s.substring(0, s.length() - 2) : s;
    }

    /** Pozycja jest zaokrąglona do około kilometra, żeby serwer mapy nie dostał dokładnego miejsca. */
    static String zapytanie(String filtr, double lat, double lon) {
        return String.format(Locale.ROOT, "[out:json][timeout:25];nwr%s(around:4000,%.2f,%.2f);out center 400;", filtr, lat, lon);
    }

    static List<double[]> punkty(String json) {
        List<double[]> l = new ArrayList<>();
        Matcher m = Pattern.compile("\"lat\"\\s*:\\s*(-?[\\d.]+)\\s*,\\s*\"lon\"\\s*:\\s*(-?[\\d.]+)").matcher(json);
        while (m.find()) l.add(new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))});
        return l;
    }

    static double metry(double lat1, double lon1, double lat2, double lon2) {
        double x = Math.toRadians(lon2 - lon1) * Math.cos(Math.toRadians((lat1 + lat2) / 2)), y = Math.toRadians(lat2 - lat1);
        return Math.sqrt(x * x + y * y) * 6371000;
    }

    /** Jedno przypomnienie w jednej linii: id TAB rodzaj TAB kiedy TAB nazwa TAB filtr TAB treść TAB stan. */
    static final class Wpis {
        long id, kiedy;
        /** "czas" albo "miejsce" */
        String rodzaj = "czas", nazwa = "-", filtr = "-", tresc = "", stan = "czeka";

        static Wpis z(String linia) {
            String[] c = linia.split("\t");
            if (c.length != 7) return null;
            try {
                Wpis w = new Wpis();
                w.id = Long.parseLong(c[0]);
                w.rodzaj = c[1];
                w.kiedy = Long.parseLong(c[2]);
                w.nazwa = c[3];
                w.filtr = c[4];
                w.tresc = c[5];
                w.stan = c[6];
                return w;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        String linia() { return id + "\t" + rodzaj + "\t" + kiedy + "\t" + nazwa + "\t" + filtr + "\t" + tresc + "\t" + stan; }
        boolean czeka() { return stan.equals("czeka"); }
        boolean miejsce() { return rodzaj.equals("miejsce"); }
    }

    static List<Wpis> wpisy(List<String> linie) {
        List<Wpis> l = new ArrayList<>();
        for (String s : linie) {
            Wpis w = Wpis.z(s);
            if (w != null) l.add(w);
        }
        return l;
    }
}
