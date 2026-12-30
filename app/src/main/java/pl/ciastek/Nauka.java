package pl.ciastek;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Nauka z poradników: telefon tylko przekazuje link, a notatki robi Ciastek na komputerze, bo tam pisze kod. */
final class Nauka {
    private static final Pattern FILM = Pattern.compile("(?i)(?:youtube\\.com/(?:watch\\?(?:[^\\s#]*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([\\w-]{11})(?![\\w-])");
    private static final Pattern UCZ = Pattern.compile("(?:(?:no|to|dobra|weź|teraz|proszę|możesz) )*(?:(?:(?:po|na)?ucz(?:yć)? się (?:z |na )(?:tego|tej|ten|tym|poradnika|filmu)(?: (?:film\\S*|poradnik\\S*|tutorial\\S*|wideo|video|lekcj\\S*|materiał\\S*|kurs\\S*))?"
            + "|(?:obejrzyj|oglądaj|zobacz) (?:to|ten)(?: (?:film\\S*|poradnik|tutorial|wideo))? i (?:się )?(?:po|na)?ucz(?: się)?(?: z)?(?: tego)?)|(?:zrób|rób) (?:sobie )?notatki z tego ?(?:film\\S*|poradnik\\S*|tutorial\\S*)?)");
    private static final Pattern PYTA = Pattern.compile("(?:(?:powiedz|pokaż)(?: mi)?,? )?czego (?:się )?(?:już )?(?:się )?nauczyłeś(?: się)? z (?:poradnik|film|tutorial|youtub)\\S*(?: (?:o|na temat) .+)?|(?:pokaż|otwórz) (?:mi )?(?:swoje |twoje )?notatki z (?:poradnik|film|tutorial)\\S*");

    private Nauka() { }

    /** Numer filmu z YouTube albo "". */
    static String film(String tekst) {
        Matcher m = FILM.matcher(tekst == null ? "" : tekst);
        return m.find() ? m.group(1) : "";
    }

    static boolean chce(String k) { return UCZ.matcher(k).matches(); }

    static boolean pytaOPoradniki(String k) { return PYTA.matcher(k).matches(); }

    /** Wysyła link do komputera. Gdy komputer śpi, link czeka, aż się odezwie. */
    static String wyslij(Ustawienia u, String numer) {
        String kod = u.p.getString("pc_kod", "");
        if (kod.isEmpty()) return "Notatki robię na komputerze, bo tam piszę kod. Na komputerze powiedz Ciastkowi: połącz z telefonem, a kod wpisz w mojej aplikacji";
        try {
            Polaczenie p = new Polaczenie(kod);
            p.adres = u.p.getString("pc_adres", "");
            return przekaz(p, numer);
        } catch (IOException | java.security.GeneralSecurityException | RuntimeException e) {
            Dziennik.pisz("Nauka: " + e);
            u.p.edit().putString("nauka_czeka", numer).apply();
            return "Komputer teraz nie odpowiada. Zapamiętałem link i wyślę go, gdy Ciastek na komputerze się odezwie";
        }
    }

    private static String przekaz(Polaczenie p, String numer) throws IOException {
        String o = p.wyslij("{\"typ\":\"nauka\",\"czas\":" + System.currentTimeMillis() + ",\"tekst\":\"https://www.youtube.com/watch?v=" + numer + "\"}", 15000);
        String t = Tekst.wartosc(o, "tekst");
        if (t.isEmpty()) return "Ciastek na komputerze jeszcze tego nie umie. Zaktualizuj go: powiedz mu „sprawdź aktualizacje”";
        return "Komputer: " + t;
    }

    /** Wysyła link, który czekał na komputer. */
    static void zalegle(Ustawienia u, Polaczenie p) throws IOException {
        String numer = u.p.getString("nauka_czeka", "");
        if (numer.isEmpty()) return;
        String o = przekaz(p, numer);
        Dziennik.pisz("Nauka, zaległy link: " + o);
        if (!o.contains("Jeszcze uczę się")) u.p.edit().remove("nauka_czeka").apply();
    }
}
