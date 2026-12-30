package pl.ciastek;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/** Rysuje Ciastka w układzie 400 x 400. Samo ciastko jest gotowym obrazkiem, więc klatka jest tania. */
final class Rysownik {
    private static final int KONTUR = Color.rgb(60, 31, 18), CZEKOLADA = Color.rgb(84, 46, 26);
    private static final int BIEL = Color.rgb(255, 250, 240), BUTY = Color.rgb(214, 64, 58), NIEBIESKI = Color.rgb(38, 92, 170);
    private static final float SX = 200, SY = 190, R = 112;
    private static final float[][] KAWALKI = {{128, 128, 15}, {182, 100, 13}, {232, 112, 12}, {105, 188, 13}, {128, 250, 14},
            {180, 280, 12}, {236, 274, 14}, {284, 232, 13}, {294, 176, 12}, {268, 140, 6}, {268, 262, 6}, {146, 274, 6}};

    private final Bitmap cialo;
    private final Paint pelny = new Paint(Paint.ANTI_ALIAS_FLAG), linia = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint obrazek = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF pole = new RectF();
    private final Path sciezka = new Path();
    private Canvas c;

    Rysownik(int bokPikseli) {
        linia.setStyle(Paint.Style.STROKE);
        linia.setStrokeCap(Paint.Cap.ROUND);
        linia.setStrokeJoin(Paint.Join.ROUND);
        int bok = Math.max(200, Math.min(900, bokPikseli));
        cialo = Bitmap.createBitmap(bok, bok, Bitmap.Config.ARGB_8888);
        c = new Canvas(cialo);
        c.scale(bok / 400f, bok / 400f);
        rysujCialo();
    }

    private static Path ksztalt(float mniej) {
        Path p = new Path();
        for (int i = 0; i < 180; i++) {
            double k = i / 180.0 * 2 * Math.PI, r = R - mniej + 2.6 * Math.sin(k * 7) + 1.8 * Math.sin(k * 11 + 1);
            float x = (float) (SX + r * Math.cos(k)), y = (float) (SY + r * Math.sin(k));
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        Path gryz = new Path();
        gryz.addCircle(282, 92, 30 + mniej, Path.Direction.CW);
        gryz.addCircle(308, 124, 22 + mniej, Path.Direction.CW);
        p.op(gryz, Path.Op.DIFFERENCE);
        return p;
    }

    private void rysujCialo() {
        pelny.setColor(KONTUR);
        c.drawPath(ksztalt(0), pelny);
        c.save();
        c.clipPath(ksztalt(4.5f));
        pelny.setShader(new RadialGradient(SX - 26, SY - 32, 165, new int[]{Color.rgb(252, 210, 140),
                Color.rgb(228, 160, 84), Color.rgb(176, 100, 42)}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 400, 400, pelny);
        pelny.setShader(null);
        Random los = new Random(7);
        int[] kolory = {Color.rgb(250, 212, 150), Color.rgb(190, 118, 56), Color.rgb(206, 134, 68)};
        for (int i = 0; i < 130; i++) {
            float r = .8f + 1.6f * los.nextFloat();
            elipsa(85 + 230 * los.nextFloat(), 75 + 230 * los.nextFloat(), r, r, kolory[los.nextInt(3)]);
        }
        for (float[] k : KAWALKI) {
            float r = k[2];
            elipsa(k[0], k[1] + 1.5f, r + 1.5f, (r + 1.5f) * .9f, Color.rgb(158, 90, 40));
            elipsa(k[0], k[1], r, r * .9f, KONTUR);
            elipsa(k[0] - .5f, k[1] - .8f, r * .84f, r * .76f, CZEKOLADA);
            elipsa(k[0] - r * .28f, k[1] - r * .36f, r * .26f, r * .23f, Color.rgb(150, 96, 64));
        }
        c.restore();
    }

    private void elipsa(double x, double y, double rx, double ry, int kolor) {
        pelny.setColor(kolor);
        pole.set((float) (x - rx), (float) (y - ry), (float) (x + rx), (float) (y + ry));
        c.drawOval(pole, pelny);
    }

    private void lamana(int kolor, double grubosc, double... p) {
        sciezka.rewind();
        sciezka.moveTo((float) p[0], (float) p[1]);
        for (int i = 2; i < p.length; i += 2) sciezka.lineTo((float) p[i], (float) p[i + 1]);
        linia.setColor(kolor);
        linia.setStrokeWidth((float) grubosc);
        c.drawPath(sciezka, linia);
    }

    private void luk(double x0, double y0, double x1, double y1, double od, double doKata, double grubosc, int kolor) {
        linia.setColor(kolor);
        linia.setStrokeWidth((float) grubosc);
        pole.set((float) x0, (float) y0, (float) x1, (float) y1);
        c.drawArc(pole, (float) od, (float) (doKata - od), false, linia);
    }

    /** Rysuje pozę na płótnie, na którym 400 jednostek to cały bok. */
    void rysuj(Canvas plotno, Animator.Poza p) {
        c = plotno;
        c.save();
        c.rotate((float) -p.kat, SX, SY + 15);
        c.scale((float) p.sx, (float) p.sy, SX, 356);

        for (int s = -1; s <= 1; s += 2) {
            double u = s < 0 ? p.nogaL : p.nogaP, x = SX + s * 36, y = 338 - u;
            lamana(KONTUR, 13, SX + s * 32, 290, x, y);
            elipsa(x + s * 7, y + 3, 24, 15, KONTUR);
            elipsa(x + s * 7, y + 2, 20, 11, BUTY);
            elipsa(x + s * 3, y - 2, 8, 3.5, Color.rgb(240, 128, 116));
        }
        for (int s = -1; s <= 1; s += 2) {
            double a = Math.toRadians(s < 0 ? p.rekaL : p.rekaP), bx = SX + s * 102, by = 206;
            double lx = bx + s * 24 * Math.cos(a * .6), ly = by - 24 * Math.sin(a * .6);
            double dx = lx + s * 25 * Math.cos(a), dy = ly - 25 * Math.sin(a);
            lamana(KONTUR, 12, bx - s * 8, by, lx, ly, dx, dy);
            if (p.pedzel && s > 0) {
                lamana(KONTUR, 11, dx - 14, dy + 22, dx + 24, dy - 38);
                lamana(Color.rgb(222, 178, 110), 6, dx - 14, dy + 22, dx + 24, dy - 38);
                elipsa(dx + 29, dy - 47, 12, 14, KONTUR);
                elipsa(dx + 29, dy - 47, 8.5, 10.5, Color.rgb(139, 77, 255));
            }
            elipsa(dx, dy, 16, 16, KONTUR);
            elipsa(dx, dy, 12, 12, BIEL);
        }
        if (p.kupa > 0) kupa(p);
        pole.set(0, 0, 400, 400);
        c.drawBitmap(cialo, null, pole, obrazek);
        for (int s = -1; s <= 1; s += 2) oko(p, s);
        usta(p);
        if (p.sluchawki) {
            luk(92, 74, 308, 292, 200, 340, 17, KONTUR);
            luk(92, 74, 308, 292, 200, 340, 10, Color.rgb(70, 76, 96));
            for (int s = -1; s <= 1; s += 2) {
                elipsa(SX + s * 110, 182, 21, 32, KONTUR);
                elipsa(SX + s * 110, 182, 16, 27, Color.rgb(52, 178, 160));
            }
        }
        stroj(p.stroj);
        if (p.czapka && !p.stroj.matches("korona|impreza|dynia")) czapka();
        if (p.okulary) {
            double r = 34 + 2.5 * Math.sin(p.czas * 4);
            elipsa(84, 76, r, r, KONTUR);
            elipsa(84, 76, r - 5, r - 5, NIEBIESKI);
            elipsa(84, 76, 21, 13, Color.WHITE);
            elipsa(84 + 5 * Math.sin(p.czas * 1.7), 76, 9, 9, KONTUR);
        }
        if (p.mysli) for (int i = 0; i < 3; i++) {
            double y = 42 - 9 * Math.max(0, Math.sin(p.czas * 5 - i * .8));
            elipsa(172 + i * 28, y, 11, 11, KONTUR);
            elipsa(172 + i * 28, y, 7.5, 7.5, BIEL);
        }
        if (p.spi) for (int i = 0; i < 3; i++) {
            double f = (p.czas * .45 + i / 3.0) % 1, x = 290 + 45 * f + 5 * Math.sin(f * 9), y = 110 - 85 * f, r = 5 + 9 * f;
            lamana(KONTUR, 9, x - r, y - r, x + r, y - r, x - r, y + r, x + r, y + r);
            lamana(BIEL, 4.5, x - r, y - r, x + r, y - r, x - r, y + r, x + r, y + r);
        }
        c.restore();
    }

    private void oko(Animator.Poza p, int s) {
        double x = SX + s * 34, y = 178;
        if (p.radosne) luk(x - 19, y - 14, x + 19, y + 22, 195, 345, 7, KONTUR);
        else if (p.powieki > .85) luk(x - 19, y - 16, x + 19, y + 12, 20, 160, 6, KONTUR);
        else {
            double h = 29 * (1 - p.powieki), zr = Math.min(14, h), px = x + p.patrzyX * 7 - s * 2, py = y + p.patrzyY * 9;
            elipsa(x, y, 25, h + 4, KONTUR);
            elipsa(x, y, 21.5, h, Color.WHITE);
            elipsa(px, py, 14, zr, Color.rgb(48, 26, 18));
            if (h > 14) {
                elipsa(px - 5, py - 6, 5, 5, Color.WHITE);
                elipsa(px + 5, py + 5, 2.5, 2.5, Color.rgb(230, 210, 200));
            }
        }
        if (p.okulary) {
            luk(x - 30, y - 33, x + 30, y + 33, 0, 360, 7, NIEBIESKI);
            if (s == 1) luk(SX - 8, 170, SX + 8, 186, 200, 340, 6, NIEBIESKI);
        }
        double b = p.brwi + (p.okulary ? 6 : 0);
        int skos = p.mina.equals("smutny") ? -8 : p.mina.equals("zly") ? 9 : 0;
        if (skos != 0) lamana(KONTUR, 6, x + s * 17, 135 - b - skos, x - s * 14, 135 - b + skos);
        else luk(x - 18, 130 - b, x + 18, 156 - b, 215, 325, 6, KONTUR);
        elipsa(x + s * 25, 214, 13, 8, Color.rgb(240, 134, 104));
    }

    private void usta(Animator.Poza p) {
        double u = p.usta;
        if (u > .08) {
            double w = 24 - 4 * u, h = 8 + 26 * u;
            polkole(w + 4, h + 4, 212, KONTUR);
            c.save();
            polkole(w, h, 216, Color.rgb(116, 26, 30));
            c.clipPath(sciezka);
            elipsa(SX, 216 + h * 1.04, w * .64, h * .46, Color.rgb(238, 110, 108));
            pelny.setColor(Color.WHITE);
            c.drawRect((float) (SX - w * .68), 216, (float) (SX + w * .68), (float) (216 + h * .2), pelny);
            c.restore();
        } else if (p.mina.equals("smutny") || p.mina.equals("zly")) luk(SX - 20, 222, SX + 20, 254, 205, 335, 6, KONTUR);
        else if (p.spi || p.mina.equals("zdziwiony")) elipsa(SX, 226, 7, 6, KONTUR);
        else luk(SX - 24, 194, SX + 24, 236, 25, 155, 6, KONTUR);
    }

    /** Buzia: góra płaska, dół okrągły. Zostawia kształt w "sciezka". */
    private void polkole(double w, double h, double gora, int kolor) {
        sciezka.rewind();
        pole.set((float) (SX - w), (float) (gora - h), (float) (SX + w), (float) (gora + h));
        sciezka.addArc(pole, 0, 180);
        sciezka.close();
        pelny.setColor(kolor);
        c.drawPath(sciezka, pelny);
    }

    private void wielokat(int kolor, float... p) {
        sciezka.rewind();
        sciezka.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) sciezka.lineTo(p[i], p[i + 1]);
        sciezka.close();
        pelny.setColor(kolor);
        c.drawPath(sciezka, pelny);
    }

    private void stroj(String s) {
        switch (s) {
            case "muszka":
                for (int k = 4; k >= 0; k -= 4) {
                    int kolor = k > 0 ? KONTUR : Color.rgb(139, 77, 255);
                    for (int i = -1; i <= 1; i += 2) wielokat(kolor, SX, 284, SX + i * (36 + k), 266 - k, SX + i * (36 + k), 302 + k);
                    elipsa(SX, 284, 9 + k, 10 + k, kolor);
                }
                elipsa(SX - 3, 281, 3, 3, Color.rgb(200, 170, 255));
                break;
            case "szalik":
                for (int i = 0; i < 2; i++) {
                    int kolor = i == 0 ? KONTUR : Color.rgb(46, 140, 126), g = i == 0 ? 36 : 27;
                    lamana(kolor, g, 112, 262, 155, 283, 200, 289, 245, 283, 288, 262);
                    lamana(kolor, g, 250, 284, 264, 326);
                }
                for (int[] x : new int[][]{{140, 276}, {182, 287}, {226, 286}, {266, 273}}) lamana(Color.rgb(250, 226, 170), 7, x[0] - 3, x[1] - 9, x[0] + 3, x[1] + 9);
                lamana(Color.rgb(250, 226, 170), 7, 251, 314, 273, 308);
                break;
            case "ciemne":
                lamana(KONTUR, 12, 110, 158, 290, 158);
                for (int i = -1; i <= 1; i += 2) {
                    elipsa(SX + i * 36, 178, 36, 37, KONTUR);
                    elipsa(SX + i * 36, 178, 31, 32, Color.rgb(44, 40, 58));
                    lamana(Color.rgb(150, 150, 180), 6, SX + i * 36 - 17, 170, SX + i * 36 - 5, 160);
                }
                break;
            case "korona":
                wielokat(KONTUR, 134, 106, 124, 34, 164, 66, 200, 20, 236, 66, 276, 34, 266, 106);
                wielokat(Color.rgb(250, 200, 66), 141, 98, 134, 50, 166, 77, 200, 34, 234, 77, 266, 50, 259, 98);
                for (int i = -1; i <= 1; i++) {
                    elipsa(SX + i * 40, i == 0 ? 84 : 88, 9, 9, KONTUR);
                    elipsa(SX + i * 40, i == 0 ? 84 : 88, 6, 6, i == 0 ? Color.rgb(90, 190, 240) : Color.rgb(224, 68, 74));
                }
                break;
            case "impreza":
                wielokat(KONTUR, 142, 106, 208, 14, 262, 100);
                wielokat(Color.rgb(255, 94, 150), 151, 100, 208, 26, 252, 95);
                elipsa(186, 82, 8, 8, Color.rgb(255, 226, 90));
                elipsa(216, 62, 8, 8, Color.rgb(110, 220, 250));
                elipsa(222, 88, 8, 8, Color.rgb(255, 226, 90));
                elipsa(205, 46, 8, 8, Color.rgb(190, 130, 255));
                lamana(KONTUR, 22, 142, 106, 200, 100, 262, 100);
                lamana(BIEL, 14, 142, 106, 200, 100, 262, 100);
                elipsa(208, 20, 15, 15, KONTUR);
                elipsa(208, 20, 11, 11, Color.rgb(255, 226, 90));
                break;
            case "dynia":
                for (int i : new int[]{-1, 1, 0}) {
                    elipsa(SX + i * 28, 72, (i == 0 ? 24 : 26) + 4, 36, KONTUR);
                    elipsa(SX + i * 28, 72, i == 0 ? 24 : 26, 32, i == 0 ? Color.rgb(252, 156, 56) : Color.rgb(240, 134, 40));
                }
                lamana(KONTUR, 15, 200, 42, 208, 24);
                lamana(Color.rgb(96, 150, 70), 8, 200, 42, 208, 24);
                for (int i = -1; i <= 1; i += 2) wielokat(KONTUR, SX + i * 18 - 9, 72, SX + i * 18 + 9, 72, SX + i * 18, 58);
                lamana(KONTUR, 5, 178, 84, 190, 92, 200, 85, 210, 92, 222, 84);
                break;
            default:
        }
    }

    private void czapka() {
        wielokat(KONTUR, 124, 108, 150, 58, 196, 30, 262, 34, 306, 72, 272, 62, 262, 92);
        wielokat(Color.rgb(208, 44, 48), 131, 104, 155, 62, 198, 36, 258, 40, 290, 60, 262, 56, 254, 90);
        lamana(KONTUR, 32, 128, 112, 190, 92, 262, 88);
        lamana(BIEL, 24, 128, 112, 190, 92, 262, 88);
        elipsa(304, 76, 18, 18, KONTUR);
        elipsa(304, 76, 14, 14, BIEL);
    }

    private void kupa(Animator.Poza p) {
        double k = p.kupa, x = 330, y = 352;
        double[][] w = {{0, 40, 17}, {-20, 29, 14}, {-37, 18, 11}, {-50, 8, 9}};
        for (double[] e : w) elipsa(x, y + e[0] * k, e[1] * k + 4, e[2] * k + 4, KONTUR);
        for (double[] e : w) {
            elipsa(x, y + e[0] * k, e[1] * k, e[2] * k, Color.rgb(112, 64, 34));
            elipsa(x - e[1] * .35 * k, y + (e[0] - e[2] * .35) * k, e[1] * .3 * k, e[2] * .22 * k, Color.rgb(160, 104, 66));
        }
        for (int i = -1; i <= 1; i += 2) {
            double[] f = new double[8];
            for (int j = 0; j < 4; j++) {
                f[2 * j] = x + i * 22 + 5 * Math.sin(p.czas * 5 + j);
                f[2 * j + 1] = y - 66 - j * 9;
            }
            lamana(Color.rgb(120, 160, 70), 5, f);
        }
    }
}
