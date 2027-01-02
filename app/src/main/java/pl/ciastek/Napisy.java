package pl.ciastek;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Zamienia napisy odczytywane z ekranu co chwilę na kwestie dla lektora, każdą tylko raz. Te same zasady co w lektor.py na komputerze. */
final class Napisy {
    private static final double PAMIETA = 2.5;                       // tyle sekund musi nie być kwestii, żeby powtórzona w filmie liczyła się od nowa

    static final class Linia {
        final String tekst;
        final int x, y, wys, szer;
        final boolean dziura;                                        // między słowami jest za duża przerwa, więc jakieś mogło zginąć
        Linia(String tekst, int x, int y, int wys, int szer) { this(tekst, x, y, wys, szer, false); }
        Linia(String tekst, int x, int y, int wys, int szer, boolean dziura) {
            this.dziura = dziura;
            this.tekst = tekst;
            this.x = x;
            this.y = y;
            this.wys = wys;
            this.szer = szer;
        }
    }

    // ----- pojedynczy odczyt -----

    static List<String> slowa(String t) {
        List<String> l = new ArrayList<>();
        Matcher m = Pattern.compile("[\\p{L}\\p{N}_]+").matcher(t.toLowerCase(Tekst.PL));
        while (m.find()) l.add(m.group());
        return l;
    }

    private static boolean zle(String s, String rdzen) {
        String litery = rdzen.replaceAll("\\p{N}", "");
        if (litery.length() == 1) return litery.equals(rdzen) && !"aiouwzye".contains(litery.toLowerCase(Tekst.PL));
        if (litery.length() > 1 && !litery.matches("(?iu).*[aeiouyąęóäöüéèêàâîôû].*") && !(litery.equals(litery.toUpperCase(Tekst.PL)) && litery.length() < 5)
                && !litery.toLowerCase(Tekst.PL).matches("hmm?|mhm|pss?t?|ćśś|dr|mrs?|nr|św|brr|grr|sms")) return true;
        if (Pattern.compile("\\p{Ll}\\p{Lu}").matcher(litery).find() && !litery.matches("(Mc|Mac|De|La|Le|Di|Du|O)\\p{Lu}.*")) return true;
        if (rdzen.length() > 3 && Pattern.compile("[a-zA-Z]\\d+[a-zA-Z]").matcher(rdzen).find()) return true;
        return s.length() > 3 && rdzen.length() < s.length() * .5;
    }

    /** Bez śmieci z tła. pewne[0] = false, gdy coś wyrzucił. */
    static String oczysc(String tekst, boolean[] pewne) {
        List<String> l = new ArrayList<>();
        for (String s : tekst.split("\\s+")) {
            s = s.replaceAll("[()\\[\\]{}|*_~^<>„”“«»\"\\\\]|(?<![\\p{L}\\p{N}])'|'(?![\\p{L}\\p{N}])", "");
            String rdzen = s.replaceAll("[^\\p{L}\\p{N}]", "");
            if (rdzen.isEmpty()) {
                if (s.matches("[-–—]")) l.add("-");
            } else if (zle(s, rdzen)) pewne[0] = false;
            else l.add(s);
        }
        while (l.size() > 1 && l.get(l.size() - 1).matches("[^\\d]")) {
            l.remove(l.size() - 1);
            pewne[0] = false;
        }
        return String.join(" ", l);
    }

    /** Uczy się, gdzie i jak duże są napisy w tym filmie, żeby nie czytać znaków i szyldów z kadru. */
    static final class Styl {
        private final List<double[]> wzory = new ArrayList<>();      // wysokość liter, dół i środek napisu
        private final List<String> obce = new ArrayList<>();
        private String ostatni = "";
        String surowe = "", pominiete = "";                         // do dziennika
        int[] ksztalt;                                               // lewy i prawy brzeg, dół i liczba linijek ostatniego napisu

        private double mediana(int co) {
            double[] d = wzory.stream().mapToDouble(w -> w[co]).sorted().toArray();
            return d[d.length / 2];
        }

        boolean pasuje(List<Linia> grupa, int szer) {
            double wys = 0, dol = 0, lewo = szer, prawo = 0;
            StringBuilder t = new StringBuilder();
            for (Linia a : grupa) {
                wys += (double) a.wys / grupa.size();
                dol = Math.max(dol, a.y + a.wys);
                lewo = Math.min(lewo, a.x);
                prawo = Math.max(prawo, a.x + a.szer);
                t.append(a.tekst).append(' ');
            }
            double srodek = (lewo + prawo) / 2 / szer;
            String tekst = String.join(" ", slowa(t.toString()));
            String surowy = t.toString().trim();
            boolean szyld = surowy.equals(surowy.toUpperCase(Tekst.PL)) && surowy.split(" ").length < 3 && !surowy.matches(".*[.?!…,:-]");    // STOP, WYJŚCIE
            if (wzory.size() < 4) {
                if (Math.abs(srodek - .5) > .1 || szyld) return false;
            } else {
                double w = mediana(0), razy = Math.max(wys / w, w / wys), obok = Math.abs(srodek - mediana(2));
                int minusy = (szyld ? 1 : 0) + (razy > 1.35 ? 1 : 0) + (obok > .03 ? 1 : 0) + (Math.abs(dol - mediana(1)) > w * .8 ? 1 : 0);
                if (minusy > 1 || razy > 1.9 || obok > .1) {
                    if (!obce.contains(tekst)) obce.add(tekst);
                    if (obce.size() < 4) return false;
                    wzory.clear();                                   // cztery różne z rzędu, więc to napisy się zmieniły
                }
            }
            if (!tekst.equals(ostatni)) {
                obce.clear();
                wzory.add(new double[]{wys, dol, srodek});
                if (wzory.size() > 15) wzory.remove(0);
                ostatni = tekst;
            }
            ksztalt = new int[]{(int) lewo, (int) prawo, (int) dol, grupa.size(), (int) wys};
            return true;
        }
    }

    private static final Pattern PODPIS = Pattern.compile("^[^\\p{L}]*(?:polskie napisy|napisy(?:24| ?:| by | dla )|(?:tekst polski|opracowanie|przekład|korekta) ?:|tłumaczenie(?: i| ?:| napis)|synchro|subtitles by|www|http|opensubtitles)|napis\\p{L}* .*\\bdla\\b|\\bnapisy$|dodane przez|\\p{L}{3,}\\.(?:cc|ce|com|pl|tv|net|org|info|eu)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** Wczytuje się w tle. Bez niego wszystko działa, tylko nic nie jest poprawiane. */
    static volatile Slownik slownik;
    static volatile boolean poPolsku = true;

    private static final Pattern KONCOWE = Pattern.compile("^[^\\p{L}]*(?:directed|director|produced|producer|production|executive|written|created|music by|edited|editor|casting|costume|co-producer|based on|starring|story by)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Szyld, kawałek obrazu albo angielska lista płac. Działa tylko przy polskich napisach. */
    private static boolean smiec(String t) {
        Slownik d = slownik;
        if (d == null || !poPolsku) return false;
        if (KONCOWE.matcher(t).find()) return true;
        int znane = 0, obce = 0;
        for (String s : slowa(Slownik.bezObcych(t))) if (s.length() > 1) {
            if (d.zna(s)) znane++;
            else obce++;
        }
        if (t.equals(t.toUpperCase(Tekst.PL))) return !(t.matches(".*[!?…]") && t.length() > 3) && (znane + obce < 2 || obce > 0);
        return (znane == 0 || znane + obce > 3 && znane <= obce) && !t.matches(".*[.!?…,:-]");
    }

    /** Skleja kawałki jednego wiersza. Czytnik rozcina go tam, gdzie nie odczytał jakiegoś słowa. */
    static List<Linia> wiersze(List<Linia> linie, int szer, int wys) {
        List<Linia> zostalo = new ArrayList<>(), w = new ArrayList<>();
        for (Linia a : linie) if (a.wys > .02 * wys && a.wys < .3 * wys && !a.tekst.trim().isEmpty()) zostalo.add(a);
        zostalo.sort((a, b) -> a.x - b.x);
        while (!zostalo.isEmpty()) {
            Linia a = zostalo.remove(0);
            for (int i = 0; i < zostalo.size(); ) {
                Linia b = zostalo.get(i);
                int przerwa = b.x - a.x - a.szer, lewo = a.x, prawo = Math.max(a.x + a.szer, b.x + b.szer);
                double h = Math.max(a.wys, b.wys);
                boolean wiersz = Math.abs(a.y + a.wys / 2.0 - b.y - b.wys / 2.0) < h * .6 && Math.min(a.wys, b.wys) > h * .55 && przerwa > -h * .3;
                // Daleki kawałek bierze tylko wtedy, gdy razem są równo na środku, jak napis
                if (wiersz && (przerwa < h || przerwa < h * 10 && Math.abs((lewo + prawo) / 2.0 / szer - .5) < .03)) {
                    int gora = Math.min(a.y, b.y), dol = Math.max(a.y + a.wys, b.y + b.wys);
                    a = new Linia(a.tekst + " " + b.tekst, lewo, gora, dol - gora, prawo - lewo, a.dziura || b.dziura || przerwa > h * 1.1);
                    zostalo.remove(i);
                    i = 0;
                } else i++;
            }
            w.add(a);
        }
        return w;
    }

    /** Napisy to najniższa grupa linijek na środku wycinka. */
    static List<String> wybierz(List<Linia> linie, int szer, int wys, boolean[] pewne) { return wybierz(linie, szer, wys, pewne, null); }

    static List<String> wybierz(List<Linia> linie, int szer, int wys, boolean[] pewne, Styl styl) {
        List<Linia> dobre = new ArrayList<>();
        for (Linia a : wiersze(linie, szer, wys)) {
            long litery = a.tekst.chars().filter(Character::isLetter).count();
            double srodek = a.x + a.szer / 2.0;
            if (!(a.x < .53 * szer && a.x + a.szer > .47 * szer && srodek > .2 * szer && srodek < .8 * szer && litery >= 2
                    && litery >= a.tekst.replace(" ", "").length() * .6)) continue;
            boolean[] czyste = {true};
            String t = oczysc(a.tekst, czyste);
            if (t.chars().anyMatch(Character::isLetter)) dobre.add(new Linia(t, a.x, a.y, a.wys, a.szer, a.dziura || !czyste[0]));
        }
        dobre.sort((a, b) -> a.y - b.y);
        List<List<Linia>> grupy = new ArrayList<>();
        for (Linia a : dobre) {
            List<Linia> g = grupy.isEmpty() ? null : grupy.get(grupy.size() - 1);
            Linia p = g == null ? null : g.get(g.size() - 1);
            if (p == null || !(a.y - p.y < p.wys * 2.1 && Math.abs(a.wys - p.wys) < p.wys * .6)) grupy.add(g = new ArrayList<>());
            g.add(a);
        }
        List<String> w = new ArrayList<>();
        for (int i = grupy.size() - 1; i >= 0 && w.isEmpty(); i--) {
            List<Linia> grupa = grupy.get(i);
            grupa = grupa.subList(Math.max(0, grupa.size() - 3), grupa.size());
            StringBuilder surowe = new StringBuilder();
            boolean dobrze = true;
            for (Linia a : grupa) {
                surowe.append(surowe.length() > 0 ? " / " : "").append(a.tekst);
                boolean[] znane = {true};
                w.add(slownik == null || !poPolsku ? a.tekst : slownik.popraw(a.tekst, znane));
                dobrze &= znane[0] && !a.dziura;
            }
            boolean smiec = smiec(grupa.size() == 1 && grupa.get(0).tekst.length() < 7 ? grupa.get(0).tekst : String.join(" ", w));
            if (styl != null) styl.surowe = surowe.toString();
            if (smiec || styl != null && !styl.pasuje(grupa, szer)) {
                w.clear();
                if (styl != null) styl.pominiete = surowe.toString();
            } else if (!dobrze) pewne[0] = false;
        }
        return w;
    }

    // ----- porównywanie -----

    /** Jak SequenceMatcher.ratio: ile wspólnych liter w kolejności, od 0 do 1. */
    static double podobne(String a, String b) {
        if (a.length() + b.length() == 0) return 1;
        int[] d = new int[b.length() + 1];
        for (int i = 1; i <= a.length(); i++) {
            int przek = 0;
            for (int j = 1; j <= b.length(); j++) {
                int t = d[j];
                d[j] = a.charAt(i - 1) == b.charAt(j - 1) ? przek + 1 : Math.max(d[j], d[j - 1]);
                przek = t;
            }
        }
        return 2.0 * d[b.length()] / (a.length() + b.length());
    }

    static String litery(List<String> l) {
        return java.text.Normalizer.normalize(String.join("", l).replace('ł', 'l'), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('g', 'c');      // tylko do porównań, a G i C czytnik często myli
    }

    static boolean teSame(List<String> a, List<String> b) {
        double ile = podobne(litery(a), litery(b));
        if (a.size() != b.size()) return ile > .95;                // tylko zgubiona albo dodana spacja
        if (ile <= .82) return false;
        for (int i = 0; i < a.size(); i++) if (podobne(litery(a.subList(i, i + 1)), litery(b.subList(i, i + 1))) < .55) return false;
        return true;
    }

    // ----- kolejne chwile -----

    private static final class Powiedziana {
        final List<String> slowa;
        double kiedy;
        Powiedziana(List<String> slowa, double kiedy) {
            this.slowa = slowa;
            this.kiedy = kiedy;
        }
    }

    private String tekst = "";
    private double od, start, pustoOd = -1;
    private boolean gotowe = true;
    private int ostatnia;                                            // ile słów miała ostatnia kwestia i kiedy była widoczna
    private double ostatniaKiedy;
    private final List<String> koncowka = new ArrayList<>();
    private final List<Powiedziana> powiedziane = new ArrayList<>();
    private final Map<String, double[]> stale = new LinkedHashMap<>();

    private List<String> bezStalych(List<String> linie, double t) {
        List<String> w = new ArrayList<>();
        for (String l : linie) {
            double[] s = stale.computeIfAbsent(String.join("", slowa(l)), k -> new double[]{t, t});
            if (t - s[1] > 3) s[0] = t;
            s[1] = t;
            if (t - s[0] < 15) w.add(l);
        }
        if (stale.size() > 300) stale.values().removeIf(s -> t - s[1] > 30);
        return w;
    }

    /** Całe zdanie prawie nigdy nie pada drugi raz po kilku sekundach, a krótkie "Nie!" owszem. */
    private static double pamieta(int slow) { return slow < 3 ? PAMIETA : slow < 4 ? PAMIETA * 2 : 12; }

    /** Napis, który przed chwilą był na ekranie, odczytany z błędem, ze sklejonymi słowami albo z doczytanym początkiem. */
    static boolean prawieTeSame(List<String> stare, List<String> nowe) {
        String b = litery(nowe);
        for (int d = Math.max(1, nowe.size() - 2); d <= Math.min(stare.size(), nowe.size() + 2); d++)
            for (int i = 0; d != nowe.size() && i + d <= stare.size(); i++) {
                String a = litery(stare.subList(i, i + d));
                if (a.length() > 7 && Math.abs(a.length() - b.length()) < 2 && podobne(a, b) > .85) return true;
            }
        String a = litery(stare);
        if (stare.size() < 2 || a.length() < 8 || a.length() >= b.length() || a.length() <= b.length() * .55) return false;
        int zgodne = 0, j = 0, seria = 0, koniec = 0;                // kawałki po co najmniej 3 litery
        for (int i = 0; i < a.length(); ) {
            int najd = 0, gdzie = 0;
            for (int k = j; k < b.length(); k++) {
                seria = 0;
                while (i + seria < a.length() && k + seria < b.length() && a.charAt(i + seria) == b.charAt(k + seria)) seria++;
                if (seria > najd) {
                    najd = seria;
                    gdzie = k;
                }
            }
            if (najd > 2) {
                zgodne += najd;
                i += najd;
                j = koniec = gdzie + najd;
            } else i++;
        }
        return zgodne > a.length() * .85 && koniec > b.length() - 2;
    }

    /** Ten sam napis, w którym jeden z odczytów zgubił albo przekręcił słowa. "Otwórz pokój jeden" i "pokój dwa" to co innego. */
    static boolean wariant(List<String> stare, List<String> nowe) {
        int n = stare.size(), m = nowe.size(), dl = litery(stare).length(), dn = litery(nowe).length();
        if (n == 0 || m == 0 || Math.min(dl, dn) < (Math.min(n, m) > 1 ? 6 : 8)) return false;
        int[][] d = new int[n + 1][m + 1];
        boolean ostatnie = false;
        for (int i = 1; i <= n; i++) for (int j = 1; j <= m; j++) {
            String a = litery(stare.subList(i - 1, i)), b = litery(nowe.subList(j - 1, j));
            boolean to = a.equals(b) || Math.min(a.length(), b.length()) > 2 && podobne(a, b) >= (i == n && j == m ? .5 : .6);
            if (i == n && j == m) ostatnie = to;
            d[i][j] = Math.max(Math.max(d[i - 1][j], d[i][j - 1]), to ? d[i - 1][j - 1] + Math.min(a.length(), b.length()) : 0);
        }
        return d[n][m] >= .8 * Math.min(dl, dn) && d[n][m] >= .4 * Math.max(dl, dn) && (ostatnie || dn < dl && m < n);      // z nowym końcem to dalszy ciąg
    }

    private static List<String> posortowane(List<String> l) {
        List<String> w = new ArrayList<>(l);
        java.util.Collections.sort(w);
        return w;
    }

    /** Skończone zdanie, za którym pojawił się kawałek tekstu z tła. */
    private static boolean zOgonem(String stary, String nowy) {
        List<String> a = slowa(stary), b = slowa(nowy);
        if (a.size() < 2 || !stary.matches(".*[.?!…]") || nowy.matches(".*[.?!…,:]")) return false;
        for (int k = Math.max(1, a.size() - 1); k <= a.size() + 1 && k < b.size(); k++)
            if (litery(b.subList(k, b.size())).length() < 7 && (teSame(a, b.subList(0, k)) || wariant(a, b.subList(0, k)))) return true;
        return false;
    }

    private static double ocena(String t) { return slownik == null || !poPolsku ? t.length() : slownik.ocena(t); }

    private boolean juzBylo(List<String> n, double t) {
        for (Powiedziana p : powiedziane) {
            if (t - p.kiedy > pamieta(n.size())) continue;
            boolean ta = teSame(p.slowa, n) || n.size() > 1 && t - p.kiedy < 3.5 && teSame(posortowane(p.slowa), posortowane(n));      // "skąd? Niby"
            for (int d = Math.max(1, n.size() - 1); !ta && d <= Math.min(p.slowa.size(), n.size() + 1); d++)
                for (int i = 0; !ta && i + d <= p.slowa.size(); i++) ta = teSame(p.slowa.subList(i, i + d), n);
            if (ta || t - p.kiedy < 3.5 && wariant(p.slowa, n) || t - p.kiedy < 1.8 && prawieTeSame(p.slowa, n)) {
                p.kiedy = t;
                return true;
            }
        }
        return false;
    }

    private void oddaj(double t, List<String> wynik) {
        gotowe = true;
        String[] cale = tekst.trim().split("\\s+");
        List<String> n = new ArrayList<>(), normy = new ArrayList<>();
        for (String s : cale) {
            String x = String.join("", slowa(s));
            n.add(x);
            if (!x.isEmpty()) normy.add(x);
        }
        if (normy.isEmpty() || PODPIS.matcher(tekst).find() || juzBylo(normy, t)) return;
        int ile = 0;
        for (int k = Math.min(n.size(), koncowka.size()); k > 0 && ile == 0; k--) {
            // Tylko dopisywany napis: cała poprzednia linijka albo długi kawałek. Samo "to" na styku to przypadek
            if (!(t - ostatniaKiedy < 1.5 && k >= ostatnia) && (k < 3 || String.join("", n.subList(0, k)).length() < 10)) continue;
            List<String> a = koncowka.subList(koncowka.size() - k, koncowka.size()), b = n.subList(0, k);
            if (podobne(a.get(k - 1), b.get(k - 1)) > .7 && podobne(String.join(" ", a), String.join(" ", b)) > .9) ile = k;
        }
        koncowka.addAll(n.subList(ile, n.size()));
        ostatnia = ile > 0 && t - ostatniaKiedy < 1.5 ? ostatnia + n.size() - ile : n.size();
        while (koncowka.size() > 40) koncowka.remove(0);
        powiedziane.removeIf(p -> t - p.kiedy > 12);
        powiedziane.add(new Powiedziana(normy, t));
        String reszta = String.join(" ", Arrays.asList(cale).subList(ile, cale.length)).replaceAll("^[ \\-–—]+|[ \\-–—]+$", "");
        if (reszta.chars().anyMatch(Character::isLetter)) wynik.add(reszta);
    }

    private int[] ksztalt;
    private double ksztaltKiedy;

    /** Napis o tym samym kształcie w tym samym miejscu to ten sam napis, choćby odczyt różnił się całymi słowami. */
    private boolean tenSam(String nowy, int[] k, double t) {
        int[] p = ksztalt;
        if (k == null || p == null || t - ksztaltKiedy > 1.2 || tekst.isEmpty() || k[3] != p[3]) return false;
        double luz = Math.max(3, (p[1] - p[0]) * .03);
        String a = litery(slowa(nowy)), b = litery(slowa(tekst));
        return Math.abs(k[0] - p[0]) < luz && Math.abs(k[1] - p[1]) < luz && Math.abs(k[2] - p[2]) < p[4] * .4 && podobne(a, b) > (Math.min(a.length(), b.length()) < 8 ? .8 : .5);
    }

    List<String> widac(List<String> linie, double t, boolean pewne) { return widac(linie, t, pewne, null); }

    /** t w sekundach. Zwraca kwestie do przeczytania. */
    List<String> widac(List<String> linie, double t, boolean pewne, int[] k) {
        List<String> wynik = new ArrayList<>();
        String nowy = String.join(" ", bezStalych(linie, t));
        boolean ten = !nowy.isEmpty() && !tekst.isEmpty() && (tenSam(nowy, k, t) || t - ksztaltKiedy < 1.2 && (wariant(slowa(tekst), slowa(nowy)) || zOgonem(tekst, nowy)));
        if (!nowy.isEmpty()) {
            if (!ten) {
                ksztalt = k;
                if (gotowe) ostatniaKiedy = ksztaltKiedy;
            }
            ksztaltKiedy = t;
        }
        if (ten) {
            pustoOd = -1;
            if (gotowe) juzBylo(slowa(tekst), t);                    // już przeczytany, a to tylko inny odczyt
            else {
                boolean tak = nowy.equals(tekst);
                if (ocena(nowy) > ocena(tekst)) tekst = nowy;        // z kilku odczytów bierze najlepszy
                if (tak || pewne || t - start >= .6) oddaj(t, wynik);
            }
            return wynik;
        }
        if (nowy.isEmpty()) {
            if (!gotowe) oddaj(t, wynik);
            if (pustoOd < 0) pustoOd = t;
            tekst = "";
            if (t - pustoOd > PAMIETA) koncowka.clear();
            return wynik;
        }
        pustoOd = -1;
        List<String> stare = slowa(tekst), nowe = slowa(nowy);
        if (!tekst.isEmpty() && nowe.size() <= stare.size() && podobne(String.join(" ", nowe), String.join(" ", stare)) > .93) {
            if (gotowe) juzBylo(nowe, t);
            else if (t - od >= .15) oddaj(t, wynik);
            return wynik;
        }
        boolean rosnie = !stare.isEmpty() && nowe.size() > stare.size() && podobne(String.join(" ", nowe.subList(0, stare.size())), String.join(" ", stare)) > .87;
        if (!gotowe && (!rosnie || t - start > 4)) oddaj(t, wynik);
        if (!rosnie || !wynik.isEmpty() || gotowe) start = t;
        tekst = nowy;
        od = t;
        gotowe = false;
        if (!rosnie && pewne && nowy.matches(".*[.?!…]")) oddaj(t, wynik);
        return wynik;
    }

    // ----- język -----

    private static final Set<String> PL = new HashSet<>(Arrays.asList(("nie się jest co to mi cię już tak ja ty ona oni go mu jak gdzie kto czy ale tu tam jestem jesteś są był była było być mam masz ma mamy wiem wiesz chcę chcesz może "
            + "muszę musisz musimy dobra dobrze dzięki proszę przepraszam na za do od po przy przez bez dla który która które tego tej tym ten ta te mnie ciebie jego jej nas was ich tylko teraz").split(" ")));
    private static final Set<String> EN = new HashSet<>(Arrays.asList(("the you is are what and of have has with this that for it my your we they not don t can i m re s was were be been will would could his him her she he them there where "
            + "who why how get got know all").split(" ")));
    private final List<Integer> oceny = new ArrayList<>();

    /** W razie wątpliwości polski, bo niepotrzebne tłumaczenie kosztuje czas i limit. */
    boolean polski(String t) {
        int pl = t.matches("(?iu).*[ąćęłńóśźż].*") ? 1 : 0, en = 0;
        List<String> s = slowa(t);
        for (String x : s) {
            if (PL.contains(x)) pl++;
            if (EN.contains(x)) en++;
        }
        int ocena = pl > 0 && en < 2 ? 1 : en > 0 ? -1 : 0, suma = 0;
        oceny.add(ocena);
        if (oceny.size() > 10) oceny.remove(0);
        for (int o : oceny) suma += o;
        poPolsku = suma >= 0;
        return suma != 0 ? suma > 0 : ocena > 0 || en == 0 && s.size() < 4;
    }
}
