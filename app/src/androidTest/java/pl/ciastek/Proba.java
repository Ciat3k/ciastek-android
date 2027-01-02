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
            com.k2fsa.sherpa.onnx.OfflineTtsConfig u = new com.k2fsa.sherpa.onnx.OfflineTtsConfig();
            File f = new File(c.getFilesDir(), "lektor/meski_wg_glos");
            u.getModel().getVits().setModel(new File(f, "model.onnx").getPath());
            u.getModel().getVits().setTokens(new File(f, "tokens.txt").getPath());
            u.getModel().getVits().setDataDir(new File(f, "espeak-ng-data").getPath());
            u.getModel().setNumThreads(4);
            com.k2fsa.sherpa.onnx.OfflineTts glos = new com.k2fsa.sherpa.onnx.OfflineTts(null, u);
            java.util.Random los = new java.util.Random(5);
            String smieci = "ậệạẹớőōñćşţžšøßþðưđầủ+=#@&*()[]{}<>|\\/0123456789.,;:?!…-–'\"lIiıjłtf  ";
            List<String> zdania = new java.util.ArrayList<>();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(getContext().getAssets().open("kwestie.txt"), "UTF-8"))) {
                for (String l; (l = r.readLine()) != null; ) if (!l.startsWith("#") && l.length() > 3) zdania.add(l);
            }
            int ile = 0;
            long koniec = SystemClock.elapsedRealtime() + 420_000;
            for (int tura = 1; tura < 9 && SystemClock.elapsedRealtime() < koniec; tura++) for (String z : zdania) {
                if (SystemClock.elapsedRealtime() > koniec) break;
                StringBuilder s = new StringBuilder(z);
                for (int i = 0; i < tura * 2; i++) {
                    int g = los.nextInt(s.length());
                    if (los.nextInt(4) == 0 && s.length() > 4) s.deleteCharAt(g);
                    else s.setCharAt(g, smieci.charAt(los.nextInt(smieci.length())));
                }
                if (tura % 2 == 1) s.append(smieci.charAt(los.nextInt(25)));
                String t2 = GlosLektora.bezpieczny(s.toString());
                Log.i("PROBA", "mowie: " + t2);
                for (Uczucia.Kawalek k : Uczucia.podziel(t2)) Uczucia.zagraj(glos.generate(k.tekst, 0, 1.6f).getSamples(), 22050, k, true);
                if (++ile % 200 == 0) pisz("popsute napisy: " + ile);
            }
            pisz("popsute napisy razem: " + ile + ", bez wywrotki");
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
