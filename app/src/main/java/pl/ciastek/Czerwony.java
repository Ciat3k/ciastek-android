package pl.ciastek;

import java.util.ArrayDeque;

/** Szuka na zrzucie okrągłego czerwonego przycisku z białym kwadratem, czyli "zatrzymaj nagrywanie". Bez Androida, więc da się to testować. */
final class Czerwony {
    private static boolean czerwony(int p) {
        int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
        return r > 170 && r - g > 85 && r - b > 80;
    }

    private static boolean bialy(int p) { return (p >> 16 & 255) > 215 && (p >> 8 & 255) > 205 && (p & 255) > 205; }

    /** Środek największej czerwonej plamy w prostokącie albo null. Tylko dla nakładki samego nagrywania. */
    static int[] plama(int[] px, int w, int h, int x0, int y0, int x1, int y1) {
        long sx = 0, sy = 0, ile = 0;
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++) for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) if (czerwony(px[y * w + x])) {
            sx += x;
            sy += y;
            ile++;
        }
        return ile < 12 ? null : new int[]{(int) (sx / ile), (int) (sy / ile)};
    }

    /** {x, y} środka przycisku albo null. Czerwony kwadracik z powiadomienia ani plama na zdjęciu się nie liczą. */
    static int[] stop(int[] px, int w, int h) {
        boolean[] byl = new boolean[px.length];
        int[] naj = null;
        int krotszy = Math.min(w, h), pole = 0;
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int s = 0; s < px.length; s++) {
            if (byl[s] || !czerwony(px[s])) continue;
            int x0 = w, x1 = 0, y0 = h, y1 = 0, ile = 0;
            byl[s] = true;
            q.add(s);
            while (!q.isEmpty()) {
                int i = q.poll(), x = i % w, y = i / w;
                ile++;
                x0 = Math.min(x0, x);
                x1 = Math.max(x1, x);
                y0 = Math.min(y0, y);
                y1 = Math.max(y1, y);
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = x + d[0], ny = y + d[1], n = ny * w + nx;
                    if (nx >= 0 && ny >= 0 && nx < w && ny < h && !byl[n] && czerwony(px[n])) {
                        byl[n] = true;
                        q.add(n);
                    }
                }
            }
            int sz = x1 - x0 + 1, wy = y1 - y0 + 1, sx = (x0 + x1) / 2, sy = (y0 + y1) / 2;
            if (sz < krotszy * .06 || sz > krotszy * .2 || Math.abs(sz - wy) > sz * .15 || !bialy(px[sy * w + sx])) continue;
            int r = sz * 48 / 100;                                    // rogi puste, a boki czerwone, czyli koło, nie kwadrat
            if (czerwony(px[(sy - r) * w + sx - r]) || czerwony(px[(sy + r) * w + sx + r]) || !czerwony(px[sy * w + sx - sz * 38 / 100])) continue;
            if (ile > pole) {
                pole = ile;
                naj = new int[]{sx, sy};
            }
        }
        return naj;
    }
}
