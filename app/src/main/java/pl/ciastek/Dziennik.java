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
        nowyDzien();
        final Thread.UncaughtExceptionHandler dalej = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((w, e) -> {
            StringWriter s = new StringWriter();
            e.printStackTrace(new PrintWriter(s));
            pisz("AWARIA: " + s);
            if (dalej != null) dalej.uncaughtException(w, e);
        });
    }

    /** Każdy dzień ma własny log, żeby wysyłany nie ciągnął się od pierwszego uruchomienia. */
    private static void nowyDzien() {
        SimpleDateFormat dzien = new SimpleDateFormat("yyyyMMdd", Locale.US);
        if (!plik.exists() || plik.length() < 300_000 && dzien.format(new Date(plik.lastModified())).equals(dzien.format(new Date())) && !bezDat()) return;
        File stary = new File(plik.getParentFile(), "poprzedni.log");
        stary.delete();
        plik.renameTo(stary);
    }

    /** Log sprzed wersji 1.0.31 nie miał dat. */
    private static boolean bezDat() {
        try (FileInputStream in = new FileInputStream(plik)) {
            byte[] b = new byte[4];
            return in.read(b) == 4 && b[3] == ':';
        } catch (IOException e) {
            return false;
        }
    }

    static synchronized void pisz(String co) {
        Log.i("Ciastek", co);
        if (plik == null) return;
        nowyDzien();
        try (Writer w = new OutputStreamWriter(new FileOutputStream(plik, true), StandardCharsets.UTF_8)) {
            w.write("[" + new SimpleDateFormat("dd.MM HH:mm:ss", Locale.US).format(new Date()) + "] " + co + "\n");
        } catch (IOException ignored) {
            // brak miejsca na log nie może zepsuć reszty
        }
    }

    static synchronized String czytaj() {
        if (plik == null || !plik.exists()) return "";
        try (FileInputStream in = new FileInputStream(plik)) {
            String s = Gemini.czytaj(in);
            if (s.length() <= 60_000) return s;
            StringBuilder awarie = new StringBuilder();             // opisy awarii zostają, nawet gdy reszta początku się nie mieści
            for (String l : s.substring(0, s.length() - 60_000).split("\n")) if (l.contains("] Zamknięcie z ") || l.contains("] Ślad: ") || l.contains("] AWARIA: ")) awarie.append(l).append('\n');
            return (awarie.length() > 12_000 ? awarie.substring(awarie.length() - 12_000) : awarie) + s.substring(s.length() - 60_000);
        } catch (IOException e) {
            return "";
        }
    }
}
