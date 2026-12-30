package pl.ciastek;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rozumie "przypomnij mi jutro o 8:30 o plecaku". Bez Androida, więc da się to testować. */
final class Kiedy {
    private static final String[] DNI = {"poniedziałek", "wtorek", "środę", "czwartek", "piątek", "sobotę", "niedzielę"};
    final LocalDateTime czas;
    final String co;

    private Kiedy(LocalDateTime czas, String co) {
        this.czas = czas;
        this.co = co;
    }

    /** null, gdy nie ma czasu podanego cyframi (wtedy zamieni go na cyfry AI). */
    static Kiedy z(String oryg, LocalDateTime teraz) {
        oryg = oryg.replaceAll("[\\[\\]]", "");
        Matcher m = Pattern.compile("(?iu)(?:(?:hej|no|dobra|proszę|możesz) )*(?:przypomnij|przypomnieć)(?: mi)?\\s+(.+)").matcher(oryg.trim());
        if (!m.matches()) return null;
        String t = m.group(1);
        m = Pattern.compile("(\\d{4})-(\\d{2})-(\\d{2}) (\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*(.*)").matcher(t);
        if (m.matches()) {
            try {
                LocalDateTime d = LocalDateTime.of(liczba(m.group(1)), liczba(m.group(2)), liczba(m.group(3)), liczba(m.group(4)), liczba(m.group(5)));
                if (d.isBefore(teraz.minusMinutes(2))) return null;
                return new Kiedy(d.isAfter(teraz) ? d : teraz.plusSeconds(10).withNano(0), tresc(m.group(6)));
            } catch (java.time.DateTimeException e) {
                return null;
            }
        }
        m = Pattern.compile("(?iu)(.*?)\\bza\\s+(.+)").matcher(t);
        if (m.matches()) {
            Tekst.Czas c = Tekst.czas(Tekst.male(m.group(2)));
            if (c.sekundy > 0) {
                String reszta = Tekst.male(m.group(2)).endsWith(" o " + c.reszta) ? "o " + c.reszta : c.reszta;
                String przed = m.group(1).trim();
                return new Kiedy(teraz.plusSeconds(c.sekundy).withNano(0), tresc(przed.isEmpty() ? reszta : przed));
            }
        }
        m = Pattern.compile("(?iu)\\bo(?:koło)?\\s+(?:godzinie\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?(?![\\d:.]\\d)(?=\\s|,|$)").matcher(t);
        if (!m.find() || liczba(m.group(1)) > 23) return null;
        int godz = liczba(m.group(1)), min = m.group(2) == null ? 0 : liczba(m.group(2));
        if (min > 59) return null;
        String reszta = (t.substring(0, m.start()) + " " + t.substring(m.end())).trim(), male = " " + Tekst.male(reszta) + " ";
        if (godz < 12 && male.matches(".*\\b(wieczorem|po południu)\\b.*")) godz += 12;
        LocalDate dzien = teraz.toLocalDate();
        boolean podany = true;
        if (male.contains(" pojutrze ")) dzien = dzien.plusDays(2);
        else if (male.contains(" jutro ")) dzien = dzien.plusDays(1);
        else {
            podany = male.matches(".* (dziś|dzisiaj) .*");
            for (int i = 0; i < 7; i++) if (male.matches(".* we? " + DNI[i] + " .*")) {
                int za = (i + 1 - dzien.getDayOfWeek().getValue() + 7) % 7;
                dzien = dzien.plusDays(za == 0 && !dzien.atTime(godz, min).isAfter(teraz) ? 7 : za);
                podany = true;
            }
        }
        LocalDateTime d = dzien.atTime(godz, min);
        if (!d.isAfter(teraz)) {
            if (podany) return null;
            d = d.plusDays(1);
        }
        reszta = reszta.replaceAll("(?iu)\\b(pojutrze|jutro|dziś|dzisiaj|rano|wieczorem|po południu|we? (poniedziałek|wtorek|środę|czwartek|piątek|sobotę|niedzielę))(?!\\p{L})", " ");
        return new Kiedy(d, tresc(reszta));
    }

    private static int liczba(String s) { return Integer.parseInt(s); }

    static String tresc(String s) {
        s = s.replaceAll("[\\t\\n]+", " ").replaceAll("\\s+", " ").trim().replaceFirst("^[,:\\s]+", "").replaceFirst("(?iu)^(że|żeby|żebym)\\s+", "").replaceFirst("(?iu)^o\\s+", "Pamiętaj o ").replaceAll("[\\s,.]+$", "");
        return s.isEmpty() ? "Miałem Ci przypomnieć" : s;
    }

    static String opis(LocalDateTime d, LocalDateTime teraz) {
        long dni = d.toLocalDate().toEpochDay() - teraz.toLocalDate().toEpochDay();
        String o = "o " + d.format(DateTimeFormatter.ofPattern("H:mm", Locale.ROOT));
        return dni == 0 ? "dziś " + o : dni == 1 ? "jutro " + o : d.format(DateTimeFormatter.ofPattern("d MMMM", Tekst.PL)) + " " + o;
    }
}
