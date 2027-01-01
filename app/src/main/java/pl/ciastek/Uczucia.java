package pl.ciastek;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Uczucia lektora. Rozpoznaje je po znakach i słowach, a potem zmienia wysokość, tempo i głośność gotowego głosu. Te same wzory co w probki/probki.py. */
final class Uczucia {
    static final class Kawalek {
        final String tekst, uczucie;
        final double sila;
        Kawalek(String tekst, String uczucie, double sila) {
            this.tekst = tekst;
            this.uczucie = uczucie;
            this.sila = sila;
        }
        @Override public String toString() { return tekst + (uczucie.isEmpty() ? "" : " {" + uczucie + " " + sila + "}"); }
    }

    private static final Pattern ZDANIE = Pattern.compile("(.+?)([.?!…]+)(?=\\s|$)|(.+)$");
    private static final Pattern PYTAJNIK = Pattern.compile("(?iu)(?:(?:a|i|no|to|więc|ale|hej) )?(?:kto|kogo|komu|kim|co|czego|czemu|czym|gdzie|skąd|dokąd|kiedy|jak|jaki\\p{L}*|jaka|który|która|które|dlaczego|po co|ile|ilu|na co|o co|w czym|od kiedy|do kogo|z kim)\\b.*");
    private static final Pattern ZDZIWIENIE = Pattern.compile("(?iu)(?:że |no |ale )?(?:co|serio|naprawdę|poważnie|czyżby|jak to|żartujesz|zwariował\\p{L}*|oszalał\\p{L}*|że jak|doprawdy|na serio)|(?:co ty|co wy|co ja) .*|co (?:jest|do) (?:kurwy|diabła|cholery|licha|chuja)|co to ma być");
    private static final Pattern SMUTEK = Pattern.compile("(?iu).*(?:^|[^\\p{L}])(?:przepraszam|żegnaj\\p{L}*|niestety|umarł\\p{L}*|zmarł\\p{L}*|nie żyje|nie żyją|umiera\\p{L}*|tęsknię|tęskni\\p{L}*|wybacz|przykro|pogrzeb\\p{L}*|smutn\\p{L}*|płaka\\p{L}*|płacz\\p{L}*|samotn\\p{L}*|straciłe?a?m|nie ma go już|nie ma jej już|nie mogę bez ciebie|boję się)(?:$|[^\\p{L}]).*");
    private static final Pattern GROZBA = Pattern.compile("(?iu).*(?:^|[^\\p{L}])(?:pożałuje\\p{L}*|zabiję|zajebię|zatłukę|ukatrupię|rozwalę|zniszczę cię|ostrzegam|ostatni raz mówię|zapłacisz za|zapłacicie za|nie radzę|zginiesz|zginiecie|zakopię|wykończę|dorwę|połamię|odetnę ci|obetnę ci|utnę ci|urwę ci|powybijam|nie ręczę|policzymy się|nie żyjesz|już po tobie)(?:$|[^\\p{L}]).*");
    private static final Pattern MILO = Pattern.compile("(?iu)(?:dzięki|dziękuję|hej|cześć|siema|dobra|dobrze|super|świetnie|jasne|pewnie|brawo|miło|proszę|witaj\\p{L}*|dzień dobry|dobranoc|na zdrowie|gratul\\p{L}*|no pewka|tak|okej|wszystkiego|smacznego|powodzenia)(?:$|[^\\p{L}]).*");

    /** Dzieli kwestię na zdania. Zwykłe sąsiednie zdania zostają razem, bo tak brzmią naturalniej. */
    static List<Kawalek> podziel(String t) {
        List<Kawalek> w = new ArrayList<>();
        Matcher m = ZDANIE.matcher(t);
        while (m.find()) {
            String z = m.group().trim(), s = m.group(2) == null ? "" : m.group(2), sam = (m.group(1) == null ? m.group(3) : m.group(1)).trim();
            if (z.isEmpty()) continue;
            String u = "";
            double sila = 1;
            if (s.contains("?")) {
                if (s.contains("!") || ZDZIWIENIE.matcher(sam).matches()) {
                    u = "zdziwienie";
                    sila = .5;
                } else if (PYTAJNIK.matcher(sam).matches()) {
                    u = "pytajnik";
                    sila = .5;
                } else u = "pytanie";
                z = sam + "?";
            } else if (s.contains("!")) {
                u = "krzyk";
                sila = MILO.matcher(sam).matches() ? .4 : 1;
                z = sam + "!";
            } else if (s.contains("…") || s.contains("..")) {
                u = "urwane";
                z = sam + "...";
            } else if (GROZBA.matcher(sam).matches()) u = "groza";
            else if (SMUTEK.matcher(sam).matches()) u = "smutek";
            Kawalek p = w.isEmpty() ? null : w.get(w.size() - 1);
            if (p != null && u.isEmpty() && p.uczucie.isEmpty()) w.set(w.size() - 1, new Kawalek(p.tekst + " " + z, "", 0));
            else w.add(new Kawalek(z, u, u.isEmpty() ? 0 : sila));
        }
        return w;
    }

    /** Ile razy szybciej albo wolniej niż zwykle. Gdy lektor goni film, nie zwalnia. */
    static float tempo(Kawalek k, float zwykle) {
        double d = k.uczucie.equals("urwane") ? -.17 : k.uczucie.equals("smutek") ? -.19 : k.uczucie.equals("groza") ? -.15 : k.uczucie.equals("krzyk") ? .04 : 0;
        return (float) (d < 0 && zwykle > 1.3f ? zwykle : zwykle * (1 + d * k.sila));
    }

    private static DoubleUnaryOperator koncowka(double ileS, double dlugosc, double od, double to) {
        double pocz = Math.max(0, 1 - ileS / dlugosc);
        return x -> x < pocz ? od : od + (to - od) * Math.pow((x - pocz) / Math.max(1e-6, 1 - pocz), 1.3);
    }

    /** x: dźwięk od -1 do 1, bez ciszy na brzegach. ostatni: po nim nie trzeba przerwy. */
    static short[] zagraj(float[] wej, int hz, Kawalek k, boolean ostatni) {
        float[] x = przytnij(wej, hz);
        double s = k.sila, dl = x.length / (double) hz, glosno = .72;
        int cisza = ostatni ? 0 : hz / 10;
        switch (k.uczucie) {
            case "urwane": {
                x = zmienTon(x, hz, koncowka(.6, dl, 1, 1 + .16 * s));
                int ile = Math.min(x.length, (int) (hz * .45));
                for (int i = 0; i < ile; i++) x[x.length - ile + i] *= 1 - .6 * s * i / ile;
                if (!ostatni) cisza = (int) (hz * .35 * s);
                glosno -= .07 * s;
                break;
            }
            case "pytanie": x = zmienTon(x, hz, koncowka(.45, dl, 1, 1 + .45 * s)); break;
            case "pytajnik": x = zmienTon(x, hz, u -> 1 + s * (.22 * Math.exp(-Math.pow((u * dl - .15) / .2, 2)) + .14 * Math.max(0, u - .75) / .25)); break;
            case "zdziwienie":
                x = jasniej(zmienTon(x, hz, koncowka(.5, dl, 1 + .1 * s, 1 + .7 * s)), hz, .4 * s);
                glosno += .2 * s;
                break;
            case "krzyk": {
                x = jasniej(zmienTon(x, hz, u -> 1 + s * (.3 + .1 * Math.sin(Math.PI * Math.min(1, u * 1.3)))), hz, 1.3 * s);
                double szczyt = szczyt(x), a = 1 + 1.6 * s;
                for (int i = 0; i < x.length; i++) x[i] = (float) (Math.tanh(x[i] / szczyt * a) / Math.tanh(a));
                glosno += .26 * s;
                break;
            }
            case "smutek":
                x = zmienTon(x, hz, u -> 1 - s * (.05 + .08 * u));
                glosno -= .16 * s;
                break;
            case "groza": x = zmienTon(x, hz, u -> 1 - .14 * s); break;
            default:
        }
        double razy = glosno / szczyt(x);
        short[] w = new short[x.length + cisza];
        for (int i = 0; i < x.length; i++) w[i] = (short) Math.max(-32767, Math.min(32767, x[i] * razy * 32767));
        return w;
    }

    private static double szczyt(float[] x) {
        double s = .01;
        for (float v : x) s = Math.max(s, Math.abs(v));
        return s;
    }

    private static float[] przytnij(float[] x, int hz) {
        double prog = szczyt(x) * .02;
        int od = 0, po = x.length;
        while (od < po && Math.abs(x[od]) < prog) od++;
        while (po > od && Math.abs(x[po - 1]) < prog) po--;
        return java.util.Arrays.copyOfRange(x, Math.max(0, od - hz / 50), Math.max(Math.max(0, od - hz / 50) + 1, Math.min(x.length, po + hz / 12)));
    }

    /** Filtr półkowy: podbija tony powyżej 1,4 kHz, tak jak przy krzyku. */
    private static float[] jasniej(float[] x, int hz, double ile) {
        double a = Math.sqrt(1 + ile), w = 2 * Math.PI * 1400 / hz, c = Math.cos(w), al = Math.sin(w) / 2 * Math.sqrt(2), q = 2 * Math.sqrt(a) * al;
        double b0 = a * (a + 1 + (a - 1) * c + q), b1 = -2 * a * (a - 1 + (a + 1) * c), b2 = a * (a + 1 + (a - 1) * c - q);
        double a0 = a + 1 - (a - 1) * c + q, a1 = 2 * (a - 1 - (a + 1) * c), a2 = a + 1 - (a - 1) * c - q, x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        float[] o = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            double y = (b0 * x[i] + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0;
            x2 = x1;
            x1 = x[i];
            y2 = y1;
            y1 = y;
            o[i] = (float) y;
        }
        return o;
    }

    /** Co 5 ms długość jednego drgania strun głosowych albo 0, gdy głoska jest bezdźwięczna. */
    static int[] okresy(float[] x, int hz) {
        int krok = hz / 200, okno = 512, n = x.length / krok + 1, lo = hz / 520, hi = hz / 130;      // liczy na co drugiej próbce
        float[] p = new float[x.length / 2 + 2 * okno + hi];
        for (int i = 0; i + 1 < x.length; i += 2) p[i / 2 + okno / 2] = (x[i] + x[i + 1]) / 2;
        int[] w = new int[n];
        double prog = .012 * szczyt(x);
        float[] r = new float[okno];
        double[] kor = new double[hi + 1];
        for (int j = 0; j < n; j++) {
            double moc = 0;
            for (int i = 0; i < okno; i++) {
                r[i] = (float) (p[j * krok / 2 + i] * (.5 - .5 * Math.cos(2 * Math.PI * i / (okno - 1))));
                moc += r[i] * r[i];
            }
            if (Math.sqrt(moc / okno) < prog) continue;
            int naj = lo;
            for (int l = lo; l <= hi; l++) {
                double s = 0;
                for (int i = 0; i + l < okno; i++) s += r[i] * r[i + l];
                kor[l] = s;
                if (s > kor[naj]) naj = l;
            }
            w[j] = kor[naj] > .4 * moc ? naj * 2 : 0;
        }
        int[] o = w.clone();
        for (int i = 2; i < n - 2; i++) {                            // pojedyncze skoki o oktawę
            int[] s = java.util.stream.IntStream.rangeClosed(i - 2, i + 2).map(q -> w[q]).filter(q -> q > 0).sorted().toArray();
            if (w[i] > 0 && s.length > 2 && (w[i] < s[s.length / 2] * .75 || w[i] > s[s.length / 2] * 1.33)) o[i] = s[s.length / 2];
        }
        return o;
    }

    /** Zmienia wysokość, a nie długość ani barwę (PSOLA). */
    static float[] zmienTon(float[] x, int hz, DoubleUnaryOperator krzywa) {
        int[] okr = okresy(x, hz);
        int krok = hz / 200, n = 0;
        int[] gdzie = new int[x.length / (hz / 500) + 4], jaki = new int[gdzie.length];
        for (int i = 0; i < x.length && n < gdzie.length; ) {
            int o = okr[Math.min(okr.length - 1, i / krok)];
            if (o == 0) {
                gdzie[n] = i;
                n++;
                i += krok;
                continue;
            }
            int ramka = n > 0 && jaki[n - 1] > 0 ? o / 4 : o / 2;
            int lewo = Math.max(0, i - ramka), prawo = Math.min(x.length, i + Math.max(2, ramka));
            if (n > 0) lewo = Math.max(lewo, gdzie[n - 1] + o / 2);
            int m = Math.min(lewo, x.length - 1);
            for (int q = lewo; q < prawo; q++) if (x[q] > x[m]) m = q;
            gdzie[n] = m;
            jaki[n++] = o;
            i = m + o;
        }
        float[] wy = new float[x.length], suma = new float[x.length];
        int j = 0;
        for (double t = gdzie[0]; t < x.length; ) {
            while (j + 1 < n && Math.abs(gdzie[j + 1] - t) <= Math.abs(gdzie[j] - t)) j++;
            int m = gdzie[j], o = jaki[j], d = o > 0 ? o : krok;
            for (int q = Math.max(-d, -m); q <= d && m + q < x.length; q++) {
                int c = (int) t + q;
                if (c < 0 || c >= x.length) continue;
                float ok = (float) (.5 + .5 * Math.cos(Math.PI * q / d));
                wy[c] += x[m + q] * ok;
                suma[c] += ok;
            }
            t += o > 0 ? d / krzywa.applyAsDouble(t / x.length) : d;
        }
        for (int i = 0; i < wy.length; i++) wy[i] /= Math.max(suma[i], .35f);
        return wy;
    }
}
