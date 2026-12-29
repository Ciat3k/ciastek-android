package pl.ciastek;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Składa wypowiedź z kawałków i czeka, aż naprawdę skończysz mówić. Zdanie kończy dopiero kilka sekund
 * ciszy, a gdy urywa się na "i", "że" albo "bo", czeka dwa razy dłużej.
 */
final class Zdanie {
    /** Rozpoznawanie mowy (Vosk). Osobno, żeby dało się je podmienić w testach. */
    interface Ucho {
        boolean przyjmij(short[] probki, int ile);
        String calosc();
        String czesc();
        String koniec();
        void odNowa();
    }

    private static final Pattern NIEDOKONCZONE = Pattern.compile("(^|\\s)(i|a|że|bo|ale|lub|albo|oraz|żeby|gdy|jak|kiedy|"
            + "jeśli|który|która|które|to|wtedy|w|we|na|z|ze|do|o|od|po|za|przez|dla|czy|więc|czyli|tylko|np|ten|ta|mój|moja)$");
    private static final Pattern OD_RAZU = Pattern.compile(
            "((ciastek|ciastku) )?(stop|głośniej|ciszej|pauza|tak|nie|podskocz|wycisz|wstecz)");

    private final Ucho ucho;
    volatile double cisza = 1.3;
    private double tlo = 150, ciszaTeraz, bezZmian;
    private final List<String> kawalki = new ArrayList<>();
    private String czesc = "";

    Zdanie(Ucho ucho) { this.ucho = ucho; }

    void odNowa() {
        kawalki.clear();
        czesc = "";
        ciszaTeraz = bezZmian = 0;
        ucho.odNowa();
    }

    static double glosnosc(short[] p, int ile) {
        long suma = 0;
        int n = 0;
        for (int i = 0; i < ile; i += 4, n++) suma += Math.abs(p[i]);
        return n == 0 ? 0 : (double) suma / n;
    }

    /** null = mówisz albo czekam, "" = sama cisza, inaczej gotowe zdanie. */
    String dodaj(short[] probki, int ile, double sekundy) {
        double glosno = glosnosc(probki, ile);
        boolean zmiana;
        if (ucho.przyjmij(probki, ile)) {
            String t = ucho.calosc();
            zmiana = !t.isEmpty() && !t.equals(czesc);
            if (!t.isEmpty()) kawalki.add(t);
            czesc = "";
        } else {
            String c = ucho.czesc();
            zmiana = !c.isEmpty() && !c.equals(czesc);
            czesc = c;
        }
        if (kawalki.isEmpty() && czesc.isEmpty()) {
            tlo = .95 * tlo + .05 * Math.min(glosno, 1500);
            ciszaTeraz = bezZmian = 0;
            return "";
        }
        if (zmiana) {
            ciszaTeraz = bezZmian = 0;
            return null;
        }
        bezZmian += sekundy;
        // Głos bez rozpoznanych słów, np. angielska nazwa, też jest mówieniem, ale nie w nieskończoność
        if (glosno > Math.max(250, 2.2 * tlo) && bezZmian < 4) ciszaTeraz = Math.max(0, ciszaTeraz - sekundy);
        else ciszaTeraz += sekundy;
        String calosc = razem();
        double potrzeba = OD_RAZU.matcher(calosc).matches() ? Math.min(cisza, .6)
                : calosc.contains(" ") && NIEDOKONCZONE.matcher(calosc).find() ? 2 * cisza : cisza;
        if (ciszaTeraz + 1e-6 < potrzeba) return null;
        if (!czesc.isEmpty()) {
            czesc = ucho.koniec();
            calosc = razem();
        }
        odNowa();
        return calosc;
    }

    private String razem() {
        String k = String.join(" ", kawalki);
        return czesc.isEmpty() ? k : k.isEmpty() ? czesc : k + " " + czesc;
    }
}
