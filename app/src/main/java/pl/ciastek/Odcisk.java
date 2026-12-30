package pl.ciastek;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rozpoznaje po głosie, kto mówi. Bez Androida, więc da się to testować. To wygoda, a nie zabezpieczenie jak hasło. */
final class Odcisk {
    static final int TY = 0, NIE_WIEM = 1, INNY = 2;
    static final String[] WERDYKTY = {"Ty", "nie wiem", "ktoś inny"};
    static final String[] ZDANIA = {
            "Cześć Ciastek, dzisiaj uczysz się, jak brzmi mój głos",
            "Otwórz YouTube i znajdź jakąś fajną muzykę do grania",
            "Ustaw budzik na siódmą trzydzieści i przypomnij mi o plecaku",
            "Jutro po południu chcę zagrać w jakąś zupełnie nową grę",
            "Włącz latarkę, bo w pokoju jest już całkiem ciemno",
            "Ścisz trochę muzykę i powiedz mi, która jest godzina"};
    /** Od tego zdania prosi, żeby mówić ciszej. */
    static final int CICHE_OD = 4;

    /** Średni odcisk z odpowiedzi Voska (jednej albo kilku). null, gdy mowy było za mało. */
    static double[] z(List<String> jsony) {
        double[] suma = null;
        double ramki = 0;
        for (String j : jsony) {
            Matcher m = Pattern.compile("\"spk\"\\s*:\\s*\\[([^\\]]+)\\]").matcher(j), f = Pattern.compile("\"spk_frames\"\\s*:\\s*(\\d+)").matcher(j);
            if (!m.find()) continue;
            double[] v = znormalizuj(liczby(m.group(1)));
            double ile = f.find() ? Double.parseDouble(f.group(1)) : 100;
            if (suma == null) suma = new double[v.length];
            if (suma.length != v.length) continue;
            for (int i = 0; i < v.length; i++) suma[i] += v[i] * ile;
            ramki += ile;
        }
        return suma == null || ramki < 60 ? null : znormalizuj(suma);     // mniej niż ok. 0,6 s mowy to zgadywanie
    }

    private static double[] liczby(String s) {
        String[] c = s.trim().split("[\\s,]+");
        double[] v = new double[c.length];
        for (int i = 0; i < c.length; i++) v[i] = Double.parseDouble(c[i]);
        return v;
    }

    static double[] znormalizuj(double[] v) {
        double n = 0;
        for (double x : v) n += x * x;
        n = Math.sqrt(n);
        double[] w = new double[v.length];
        if (n > 0) for (int i = 0; i < v.length; i++) w[i] = v[i] / n;
        return w;
    }

    static double cos(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) s += a[i] * b[i];
        return s;
    }

    /** Zapis w jednej linii: imię TAB liczby. */
    static String linia(String imie, double[] v) {
        StringBuilder b = new StringBuilder(imie.replaceAll("[\\t\\n]", " ").trim()).append('\t');
        for (int i = 0; i < v.length; i++) b.append(i > 0 ? "," : "").append(String.format(Locale.ROOT, "%.4f", v[i]));
        return b.toString();
    }

    static Map<String, List<double[]>> profile(List<String> linie) {
        Map<String, List<double[]>> m = new LinkedHashMap<>();
        for (String l : linie) {
            String[] c = l.split("\t");
            if (c.length == 2) m.computeIfAbsent(c[0], x -> new ArrayList<>()).add(liczby(c[1]));
        }
        return m;
    }

    /** Podobieństwo 0-100 do jednej osoby: do średniej z nagrań i do dwóch najbliższych nagrań. */
    static int podobienstwo(double[] v, List<double[]> probki) {
        double[] srednia = new double[v.length];
        List<Double> l = new ArrayList<>();
        for (double[] p : probki) {
            l.add(cos(v, p));
            for (int i = 0; i < Math.min(v.length, p.length); i++) srednia[i] += p[i];
        }
        l.sort(Collections.reverseOrder());
        double dwa = l.size() > 1 ? (l.get(0) + l.get(1)) / 2 : l.isEmpty() ? 0 : l.get(0);
        return (int) Math.round(100 * Math.max(0, Math.max(dwa, cos(v, znormalizuj(srednia)))));
    }

    /** {procent, nazwa} najbardziej podobnej osoby. */
    static Object[] kto(double[] v, Map<String, List<double[]>> profile) {
        int naj = -1;
        String nazwa = "";
        for (Map.Entry<String, List<double[]>> e : profile.entrySet()) {
            int p = podobienstwo(v, e.getValue());
            if (p > naj) {
                naj = p;
                nazwa = e.getKey();
            }
        }
        return new Object[]{naj, nazwa};
    }

    static int werdykt(int procent, int prog) {
        return procent < 0 ? NIE_WIEM : procent >= prog ? TY : procent >= prog - 15 ? NIE_WIEM : INNY;
    }

    /** Próg na start: trochę poniżej tego, jak bardzo nagrania jednej osoby są do siebie podobne. */
    static int prog(List<double[]> probki) {
        if (probki.size() < 3) return 50;
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < probki.size(); i++) {
            List<double[]> reszta = new ArrayList<>(probki);
            l.add(podobienstwo(reszta.remove(i), reszta));
        }
        Collections.sort(l);
        return Math.max(35, Math.min(70, l.get(1) - 10));          // jedno nieudane nagranie nie psuje progu
    }

    /** Głośność mowy do głośności tła w nagraniu WAV. */
    static String szum(byte[] wav) {
        List<Double> l = new ArrayList<>();
        for (int i = 44; i + 3200 <= wav.length; i += 3200) {
            double s = 0;
            for (int j = i; j < i + 3200; j += 2) s += Math.abs((short) ((wav[j] & 255) | wav[j + 1] << 8));
            l.add(s / 1600);
        }
        if (l.size() < 4) return "?";
        Collections.sort(l);
        double razy = l.get(l.size() * 9 / 10) / Math.max(1, l.get(l.size() / 10));
        return razy > 12 ? "mały" : razy > 4 ? "średni" : "duży";
    }

    // Linia raportu: data TAB komenda TAB procent TAB werdykt TAB sekundy TAB szum TAB ocena (ja / nie ja / puste jako -)

    static String wpis(String data, String komenda, int procent, int werdykt, double sekundy, String szum) {
        return data + "\t" + komenda.replaceAll("[\\t\\n]", " ") + "\t" + procent + "\t" + WERDYKTY[werdykt] + "\t"
                + String.format(Locale.ROOT, "%.1f", sekundy) + "\t" + szum + "\t-";
    }

    /** Dopisuje do ostatniego wpisu, kto naprawdę mówił. */
    static boolean ocen(List<String> linie, boolean ja) {
        if (linie.isEmpty()) return false;
        int n = linie.size() - 1;
        linie.set(n, linie.get(n).replaceFirst("\t[^\t]*$", "\t" + (ja ? "ja" : "nie ja")));
        return true;
    }

    static String raport(List<String> linie, int prog) {
        int[] ile = new int[3];
        List<Integer> moje = new ArrayList<>(), obce = new ArrayList<>();
        int bledy = 0;
        StringBuilder b = new StringBuilder();
        for (String s : linie) {
            String[] c = s.split("\t");
            if (c.length < 7) continue;
            int p = Integer.parseInt(c[2]), w = c[3].equals(WERDYKTY[TY]) ? TY : c[3].equals(WERDYKTY[INNY]) ? INNY : NIE_WIEM;
            ile[w]++;
            boolean znane = !c[6].equals("-");
            boolean ja = znane ? c[6].equals("ja") : w == TY;
            if (znane && ((ja && w == INNY) || (!ja && w == TY))) bledy++;
            if (p >= 0 && (znane || w != NIE_WIEM)) (ja ? moje : obce).add(p);
            b.append(c[0]).append("  ").append(p < 0 ? "za krótkie" : p + "%").append("  ").append(c[3]).append(znane ? " (naprawdę: " + c[6] + ")" : "")
                    .append("  ").append(c[4]).append(" s, szum ").append(c[5]).append("\n   ").append(c[1]).append('\n');
        }
        String naj;
        if (moje.size() < 3 || obce.size() < 3) naj = "Za mało danych, żeby doradzić próg. Potrzeba co najmniej 3 zdań Twoich i 3 innych osób.";
        else naj = "Najlepszy próg według tych danych: " + najlepszy(moje, obce) + "%. Teraz masz: " + prog + "%.";
        return "Wpisów: " + (ile[0] + ile[1] + ile[2]) + ". Ty: " + ile[TY] + ", nie wiem: " + ile[NIE_WIEM] + ", ktoś inny: " + ile[INNY] + ".\nPomyłek, które zaznaczyłeś: "
                + bledy + ".\n" + naj + "\nWpis bez oceny liczy się tak, jakby Ciastek miał rację. Po pomyłce powiedz „to byłem ja” albo „to nie byłem ja”.\n\n" + b;
    }

    static int najlepszy(List<Integer> moje, List<Integer> obce) {
        int minBledow = Integer.MAX_VALUE, od = 50, doo = 50;
        for (int t = 25; t <= 90; t++) {
            int zle = 0;
            for (int x : moje) if (x < t) zle++;
            for (int x : obce) if (x >= t) zle++;
            if (zle < minBledow) {
                minBledow = zle;
                od = doo = t;
            } else if (zle == minBledow && doo == t - 1) doo = t;
        }
        return (od + doo) / 2;
    }
}
