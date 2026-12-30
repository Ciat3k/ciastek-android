package pl.ciastek;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Umiejętności, których nauczył go użytkownik: lista prostych kroków, nigdy kod programu. Bez Androida, więc da się to testować. */
final class Umiejetnosci {
    /** Tylko z takich klocków układa umiejętności. Klikania, pisania i usuwania celowo tu nie ma. Dzwonienie i tak zawsze pyta. */
    private static final Pattern KLOCKI = Pattern.compile("otwórz (?!oczy).+|wyszukaj .+|głośność (na )?\\d{1,3}|głośniej|ciszej|wycisz|pauza|następna|poprzednia|"
            + "budzik \\d{1,2}:\\d\\d|minutnik .+|przypomnij .+|zanotuj .+|dodaj do listy .+|co na liście|przeczytaj notatki|(włącz|wyłącz) latarkę|"
            + "pogoda|stan baterii|nawiguj do .+|zadzwoń do .+|zrób ss|pulpit|mów na \\d{1,3} procent|bądź (normalny|miły|sarkastyczny|szalony)|"
            + "podskocz|salto|zatańcz|pomachaj|zaśmiej się|pospaceruj|stój|pokaż się|schowaj się|idź spać", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    static final Pattern INFORMUJA = Pattern.compile("co na|przeczytaj|pogoda|stan bat", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern WARUNEK = Pattern.compile("(?isu)jeśli (nie )?(godzina|dzień|bateria)\\s*([^:]*(?::\\d\\d[^:]*)*):\\s+(.+)");
    private static final Pattern GODZINY = Pattern.compile("([01]?\\d|2[0-3]):([0-5]\\d)\\s*-\\s*([01]?\\d|2[0-3]):([0-5]\\d)");
    private static final List<String> DNI = Arrays.asList("poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota", "niedziela");
    private static final List<String> ZAJETE = Arrays.asList("stop", "tak", "nie", "koniec", "dobranoc", "cisza", "cicho", "pauza", "dalej",
            "powtórz", "przestań", "wyłącz się", "włącz się", "idź spać", "śpij", "ciastek", "hej ciastek", "cześć ciastek");

    static final String NAUKA = "Układasz nową umiejętność dla asystenta Ciastka na telefonie z gotowych klocków, według prośby użytkownika po polsku.\n"
            + "Kroki pisz po jednym w linii. Dozwolone są TYLKO takie kroki (X i N zastąp treścią):\n"
            + "otwórz X (aplikacja z listy albo: otwórz stronę ADRES) ; wyszukaj X ; wyszukaj na youtube X ; głośność na N (dźwięk telefonu, tego użyj przy \"ścisz\" i \"wycisz telefon\") ; głośniej ; ciszej ; wycisz ; "
            + "pauza (włącza albo zatrzymuje muzykę) ; następna ; poprzednia ; budzik GG:MM ; minutnik N minut ; przypomnij za N minut o X ; zanotuj X ; dodaj do listy X ; co na liście ; "
            + "przeczytaj notatki ; włącz latarkę ; wyłącz latarkę ; pogoda ; stan baterii ; nawiguj do X ; zadzwoń do X (zawsze pyta o zgodę) ; zrób ss ; pulpit ; "
            + "mów na N procent (tylko głos Ciastka) ; bądź miły (albo normalny, sarkastyczny, szalony) ; podskocz ; salto ; zatańcz ; pomachaj ; zaśmiej się ; "
            + "pospaceruj ; stój ; pokaż się ; schowaj się ; idź spać\n"
            + "powiedz: TEKST (można wstawić {godzina} i {data})\nlosowo: TEKST 1 | TEKST 2 | TEKST 3 (powie jeden z nich)\nczekaj N (sekundy, najwyżej 120)\n"
            + "Przed krokiem można dać warunek, wtedy dotyczy tylko tego jednego kroku:\njeśli godzina 22:00-06:00: KROK\njeśli nie godzina 22:00-06:00: KROK\n"
            + "jeśli dzień sobota, niedziela: KROK\njeśli bateria < 20: KROK\n"
            + "Najwyżej 15 kroków. Nie wymyślaj innych kroków. Jeśli części prośby nie da się zrobić z tych klocków, opisz ją krótko w polu brakuje i ułóż resztę. "
            + "Jeśli bez jakiejś informacji nie da się ułożyć umiejętności, zadaj JEDNO krótkie pytanie w polu pytanie, a resztę zostaw pustą. "
            + "Nie pytaj o rzeczy, które możesz rozsądnie założyć.\nnazwa: krótka, 1 do 4 słów. wyzwalacze: 1 do 4 zwrotów, po których użytkownik ją uruchomi, "
            + "oddzielone znakiem |, każdy naturalny do powiedzenia.\nOdpowiedz TYLKO obiektem JSON z polami tekstowymi: "
            + "{\"pytanie\": \"\", \"brakuje\": \"\", \"nazwa\": \"\", \"wyzwalacze\": \"a | b\", \"kroki\": \"krok 1\\nkrok 2\"}";

    static final class Krok {
        /** Pusty rodzaj warunku = krok zawsze się wykona. */
        boolean nie;
        String warunek = "", wartosc = "", rodzaj, tresc;

        /** null, gdy krok jest niedozwolony. */
        static Krok z(String s) {
            Krok k = new Krok();
            s = s.trim();
            Matcher m = WARUNEK.matcher(s);
            if (m.matches()) {
                k.nie = m.group(1) != null;
                k.warunek = Tekst.male(m.group(2));
                k.wartosc = m.group(3).trim().toLowerCase(Tekst.PL);
                s = m.group(4).trim();
                if (k.warunek.equals("godzina") && !GODZINY.matcher(k.wartosc).matches()) return null;
                if (k.warunek.equals("bateria") && !k.wartosc.matches("[<>]\\s*\\d{1,3}")) return null;
                if (k.warunek.equals("dzień")) for (String d : k.wartosc.split(",")) if (!DNI.contains(d.trim())) return null;
            }
            m = Pattern.compile("(?isu)(powiedz|losowo):\\s*(.+)").matcher(s);
            if (m.matches()) return k.jako(m.group(1).toLowerCase(Tekst.PL), m.group(2));
            m = Pattern.compile("(?iu)czekaj (\\d{1,3})( s\\S*)?").matcher(s);
            if (m.matches() && Integer.parseInt(m.group(1)) <= 120) return k.jako("czekaj", m.group(1));
            return KLOCKI.matcher(s).matches() && !s.contains(";") && s.length() < 200 ? k.jako("komenda", s) : null;
        }

        private Krok jako(String r, String t) {
            rodzaj = r;
            tresc = t.trim().substring(0, Math.min(400, t.trim().length()));
            return this;
        }

        /** dzien: 1 = poniedziałek. bateria: -1, gdy nieznana. */
        boolean spelniony(int minuta, int dzien, int bateria) {
            boolean w;
            if (warunek.isEmpty()) return true;
            if (warunek.equals("godzina")) {
                Matcher m = GODZINY.matcher(wartosc);
                if (!m.matches()) return false;
                int od = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)), doo = Integer.parseInt(m.group(3)) * 60 + Integer.parseInt(m.group(4));
                w = od <= doo ? od <= minuta && minuta < doo : minuta >= od || minuta < doo;
            } else if (warunek.equals("dzień")) {
                w = false;
                for (String d : wartosc.split(",")) w |= d.trim().equals(DNI.get(dzien - 1));
            } else {
                if (bateria < 0) return false;
                int ile = Integer.parseInt(wartosc.replaceAll("\\D", ""));
                w = wartosc.startsWith("<") ? bateria < ile : bateria > ile;
            }
            return w != nie;
        }

        String opis() {
            String o = rodzaj.equals("powiedz") ? "powiem: " + tresc : rodzaj.equals("czekaj") ? "poczekam " + tresc + " sekund"
                    : rodzaj.equals("losowo") ? "powiem coś z " + tresc.split("\\|").length + " wersji" : tresc;
            if (warunek.isEmpty()) return o.replaceAll("[.!]+$", "");
            String kiedy = warunek.equals("godzina") ? "między " + wartosc.replaceAll("\\s*-\\s*", " a ") : warunek.equals("dzień") ? "w dni: " + wartosc
                    : "bateria " + wartosc.replaceAll("<\\s*", "poniżej ").replaceAll(">\\s*", "powyżej ") + "%";
            return ("tylko " + (nie ? "gdy nie " : "") + kiedy + ": " + o).replaceAll("[.!]+$", "");
        }
    }

    static final class Umiejetnosc {
        String nazwa = "";
        final List<String> zwroty = new ArrayList<>(), kroki = new ArrayList<>(), odrzucone = new ArrayList<>();

        /** Zapis w jednej linii: nazwa TAB zwrot|zwrot TAB krok TAB krok. */
        static Umiejetnosc z(String linia) {
            String[] c = linia.split("\t");
            if (c.length < 3) return null;
            Umiejetnosc u = new Umiejetnosc();
            u.nazwa = c[0].trim();
            for (String z : c[1].split("\\|")) if (!z.trim().isEmpty()) u.zwroty.add(z.trim());
            u.kroki.addAll(Arrays.asList(c).subList(2, Math.min(c.length, 17)));
            return u;
        }

        /** Z odpowiedzi AI. Zostają tylko dozwolone kroki i zwroty. */
        static Umiejetnosc zAI(String nazwa, String wyzwalacze, String kroki, String prosba) {
            Umiejetnosc u = new Umiejetnosc();
            nazwa = czysto(nazwa.isEmpty() ? prosba : nazwa);
            u.nazwa = nazwa.substring(0, Math.min(40, nazwa.length())).trim();
            for (String s : kroki.split("\n")) {
                s = czysto(s.replaceFirst("^\\s*(?:\\d+[.)]|[-*•])\\s*", ""));
                if (s.isEmpty()) continue;
                if (Krok.z(s) == null) u.odrzucone.add(s);
                else if (u.kroki.size() < 15) u.kroki.add(s);
            }
            for (String z : wyzwalacze.split("\\|")) {
                z = czysto(z).replaceAll("^[\\s\".!?]+|[\\s\".!?]+$", "").toLowerCase(Tekst.PL);
                if (z.length() >= 4 && z.length() <= 60 && u.zwroty.size() < 4 && !ZAJETE.contains(z) && !KLOCKI.matcher(z).matches()) u.zwroty.add(z);
            }
            if (u.zwroty.isEmpty()) u.zwroty.add(u.nazwa.toLowerCase(Tekst.PL));
            return u;
        }

        private static String czysto(String s) { return s.replaceAll("[\\t\\r\\n]+", " ").trim(); }

        String linia() { return nazwa + "\t" + String.join("|", zwroty) + "\t" + String.join("\t", kroki); }

        /** Powstaje z samych kroków, więc zawsze mówi prawdę o tym, co się stanie. */
        String opis() {
            List<String> o = new ArrayList<>();
            for (String s : kroki) {
                Krok k = Krok.z(s);
                if (k != null) o.add(k.opis());
            }
            return String.join(". ", o);
        }
    }

    static List<Umiejetnosc> lista(List<String> linie) {
        List<Umiejetnosc> l = new ArrayList<>();
        for (String s : linie) {
            Umiejetnosc u = Umiejetnosc.z(s);
            if (u != null) l.add(u);
        }
        return l;
    }

    static Umiejetnosc znajdz(List<Umiejetnosc> l, String k) {
        Matcher m = Pattern.compile("(?:(?:włącz|uruchom|zrób|użyj|odpal) )?umiejętno\\S+ (.+)").matcher(k);
        boolean wprost = m.matches();
        if (!wprost && ZAJETE.contains(k)) return null;              // "idź spać" to zawsze sen, nawet gdy umiejętność brzmi podobnie
        String czego = wprost ? m.group(1) : k;
        Umiejetnosc naj = null;
        double ocena = wprost ? .75 : k.contains(" ") ? .82 : .9;
        for (Umiejetnosc u : l) {
            List<String> zwroty = new ArrayList<>(u.zwroty);
            zwroty.add(u.nazwa);
            for (String z : zwroty) {
                z = Tekst.male(z);
                if (Math.abs(z.split(" ").length - czego.split(" ").length) > 1) continue;
                double o = Math.min(Tekst.podobienstwo(czego, z), Tekst.podobienstwo(z, czego));
                if (o > ocena) {
                    ocena = o;
                    naj = u;
                }
            }
        }
        return naj;
    }

    /** Czego ma się nauczyć. "" = nie powiedział czego, null = nie chodzi o naukę. */
    static String nauka(String oryg) {
        Matcher m = Pattern.compile("(?isu)(?:(?:hej|no|dobra|weź|proszę|możesz|chcę żebyś) )*(?:naucz się|nauczyć się|nauczę cię|nauczył się)(?!\\p{L})[\\s:,]*"
                + "(?:(?:jak|że|żeby|tego) )?(.*)").matcher(oryg.trim());
        if (m.matches()) return m.group(1).trim();
        return Tekst.male(oryg).matches("(od teraz )?(jak|gdy|kiedy) (ci )?powiem .+ (to|wtedy|masz|zrób|włącz|otwórz|powiedz) .+") ? oryg.trim() : null;
    }
}
