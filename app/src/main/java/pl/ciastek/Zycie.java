package pl.ciastek;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Nastrój, poziomy, stroje, zagadywanie i gry. Te same zasady, co w zycie.py na komputerze. Bez Androida. */
final class Zycie {
    /** klucz, jak o nim mówi użytkownik, od poziomu, mianownik, biernik */
    static final Object[][] STROJE = {{"muszka", "muszk\\S+", 2, "muszka", "muszkę"}, {"szalik", "szalik\\S*", 3, "szalik", "szalik"},
            {"ciemne", "(ciemne |przeciwsłoneczne )?okular\\S+( przeciwsłoneczne)?", 4, "ciemne okulary", "ciemne okulary"},
            {"korona", "koron\\S+", 6, "korona", "koronę"},
            {"impreza", "(imprezow\\S+ |urodzinow\\S+ )?(czapeczk\\S+|kapelusz\\S*)( imprezow\\S+| urodzinow\\S+)?", 8, "imprezowy kapelusz", "imprezowy kapelusz"}};
    private static final String[] TEKSTY = {"Zagramy? Powiedz: kamień, papier, nożyce.", "Myślę o liczbie od 1 do 100. Powiedz: zgadnij liczbę.",
            "Robię sobie salto dla formy.", "Ciekawe, czy piksele mają smak.", "Jak masz chwilę, powiedz: quiz. Mam dobre pytania.",
            "Policzyłem dziś wszystkie swoje kawałki czekolady. Dwanaście.", "Pamiętaj o łyku wody. Ja nie mogę, bo rozmięknę."};
    private final Random los = new Random();
    int punkty, dzisPunkty;
    double humor = 65, energia = 80, nuda = 20;
    long kiedy;
    String stroj = "", urodziny = "", dzis = "";
    final List<Long> zagadal = new ArrayList<>();

    static Zycie z(String s, long teraz) {
        Zycie z = new Zycie();
        z.kiedy = teraz;
        String[] c = s.split(";", -1);
        if (c.length == 10) try {
            z.punkty = Integer.parseInt(c[0]);
            z.humor = Double.parseDouble(c[1]);
            z.energia = Double.parseDouble(c[2]);
            z.nuda = Double.parseDouble(c[3]);
            z.kiedy = Long.parseLong(c[4]);
            z.stroj = c[5];
            z.urodziny = c[6];
            z.dzis = c[7];
            z.dzisPunkty = Integer.parseInt(c[8]);
            for (String t : c[9].split(",")) if (!t.isEmpty()) z.zagadal.add(Long.parseLong(t));
        } catch (NumberFormatException ignored) { /* uszkodzony zapis: od nowa */ }
        return z;
    }

    String zapis() {
        List<String> l = new ArrayList<>();
        for (long t : zagadal) l.add("" + t);
        return punkty + ";" + humor + ";" + energia + ";" + nuda + ";" + kiedy + ";" + stroj + ";" + urodziny + ";" + dzis + ";" + dzisPunkty + ";" + String.join(",", l);
    }

    int poziom() { return 1 + (int) Math.sqrt(punkty / 15.0); }

    void minelo(long teraz, boolean spi) {
        double h = Math.max(0, Math.min(24, (teraz - kiedy) / 3_600_000.0));
        kiedy = teraz;
        energia = zakres(energia + h * (spi ? 9 : -3), 5);
        nuda = zakres(nuda + h * (spi ? 1 : 6), 0);
        humor += (62 - humor) * Math.min(1, h / 12);
    }

    private static double zakres(double x, double od) { return Math.max(od, Math.min(100, x)); }

    /** Zwraca tekst, gdy wskoczył nowy poziom. */
    String zdarzenie(String co, String data) {
        int[] p = co.equals("rozmowa") ? new int[]{2, 1, -8} : co.equals("pochwala") ? new int[]{3, 8, -4} : co.equals("przykro") ? new int[]{0, -10, 0}
                : co.equals("gra") ? new int[]{4, 3, -30} : new int[]{1, 4, -3};
        if (!dzis.equals(data)) {
            dzis = data;
            dzisPunkty = 0;
        }
        int ile = Math.min(p[0], Math.max(0, 60 - dzisPunkty)), przed = poziom();
        punkty += ile;
        dzisPunkty += ile;
        humor = zakres(humor + p[1], 0);
        nuda = zakres(nuda + p[2], 0);
        if (poziom() == przed) return "";
        for (Object[] s : STROJE) if ((Integer) s[2] == poziom()) return "Mam poziom " + poziom() + "! Nowy strój: " + s[3] + ". Powiedz: załóż " + s[4];
        return "Mam poziom " + poziom() + "!";
    }

    String mina() { return humor < 22 ? "zly" : humor < 38 ? "smutny" : humor > 82 ? "wesoly" : ""; }

    String jakSieCzujesz() {
        String h = humor > 82 ? "świetnie" : humor > 55 ? "dobrze" : humor > 35 ? "tak sobie" : "kiepsko";
        List<String> d = new ArrayList<>();
        if (energia < 25) d.add("chce mi się spać");
        if (nuda > 70) d.add("trochę się nudzę, zagramy w coś?");
        return "Mam się " + h + (d.isEmpty() ? "" : ", ale " + String.join(" i ", d)) + ". Poziom " + poziom() + ", do następnego brakuje "
                + (15 * poziom() * poziom() - punkty) + " punktów";
    }

    /** {zdarzenie, odpowiedź} albo null. */
    String[] reakcja(String k) {
        if (k.matches("(jesteś |ale (ty )?jesteś )?(super|świetny|najlepszy|kochany|mądry|genialny|słodki|uroczy)( ciastek| ciastku)?"
                + "|(dobry|dobra robota|brawo|świetna robota)( ciastek| ciastku)?|(kocham|lubię|uwielbiam) cię( ciastku)?"))
            return new String[]{"pochwala", losowy("Aż mi czekolada mięknie!", "Dzięki, staram się!", "Miło to słyszeć!", "Od razu lepiej się świeci!")};
        if (k.matches("(jesteś |ale (ty )?jesteś )?(głupi|beznadziejny|brzydki|do niczego|okropny|do bani)( ciastek| ciastku)?|(nie lubię|nienawidzę) cię"))
            return new String[]{"przykro", losowy("Auć, okruszek mi odpadł. Powiedz, co poprawić", "No dobra, przyjmuję. Co zrobiłem źle?")};
        if (k.matches("(głaszczę|głaskam|pogłaszczę|przytulam) cię|(głask|przytul)(as|anie|asek)?( głask)?"))
            return new String[]{"glask", losowy("Mmm, ciepło!", "Uważaj, bo się pokruszę ze szczęścia!")};
        return null;
    }

    private String losowy(String... t) { return t[los.nextInt(t.length)]; }

    static String sezon(LocalDate d, String urodziny) {
        int md = d.getMonthValue() * 100 + d.getDayOfMonth();
        if (urodziny.equals(d.getDayOfMonth() + "." + d.getMonthValue()) || md == 1231 || md == 101) return "impreza";
        return md == 1030 || md == 1031 ? "dynia" : "";
    }

    static String urodziny(String k) {
        String[] mies = "stycz lut mar kwie maj czerw lip sierp wrze paźdz listop grud".split(" ");
        Matcher m = Pattern.compile("(?<!\\d)(\\d{1,2})[. ]+(\\d{1,2}|\\p{L}+)").matcher(k);
        if (!m.find()) return "";
        int mc = 0;
        if (m.group(2).matches("\\d+")) mc = Integer.parseInt(m.group(2));
        else for (int i = 0; i < 12; i++) if (m.group(2).startsWith(mies[i])) mc = i + 1;
        try {
            LocalDate d = LocalDate.of(2024, mc, Integer.parseInt(m.group(1)));
            return d.getDayOfMonth() + "." + mc;
        } catch (DateTimeException e) {
            return "";
        }
    }

    /** Tekst do dymka albo "". Rzadko, z długimi przerwami i nigdy z pretensjami. */
    String zagadnij(long teraz, int ileDziennie, List<String> dziennik, LocalDate dzien) {
        zagadal.removeIf(t -> teraz - t > 86_400_000L);
        if (zagadal.size() >= ileDziennie || (!zagadal.isEmpty() && teraz - zagadal.get(zagadal.size() - 1) < 3 * 3_600_000L)) return "";
        zagadal.add(teraz);
        if (urodziny.equals(dzien.getDayOfMonth() + "." + dzien.getMonthValue())) return "Wszystkiego najlepszego! Dziś Twoje urodziny, więc założyłem kapelusz!";
        if (dzien.getMonthValue() == 12 && dzien.getDayOfMonth() == 31) return "Ostatni dzień roku! Jakie masz postanowienie? Moje: nie kruszyć.";
        if (!dziennik.isEmpty() && los.nextDouble() < .35) {
            String[] w = dziennik.get(los.nextInt(dziennik.size())).split(": ", 2);
            if (w.length == 2) return "Wspomnienie z " + w[0] + ": " + w[1];
        }
        return energia < 20 ? "Ziew. Zdrzemnę się chwilę." : TEKSTY[los.nextInt(TEKSTY.length)];
    }

    /** Kamień, papier, nożyce albo zgadywanie liczby. */
    static final class Gra {
        private final Random los = new Random();
        private static final String KOMENDA = "(otwórz|włącz|wyłącz|zamknij|idź|puść|zrób|powiedz|jaka|jaki|która|ile|głośniej|ciszej|pokaż|schowaj|załóż|quiz)( .*)?";
        final boolean liczba;
        int cel = 1 + new Random().nextInt(100), od = 1, doo = 100, ruchy, ty, ja;
        boolean koniec;

        Gra(boolean liczba) { this.liczba = liczba; }

        String start() { return liczba ? "Mam liczbę od 1 do 100. Zgaduj!" : "Do dwóch wygranych. Mów: kamień, papier albo nożyce!"; }

        /** null = to nie było do gry. */
        String odpowiedz(String k) {
            if (k.matches("(koniec|kończę|dość|przerwij|nie chcę)( gry| grać)?|poddaję się")) {
                koniec = true;
                return "Dobra, koniec gry" + (liczba ? ". Miałem " + cel : "");
            }
            if (liczba) {
                int n = Tekst.liczba(k), slow = k.split(" ").length;
                if (n < 0) return slow <= 2 && !k.matches(KOMENDA) ? "Nie dosłyszałem, powiedz tylko liczbę" : null;
                if (slow > 5) return "Powiedz samą liczbę, bo nie wiem, która jest strzałem";
                if (n < od || n > doo) return "Słyszę " + n + ", a to na pewno nie to. Szukaj od " + od + " do " + doo;
                ruchy++;
                koniec = n == cel;
                if (n < cel) od = n + 1;
                else doo = n - 1;
                return koniec ? "Tak! " + cel + ". Zgadłeś za " + ruchy + ". razem" : n + "? " + (n < cel ? "Więcej!" : "Mniej!");
            }
            int on = k.contains("kamie") ? 0 : k.contains("papier") ? 1 : k.contains("nożyc") ? 2 : -1, moj = los.nextInt(3);
            if (on < 0) return k.split(" ").length <= 2 && !k.matches(KOMENDA) ? "Nie dosłyszałem. Kamień, papier czy nożyce?" : null;
            String nazwa = new String[]{"Kamień", "Papier", "Nożyce"}[moj];
            if (on == moj) return "Też " + Tekst.male(nazwa) + "! Remis, jeszcze raz";
            boolean wygral = Math.floorMod(on - moj, 3) == 1;
            if (wygral) ty++;
            else ja++;
            koniec = ty > 1 || ja > 1;
            return nazwa + ". " + (koniec ? wygral ? "Wygrałeś " + ty + " do " + ja + "! Gratulacje" : "Wygrałem " + ja + " do " + ty + "! Rewanż?"
                    : "Punkt dla " + (wygral ? "Ciebie" : "mnie") + ". Dalej!");
        }
    }
}
