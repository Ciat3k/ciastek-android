package pl.ciastek;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import android.util.Log;

import java.io.File;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Próba na emulatorze: czytnik w osobnym procesie, jego awaria i wznowienie, a potem długie patrzenie na ekran. */
public final class Proba extends Instrumentation {
    private final StringBuilder o = new StringBuilder();

    @Override public void onCreate(Bundle b) { start(); }

    private void pisz(String t) {
        Log.i("PROBA", t);
        o.append(t).append('\n');
    }

    private static Bitmap napis(String t) {
        Bitmap b = Bitmap.createBitmap(1280, 360, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(b);
        k.drawColor(Color.BLACK);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextSize(52);
        k.drawText(t, 200, 250, p);
        return b;
    }

    private String czytaj(PomocnikLektora p, String t) throws Exception {
        for (int i = 0; i < 40; i++) {
            List<Napisy.Linia> l = p.czytaj(napis(t));
            if (l == null) continue;
            StringBuilder s = new StringBuilder();
            for (Napisy.Linia x : l) s.append(x.tekst).append(" [").append(x.x).append(',').append(x.y).append(',').append(x.wys).append(',').append(x.szer).append("] ");
            return s.toString();
        }
        return "BRAK";
    }

    private static int pliki() {
        String[] l = new File("/proc/self/fd").list();
        return l == null ? -1 : l.length;
    }

    @Override public void onStart() {
        try {
            Context c = getTargetContext();
            Dziennik.otworz(c);
            AtomicInteger kwestie = new AtomicInteger(), awarie = new AtomicInteger();
            PomocnikLektora p = new PomocnikLektora(c, kwestie::incrementAndGet, awarie::incrementAndGet);
            pisz("czyta: " + czytaj(p, "Ostatni raz mnie okradasz"));
            long t = SystemClock.elapsedRealtime();
            for (int i = 0; i < 50; i++) czytaj(p, "Kwestia numer " + i);
            pisz("50 odczytow: " + (SystemClock.elapsedRealtime() - t) + " ms, pliki " + pliki());
            GlosLektora.pobierz(c, "meski_wg_glos", null);
            p.wczytajGlos("meski_wg_glos");
            p.mow("Tylko raz! To cztery psy temu!", 1.18f);
            p.mow("Co ty tu robisz? Ja tylko… Nieważne.", 1.18f);
            for (int i = 0; i < 300 && kwestie.get() < 2; i++) SystemClock.sleep(100);
            pisz("powiedziane kwestie: " + kwestie + " z 2");
            for (String z : new String[]{"Ostrzegalam że te opary go dorwa.", "Musiał za cietbie zapłacić!", "W koñcu to moja rodzina.", "Ostrzegalam że te opary go dorwậ", "Raz siệ zdarzyło, Że pies zesrał mu się na trawnik.", "siệ", "ậ", "Widzę coś żywė ħ ő ű ưş", "Ждём 你好 😀 ok", "Wziełam te ¶§ rzeczy « tak »"}) {
                int b = kwestie.get(), a = awarie.get();
                for (int j = 0; j < 4 && awarie.get() == a; j++) {
                    p.mow(z, 1.18f);
                    for (int i = 0; i < 150 && kwestie.get() <= b + j && awarie.get() == a; i++) SystemClock.sleep(100);
                }
                SystemClock.sleep(1500);
                pisz((awarie.get() > a ? "WYWROTKA" : "ok") + " powiedziane " + (kwestie.get() - b) + ": " + z);
                if (awarie.get() > a) {
                    czytaj(p, "Wstaje");
                    SystemClock.sleep(6000);
                }
            }
            p.zamknij();
            Awarie.zapisz(c);
            pisz("DZIENNIK\n" + Dziennik.czytaj());
        } catch (Throwable x) {
            pisz("PADLO " + Log.getStackTraceString(x));
        }
        Bundle b = new Bundle();
        b.putString(REPORT_KEY_STREAMRESULT, o.toString());
        finish(-1, b);
    }
}
