package pl.ciastek;

/**
 * Wyłapuje bardzo cichą mowę po dotknięciu Ciastka. Mały model mowy szeptu nie rozumie, więc tu liczy się tylko
 * głośność względem ciszy w pokoju, a słowa rozpoznaje potem ktoś lepszy.
 */
final class Szept {
    private double tlo = -1, cisza, glosne;
    private int kawalki;
    private boolean zaczal;

    void odNowa() {
        cisza = glosne = 0;
        kawalki = 0;
        zaczal = false;
    }

    /** true = właśnie skończyło się zdanie. */
    boolean dodaj(short[] p, int ile, double sekundy, double potrzebaCiszy) {
        double g = Zdanie.glosnosc(p, ile);
        if (tlo < 0) tlo = Math.max(4, Math.min(g, 400));
        boolean slychac = g > Math.max(1.7 * tlo, tlo + 6);
        if (!slychac) tlo = .9 * tlo + .1 * g;                       // tło uczy się tylko z ciszy
        else if (g < tlo) tlo = g;
        if (!zaczal) {
            glosne = slychac ? glosne + sekundy : Math.max(0, glosne - sekundy / 2);
            if (glosne >= .25) {
                zaczal = true;
                cisza = 0;
            }
            return false;
        }
        kawalki++;
        if (slychac) {
            cisza = 0;
            glosne += sekundy;
        } else cisza += sekundy;
        if (cisza + 1e-6 < potrzebaCiszy && kawalki < 150) return false;
        boolean dobre = glosne >= .4;
        odNowa();
        return dobre;
    }

    boolean trwa() { return zaczal; }

    /** Jaka część głośnych kawałków ma ton głosu. Zwykła mowa ma go dużo, szept prawie wcale. */
    static double dzwiecznosc(Iterable<short[]> nagranie) {
        double szczyt = 0;
        for (short[] p : nagranie) szczyt = Math.max(szczyt, Zdanie.glosnosc(p, p.length));
        int glosne = 0, dzwieczne = 0;
        for (short[] p : nagranie) {
            if (Zdanie.glosnosc(p, p.length) < .3 * szczyt) continue;
            glosne++;
            if (ton(p) > .5) dzwieczne++;
        }
        return glosne == 0 ? 1 : (double) dzwieczne / glosne;
    }

    static boolean szeptem(Iterable<short[]> nagranie) { return dzwiecznosc(nagranie) < .2; }

    /** Najsilniejsza powtarzalność dźwięku między 75 a 400 Hz (autokorelacja przy 8 kHz). */
    private static double ton(short[] p) {
        int n = p.length / 2;
        double[] x = new double[n];
        double sr = 0;
        for (int i = 0; i < n; i++) sr += x[i] = (p[2 * i] + p[2 * i + 1]) / 2.0;
        sr /= n;
        double e = 0;
        for (int i = 0; i < n; i++) {
            x[i] -= sr;
            e += x[i] * x[i];
        }
        if (e < 1) return 0;
        double naj = 0;
        for (int d = 20; d <= 106 && d < n; d++) {
            double s = 0, a = 0, b = 0;
            for (int i = d; i < n; i++) {
                s += x[i] * x[i - d];
                a += x[i] * x[i];
                b += x[i - d] * x[i - d];
            }
            if (a > 0 && b > 0) naj = Math.max(naj, s / Math.sqrt(a * b));
        }
        return naj;
    }
}
