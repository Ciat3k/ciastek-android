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
            for (int i = 0; i < 300 && EkranService.ja == null; i++) SystemClock.sleep(200);
            EkranService e = EkranService.ja;
            pisz("patrzenie przed awariami: " + (e != null));
            for (int proba = 1; proba < 4; proba++) {
                for (android.app.ActivityManager.RunningAppProcessInfo x : ((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getRunningAppProcesses())
                    if (x.processName.endsWith(":lektor")) android.os.Process.sendSignal(x.pid, 11);
                t = SystemClock.elapsedRealtime();
                for (int i = 0; i < 100 && awarie.get() < proba; i++) SystemClock.sleep(50);
                String w = czytaj(p, "Po awarii numer " + proba);
                pisz("awaria " + awarie + ", znowu czyta po " + (SystemClock.elapsedRealtime() - t) + " ms: " + w);
                int bylo = kwestie.get();
                for (int i = 0; i < 20 && kwestie.get() == bylo; i++) {
                    p.mow("Wróciłem.", 1.18f);
                    SystemClock.sleep(1000);
                }
                pisz("glos po awarii: " + (kwestie.get() > bylo));
                SystemClock.sleep(proba == 2 ? 0 : 5000);
            }
            pisz("patrzenie po 3 awariach: " + (e != null && EkranService.ja == e));
            int dobre = 0;
            if (e != null) for (int i = 0; i < 1200; i++) {
                long s = SystemClock.elapsedRealtime();
                Bitmap b = e.klatka(new int[1]);
                if (b != null) {
                    dobre++;
                    p.czytaj(b);
                    b.recycle();
                }
                if (i % 200 == 0) pisz("klatka " + i + " dobre " + dobre + " pliki " + pliki() + " pamiec natywna " + Debug.getNativeHeapAllocatedSize() / 1048576 + " MB, java "
                        + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576 + " MB, watki " + Thread.activeCount());
                SystemClock.sleep(Math.max(1, 345 - (SystemClock.elapsedRealtime() - s)));
            }
            pisz("klatki " + dobre + ", patrzenie dalej dziala: " + (EkranService.ja != null));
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
