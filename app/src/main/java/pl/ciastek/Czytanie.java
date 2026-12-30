package pl.ciastek;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Tekst czytany na głos: układa kawałki z ekranu w akapity i zdania, i pamięta, gdzie skończył. */
final class Czytanie {
    static final class Kawalek {
        final String tekst;
        final int gora, dol;
        final boolean klika;
        Kawalek(String tekst, int gora, int dol, boolean klika) {
            this.tekst = tekst;
            this.gora = gora;
            this.dol = dol;
            this.klika = klika;
        }
        boolean obok(Kawalek k) { return Math.min(dol, k.dol) - Math.max(gora, k.gora) > Math.min(dol - gora, k.dol - k.gora) * .3; }
    }

    final List<String> zdania = new ArrayList<>();
    private final Set<String> bylo = new HashSet<>();
    int gdzie;

    /** Skleja kawałki w akapity. Przyciski i menu pomija, ale linki w środku zdania zostawia. */
    static List<String> akapity(List<Kawalek> l) {
        List<Kawalek> dobre = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) {
            Kawalek k = l.get(i);
            boolean przycisk = k.klika && k.tekst.length() < 40;
            if (przycisk) for (int j = i - 1; j <= i + 1; j += 2)
                if (j >= 0 && j < l.size() && !l.get(j).klika && l.get(j).tekst.length() >= 15 && k.obok(l.get(j))) przycisk = false;
            if (!przycisk && (k.tekst.length() > 2 || (!dobre.isEmpty() && k.obok(dobre.get(dobre.size() - 1))))) dobre.add(k);
        }
        List<String> a = new ArrayList<>();
        Kawalek przed = null;
        for (Kawalek k : dobre) {
            boolean dalszyCiag = przed != null && k.obok(przed) && !a.isEmpty();
            if (dalszyCiag) a.set(a.size() - 1, a.get(a.size() - 1) + (k.tekst.matches("^[,.;:!?)].*") ? "" : " ") + k.tekst);
            else a.add(k.tekst);
            przed = k;
        }
        int razem = 0;
        for (String s : a) razem += s.length();
        if (razem < 60) {                                            // same krótkie napisy: lepiej przeczytać wszystko
            a.clear();
            for (Kawalek k : l) if (k.tekst.length() > 1) a.add(k.tekst);
        }
        return a;
    }

    /** Dokłada nowe akapity. Zwraca false, gdy wszystko już było. */
    boolean dodaj(List<String> akapity) {
        boolean nowe = false;
        for (String a : akapity) {
            String czysty = a.replaceAll("https?://\\S+", "link").replaceAll("\\s+", " ").trim();
            if (czysty.isEmpty() || !czysty.matches("(?s).*[\\p{L}\\d].*") || !bylo.add(czysty)) continue;
            zdania.addAll(podziel(czysty));
            nowe = true;
        }
        return nowe;
    }

    /** Zdania najwyżej po 350 znaków, bo dłuższych synteza mowy nie lubi. */
    static List<String> podziel(String t) {
        List<String> surowe = new ArrayList<>(), l = new ArrayList<>();
        int od = 0;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<!\\b(?:np|tzn|tzw|itd|itp|dr|ul|św|nr|godz|prof|ok|im|r|w|m\\.in))[.!?…]+[”\"')]*\\s+(?=[\\p{Lu}\\d„\"(–-])").matcher(t);
        while (m.find()) {
            surowe.add(t.substring(od, m.end()).trim());
            od = m.end();
        }
        surowe.add(t.substring(od).trim());
        for (String s : surowe) {
            while (s.length() > 350) {
                int k = Math.max(s.lastIndexOf(", ", 340), s.lastIndexOf("; ", 340));
                if (k < 120) k = s.lastIndexOf(' ', 340);
                if (k < 120) k = 340;
                l.add(s.substring(0, k + 1).trim());
                s = s.substring(k + 1).trim();
            }
            if (!s.isEmpty()) l.add(s);
        }
        return l;
    }
}
