package pl.ciastek;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** latest.log, taki jak na komputerze. Można go wysłać z ekranu aplikacji. */
final class Dziennik {
    private static File plik;

    private Dziennik() {}

    static synchronized void otworz(Context c) {
        if (plik != null) return;
        plik = new File(c.getFilesDir(), "latest.log");
        if (plik.length() > 300_000) {
            File stary = new File(c.getFilesDir(), "poprzedni.log");
            stary.delete();
            plik.renameTo(stary);
        }
        final Thread.UncaughtExceptionHandler dalej = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((w, e) -> {
            StringWriter s = new StringWriter();
            e.printStackTrace(new PrintWriter(s));
            pisz("AWARIA: " + s);
            if (dalej != null) dalej.uncaughtException(w, e);
        });
    }

    static synchronized void pisz(String co) {
        Log.i("Ciastek", co);
        if (plik == null) return;
        try (Writer w = new OutputStreamWriter(new FileOutputStream(plik, true), StandardCharsets.UTF_8)) {
            w.write("[" + new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date()) + "] " + co + "\n");
        } catch (IOException ignored) {
            // brak miejsca na log nie może zepsuć reszty
        }
    }

    static synchronized String czytaj() {
        if (plik == null || !plik.exists()) return "";
        try (FileInputStream in = new FileInputStream(plik)) {
            String s = Gemini.czytaj(in);
            return s.length() > 60_000 ? s.substring(s.length() - 60_000) : s;
        } catch (IOException e) {
            return "";
        }
    }
}
