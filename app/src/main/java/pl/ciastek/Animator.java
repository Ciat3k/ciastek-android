package pl.ciastek;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** Zamienia polecenia i upływ czasu na pozę Ciastka. Nic nie wie o ekranie. */
final class Animator {
    static final class Poza {
        double usta, powieki, patrzyX, patrzyY, brwi, kat, sx = 1, sy = 1, rekaL, rekaP, nogaL, nogaP, wGore, kupa;
        double czas;
        String stroj = "";
        boolean radosne, spi, mysli, okulary, czapka, sluchawki, pedzel;
        String mina = "";
    }

    private static final Map<String, Double> CZASY = new HashMap<>();
    static {
        CZASY.put("skocz", 1.5);
        CZASY.put("salto", 1.3);
        CZASY.put("obrot", 1.1);
        CZASY.put("tancz", 6.0);
        CZASY.put("pomachaj", 2.4);
        CZASY.put("smiej", 2.2);
        CZASY.put("kupa", 8.0);
    }

    private final Random los = new Random();
    private String ruch = "pomachaj", mina = "";
    private double start, minaDo, mruga, zmianaWzroku, zamknieteDo, nuda, wzrokX, wzrokY, celX, celY;
    /** -1 = idzie w lewo, 1 = w prawo, 0 = stoi. */
    volatile int idzie;
    boolean pedzel;
    volatile String stroj = "";
    boolean mowi, slucha, mysli, spi, okulary, czapka, sluchawki;

    Animator(double t) {
        start = t;
        mruga = t + 2;
        nuda = t + 60;
    }

    synchronized void polecenie(String co, double t) {
        if (CZASY.containsKey(co)) {
            spi = false;
            ruch = co;
            start = t;
            return;
        }
        if (co.startsWith("stroj ")) {
            stroj = co.equals("stroj brak") ? "" : co.substring(6);
            return;
        }
        switch (co) {
            case "mow": mowi = true; spi = slucha = mysli = false; if (!mina.isEmpty()) minaDo = t + 30; break;
            case "cicho": if (mowi && !mina.isEmpty()) minaDo = t + 2; mowi = false; break;
            case "sluchaj": slucha = true; mysli = spi = false; break;
            case "mysl": mysli = true; slucha = spi = false; break;
            case "normalnie": slucha = mysli = false; break;
            case "spij": spi = true; ruch = null; slucha = mysli = false; break;
            case "obudz": spi = false; break;
            case "patrz": okulary = true; break;
            case "niepatrz": if (okulary) zamknieteDo = t + 3; okulary = false; break;
            case "zdejmij": okulary = false; break;
            case "maluj": pedzel = true; break;
            case "niemaluj": pedzel = false; break;
            case "czapka": czapka = true; break;
            case "bezczapki": czapka = false; break;
            case "sluchawki": sluchawki = true; break;
            case "bezsluchawek": sluchawki = false; break;
            case "wesoly": case "smutny": case "zdziwiony": case "zly": mina = co; minaDo = t + 30; break;
            default: break;
        }
    }

    synchronized boolean zajety() { return ruch != null || mowi || mysli || idzie != 0; }

    private static double plynnie(double x) {
        x = Math.min(1, Math.max(0, x));
        return x * x * (3 - 2 * x);
    }

    synchronized Poza poza(double t) {
        Poza p = new Poza();
        double oddech = Math.sin(t * 2.2);
        p.czas = t;
        p.sx = 1 - .008 * oddech;
        p.sy = 1 + .012 * oddech;
        p.rekaL = p.rekaP = -48 + 3 * oddech;
        p.okulary = okulary;
        p.stroj = stroj;
        p.czapka = czapka;
        p.sluchawki = sluchawki;

        if (t > mruga + .16) mruga = t + 1.8 + 3.2 * los.nextDouble();
        else if (t > mruga) p.powieki = Math.sin((t - mruga) / .16 * Math.PI);
        if (t > zmianaWzroku) {
            zmianaWzroku = t + 1.5 + 2.5 * los.nextDouble();
            double[][] c = {{0, 0}, {0, 0}, {-1, 0}, {.8, -.3}, {-.6, .4}, {-.7, -.5}};
            double[] w = c[los.nextInt(c.length)];
            celX = w[0];
            celY = w[1];
        }
        double cx = mysli ? .6 : mowi || slucha ? 0 : celX, cy = mysli ? -.9 : mowi || slucha ? 0 : celY;
        wzrokX += (cx - wzrokX) * .2;
        wzrokY += (cy - wzrokY) * .2;
        p.patrzyX = wzrokX;
        p.patrzyY = wzrokY;

        if (t < zamknieteDo) p.powieki = 1;
        if (spi) {
            p.powieki = 1;
            p.spi = true;
            p.brwi = -4;
            p.rekaL = p.rekaP = -70;
            p.kat = -5;
            p.sy = .96 + .02 * Math.sin(t * 1.4);
            p.sx = 1.02 - .012 * Math.sin(t * 1.4);
        }
        if (slucha) { p.brwi = 9; p.rekaP = 62; p.kat = -4; }
        if (mysli) { p.mysli = true; p.brwi = 6; p.rekaL = -20; }
        if (mowi) {
            p.usta = .12 + .88 * Math.abs(Math.sin(t * 10.5) * Math.sin(t * 6.1 + 1));
            p.rekaL = -30 + 22 * Math.sin(t * 3.1);
            p.rekaP = -30 + 22 * Math.sin(t * 3.7 + 2);
            p.brwi = 3 + 3 * Math.sin(t * 2.7);
            p.kat = 2 * Math.sin(t * 2.3);
        }
        if (idzie != 0 && !spi && !mowi && !mysli) {
            double r = Math.sin(t * 9);
            p.nogaL = 24 * Math.max(0, r);
            p.nogaP = 24 * Math.max(0, -r);
            p.patrzyX = idzie;
            p.patrzyY = .1;
            p.rekaL = -45 + 28 * r;
            p.rekaP = -45 - 28 * r;
            p.kat = -6 * idzie + 3 * r;
            p.brwi = 2;
        }
        if (pedzel && !spi) {
            p.pedzel = true;
            p.mysli = false;
            p.rekaP = 35 + 28 * Math.sin(t * 5);
            p.patrzyX = .8;
            p.patrzyY = -.2 - .4 * Math.sin(t * 5);
        }
        if (t > minaDo) mina = "";
        if (!mina.isEmpty() && !spi && !mysli) {
            p.mina = mina;
            if (mina.equals("wesoly")) p.radosne = true;
            else if (mina.equals("zdziwiony")) p.brwi += 12;
            else if (mina.equals("smutny")) { p.kat = 3; p.rekaL = p.rekaP = -72; }
        }
        if (spi || zajety() || slucha) nuda = t + 60 + 90 * los.nextDouble();
        else if (t > nuda) { ruch = new String[]{"skocz", "pomachaj", "obrot"}[los.nextInt(3)]; start = t; }

        if (ruch != null) {
            double f = (t - start) / CZASY.get(ruch);
            if (f >= 1) ruch = null;
            else ruszaj(p, Math.max(0, f), t);
        }
        return p;
    }

    private void ruszaj(Poza p, double f, double t) {
        double s = t - start;
        switch (ruch) {
            case "skocz": case "salto": {
                double q = ruch.equals("skocz") ? (f * 2) % 1 : f;
                if (q < .18) {
                    double g = Math.sin(q / .18 * Math.PI / 2);
                    p.sy = 1 - .2 * g;
                    p.sx = 1 + .12 * g;
                    p.rekaL = p.rekaP = -75;
                } else if (q > .86) {
                    double g = Math.sin((q - .86) / .14 * Math.PI);
                    p.sy = 1 - .16 * g;
                    p.sx = 1 + .1 * g;
                } else {
                    double lot = (q - .18) / .68;
                    p.sy = 1.05;
                    p.sx = .96;
                    p.rekaL = p.rekaP = 62;
                    p.nogaL = p.nogaP = 12;
                    p.radosne = !mowi;
                    p.usta = Math.max(p.usta, .7);
                    if (ruch.equals("salto")) p.kat = -360 * plynnie(lot);
                    p.wGore = (ruch.equals("salto") ? .8 : .55) * 4 * lot * (1 - lot);
                }
                break;
            }
            case "obrot": p.kat = -360 * plynnie(f); p.rekaL = p.rekaP = 20; p.radosne = !mowi; break;
            case "tancz": {
                double r = s * 7.5;
                p.kat = 11 * Math.sin(r);
                p.rekaL = 25 + 50 * Math.sin(r);
                p.rekaP = 25 - 50 * Math.sin(r);
                p.nogaL = 20 * Math.max(0, Math.sin(r));
                p.nogaP = 20 * Math.max(0, -Math.sin(r));
                p.sy = 1 - .05 * Math.abs(Math.cos(r));
                p.sx = 1 + .03 * Math.abs(Math.cos(r));
                p.radosne = !mowi;
                p.usta = Math.max(p.usta, .35);
                break;
            }
            case "pomachaj": p.rekaP = 58 + 28 * Math.sin(s * 13); p.kat = -3; p.brwi = 5; p.usta = Math.max(p.usta, .4); break;
            case "smiej": {
                double r = s * 22;
                p.sy = 1 - .035 * Math.abs(Math.sin(r));
                p.sx = 1 + .02 * Math.abs(Math.sin(r));
                p.rekaL = p.rekaP = -15;
                p.kat = 4 * Math.sin(r / 4);
                p.radosne = true;
                p.usta = .55 + .3 * Math.abs(Math.sin(r));
                break;
            }
            case "kupa":
                if (s < 1.7) {
                    double g = Math.min(1, s / .4);
                    p.sy = 1 - .16 * g + .012 * Math.sin(s * 60);
                    p.sx = 1 + .1 * g;
                    p.rekaL = p.rekaP = -15;
                    p.mina = "zly";
                    p.powieki = .55 * g;
                } else {
                    p.kupa = Math.min(1, (s - 1.7) / .25);
                    p.mina = "zdziwiony";
                    p.patrzyX = s < 5.5 ? .9 : 0;
                    p.patrzyY = s < 5.5 ? .8 : 0;
                    p.kat = -3;
                }
                break;
            default: break;
        }
    }
}
