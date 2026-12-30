package pl.ciastek;

import android.accessibilityservice.AccessibilityService;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Komendy, które Ciastek wykonuje sam, bez pytania AI. AI też może użyć tylko tych. */
final class Akcje {
    /** Odpowiedź na pytanie Ciastka. null = nie na temat. */
    interface Odpowiedz { String na(String k); }

    interface Ciastek {
        void postac(String polecenie);
        void zapytaj(Odpowiedz o);
        void oczy(boolean otwarte);
        void spij();
        void zniknijNaChwile(int ms);
        /** calkiem = razem z mikrofonem, inaczej chowa się i czeka na "włącz się". Zwraca, co powiedzieć. */
        String wylacz(boolean calkiem);
        String spojrz(String pytanie) throws Gemini.Blad;
        boolean oczyOtwarte();
        /** Czy jest zaczęte czytanie, do którego można wrócić. */
        boolean czytal();
        String czytaj(String jak) throws Gemini.Blad;
        String rozwiaz(String problem) throws Gemini.Blad;
        String narysuj(String opis, boolean zmiana) throws Gemini.Blad;
        String dodatek(String k, String oryg, Akcje a) throws Gemini.Blad;
        String nauczGlosu(String kto);
        String pisz(boolean tak);
        /** 0 = teraz, -1 = anuluj zaplanowane. */
        String zatrzymajNagrywanie(int zaSekund);
        String tutaj();
        /** stara = umiejętność do zmiany albo null. */
        String naucz(String czego, Umiejetnosci.Umiejetnosc stara) throws Gemini.Blad;
        String wykonajUmiejetnosc(Umiejetnosci.Umiejetnosc co, int od) throws Gemini.Blad;
    }

    /** Zwracane, gdy Ciastek nie zna komendy. */
    static final String NIE_ZNAM = new String("?");

    private static final Pattern RYZYKO = Pattern.compile("kup|zapłać|płat|zamów|usuń|skasuj|wyślij|opublikuj|potwierd|"
            + "zgadzam|akcept|zainstaluj|przelew|subskry|zadzwoń|buy|pay|order|delete|remove|send|post|publish|confirm|"
            + "accept|agree|install|purchase|subscribe|allow|zezw", Pattern.CASE_INSENSITIVE);
    private static final String[][] SZTUCZKI = {
            {"podskocz|skocz|skacz", "skocz", ""}, {"(zrób )?(salto|fikołka)", "salto", ""},
            {"(zrób )?(obróć się|zakręć się|obrót)", "obrot", ""}, {"zatańcz|tańcz|potańcz", "tancz", ""},
            {"pomachaj", "pomachaj", ""}, {"zaśmiej się|śmiej się", "smiej", "Ha ha ha!"},
            {"obudź się|wstawaj|pobudka", "obudz", "Już nie śpię!"},
            {"(idź |pójdź )?(pospaceruj|pochodź|spaceruj|przejdź się|na spacer|przespaceruj się|pospacerować|po spaceruj|pobiegaj|połaź)( sobie)?( .{0,30})?"
                    + "|(idź|chodź|pochodź|połaź) (sobie )?(po|na) (dole|dolnej|dół|spodzie|ekranie|spacer|pasku).*", "spacer", "Idę się przejść!"},
            {"stój|stop|zatrzymaj się|nie chodź|wracaj|wróć|koniec spaceru|przestań (chodzić|spacerować)", "stoj", ""},
            {"pokaż się|chodź tu|chodź tutaj|powiększ się|na środek", "duzy", "Jestem!"},
            {"schowaj się|zmniejsz się|(wracaj |wróć |idź )?do rogu|na miejsce", "maly", ""},
            {"(załóż|ubierz) .*czapk\\S*", "czapka", "Pasuje mi?"}, {"(zdejmij|ściągnij) .*czapk\\S*", "bezczapki", ""},
            {"(załóż|ubierz) .*słuchawk\\S*", "sluchawki", "Teraz to gram!"},
            {"(zdejmij|ściągnij) .*słuchawk\\S*", "bezsluchawek", ""}};

    private final Context c;
    private final Ustawienia u;
    private final Ciastek ciastek;
    private Map<String, String> aplikacje;
    private long aplikacjeZ;

    Akcje(Context c, Ustawienia u, Ciastek ciastek) {
        this.c = c;
        this.u = u;
        this.ciastek = ciastek;
    }

    // ----- pomocnicze -----

    /** {nazwa aplikacji: pakiet} */
    synchronized Map<String, String> aplikacje() {
        if (aplikacje == null || SystemClock.elapsedRealtime() - aplikacjeZ > 300_000) {
            Map<String, String> m = new TreeMap<>();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo r : c.getPackageManager().queryIntentActivities(i, 0))
                if (!r.activityInfo.packageName.equals(c.getPackageName()))
                    m.putIfAbsent(r.loadLabel(c.getPackageManager()).toString(), r.activityInfo.packageName);
            aplikacje = m;
            aplikacjeZ = SystemClock.elapsedRealtime();
        }
        return aplikacje;
    }

    /** Okienko sprawdza, czy w schowku jest link do filmu, bo samemu Ciastkowi Android nie da go przeczytać. */
    String nauka() {
        TekstActivity.zlecone = true;
        return start(new Intent(c, TekstActivity.class).putExtra("schowek", true).putExtra("nauka", true)) ? "" : "Nie mogę otworzyć okienka";
    }

    private boolean start(Intent i) {
        try {
            // Usłudze ułatwień dostępu system zawsze pozwala otwierać aplikacje, więc jest pewniejsza
            Context skad = EkranService.ja != null ? EkranService.ja : c;
            skad.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Dziennik.pisz("Otwieram: " + (i.getPackage() != null ? i.getPackage() : i.getAction()));
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Dziennik.pisz("Nie otworzyło się: " + e);
            return false;
        }
    }

    /** Telefon potrafi po cichu zablokować otwieranie z tła. Da się to sprawdzić tylko z włączonym patrzeniem na ekran. */
    private boolean otwarteNaprawde(String pakiet) {
        if (EkranService.ja == null) return true;
        String widac = "";
        for (int n = 0; n < 12; n++) {
            SystemClock.sleep(250);
            EkranService e = EkranService.ja;
            android.view.accessibility.AccessibilityNodeInfo w = e == null ? null : e.getRootInActiveWindow();
            if (w == null || w.getPackageName() == null) continue;
            widac = w.getPackageName().toString();
            if (widac.equals(pakiet)) return true;
        }
        Dziennik.pisz("Miało się otworzyć " + pakiet + ", a na ekranie jest: " + (widac.isEmpty() ? "nie wiadomo co" : widac));
        return widac.isEmpty() || !widac.contains("launcher");      // blokada zostawia ekran główny
    }

    boolean strona(String adres) { return start(new Intent(Intent.ACTION_VIEW, Uri.parse(adres))); }

    static String url(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return "";
        }
    }

    private static JSONObject pobierz(String adres) throws Exception {
        HttpURLConnection p = (HttpURLConnection) new URL(adres).openConnection();
        p.setConnectTimeout(8000);
        p.setReadTimeout(12000);
        p.setRequestProperty("User-Agent", "CiastekAndroid/1.0");
        return new JSONObject(Gemini.czytaj(p.getInputStream()));
    }

    private String potwierdz(String pytanie, java.util.function.Supplier<String> co) {
        ciastek.zapytaj(k -> k.matches(".*\\b(tak|potwierdzam|jasne|dawaj)\\b.*") && !k.contains("nie") ? co.get()
                : k.matches(".*\\bnie\\b.*") ? "Dobra, nie robię" : null);
        return pytanie + " Powiedz tak albo nie.";
    }

    private EkranService ekran() { return EkranService.ja; }

    /** Wersja lekka nie ma w sobie patrzenia i klikania. */
    static boolean maEkran(Context c) {
        try {
            c.getPackageManager().getServiceInfo(new android.content.ComponentName(c, EkranService.class), 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    String bezEkranu() {
        if (!maEkran(c)) return "W tej wersji nie widzę ekranu. Do tego potrzebna jest wersja z patrzeniem";
        start(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        return "Do tego muszę widzieć ekran. Włącz mnie w ułatwieniach dostępu, właśnie je otwieram";
    }

    /** Skrócony tekst z sieci. Najpierw Wikipedia, a gdy nic nie ma, zwraca pusty napis. */
    String wikipedia(String haslo) { return wikipedia(haslo, "pl"); }

    String wikipedia(String haslo, String jezyk) {
        try {
            JSONObject strony = pobierz("https://" + jezyk + ".wikipedia.org/w/api.php?action=query&format=json&generator=search"
                    + "&gsrlimit=3&prop=extracts&exintro=1&explaintext=1&exlimit=3&gsrsearch=" + url(haslo))
                    .optJSONObject("query");
            strony = strony == null ? null : strony.optJSONObject("pages");
            if (strony == null) return "";
            StringBuilder b = new StringBuilder();
            for (java.util.Iterator<String> it = strony.keys(); it.hasNext(); ) {
                JSONObject s = strony.getJSONObject(it.next());
                String t = s.optString("extract");
                b.append("- ").append(s.optString("title")).append(": ").append(t, 0, Math.min(600, t.length())).append('\n');
            }
            return b.toString();
        } catch (Exception e) {
            Dziennik.pisz("Wikipedia: " + e);
            return "";
        }
    }

    // ----- komendy -----

    /** Wykonuje komendę. k jest małymi literami, a oryg zachowuje wielkość liter. */
    String wykonaj(String k, String oryg) throws Gemini.Blad {
        Matcher m;
        if (k.matches("(możesz )?(wyłącz|wyłączyć|zamknij) (się|ciastka)( całkowicie| całkiem| zupełnie| teraz| już| proszę)*|do widzenia|możesz się wyłączyć")) {
            return ciastek.wylacz(k.contains("całkowicie") || k.contains("całkiem") || k.contains("zupełnie"));
        }
        if (k.matches("koniec rozmowy|nie słuchaj|przestań słuchać|cisza") || Tekst.spanie(k)) {
            ciastek.spij();
            return "";
        }
        for (String[] s : SZTUCZKI)
            if (k.matches("(no |to |teraz )?(" + s[0] + ")")) {
                ciastek.postac(s[1]);
                return s[2];
            }
        if (Tekst.kupa(k)) {
            ciastek.postac("kupa");
            SystemClock.sleep(1900);
            return "Ups. Zesrałem się";
        }
        m = Pattern.compile("\\b(?:bądź|zachowuj się|charakter)\\b.*\\b(normaln|zwykł|sarkastyczn|mił|szalon)").matcher(k);
        if (m.find()) {
            String ch = m.group(1).startsWith("sark") ? "sarkastyczny" : m.group(1).startsWith("mił") ? "miły"
                    : m.group(1).startsWith("szal") ? "szalony" : "normalny";
            u.ustaw("charakter", ch);
            return ch.equals("sarkastyczny") ? "O, świetnie, właśnie tego brakowało temu światu" : ch.equals("miły")
                    ? "Jasne, z przyjemnością!" : ch.equals("szalony") ? "Juhuu! Czekolada w mózgu, startujemy!" : "Dobra, wracam do normalności";
        }
        if (k.matches("(co|w czym) .*(umiesz|potrafisz|pomóc|możesz (dla mnie )?zrobić).*|pomoc|jakie (masz|znasz) (funkcje|komendy).*"))
            return "Steruję komputerem, tłumaczę rozmowy, rozpoznaję filmy, porównuję ceny, gram z Tobą i uczę się nowych rzeczy, gdy powiesz: naucz się. Przypominam o godzinie albo w sklepie, czytam na głos, rozwiązuję trudne problemy, rysuję obrazki, otwieram aplikacje, dzwonię, szukam w internecie i na YouTube, ustawiam minutnik, budzik i głośność, włączam latarkę, "
                    + "zapisuję notatki i listy, sprawdzam pogodę, a gdy pozwolisz, patrzę na ekran i klikam. I tańczę!";

        if (!wUmiejetnosci) {
            String d = ciastek.dodatek(k, oryg, this);
            if (d != NIE_ZNAM) return d;
        }
        String nowe = nowe(k, oryg);
        if (nowe != NIE_ZNAM) return nowe;
        String nauka = nauka(k, oryg);
        if (nauka != NIE_ZNAM) return nauka;
        String czyta = Tekst.czytanie(k);
        if (czyta != null && (!czyta.matches("dalej|powtorz") || ciastek.czytal())) {
            if (czyta.matches("czytaj|odnowa|najwazniejsze") && ekran() == null) return bezEkranu();
            return ciastek.czytaj(czyta);
        }
        String problem = Tekst.problem(oryg);
        if (problem != null) return ciastek.rozwiaz(problem);
        String[] rysunek = Tekst.obrazek(oryg, !u.p.getString("obrazek_prompt", "").isEmpty());
        if (rysunek != null) return ciastek.narysuj(rysunek[0], !rysunek[1].isEmpty());
        if (k.matches("pokaż (mi )?(ostatnie |to )?(rozwiązanie|wynik|ostatni wynik)")) {
            start(new Intent(c, WynikActivity.class));
            return "Proszę";
        }
        if (k.matches("pokaż (mi )?(ostatni |ten )?(obrazek|rysunek)")) {
            start(new Intent(c, WynikActivity.class).putExtra("obraz", true));
            return "Proszę";
        }
        String foto = Tekst.zdjecie(k);
        if ("ss".equals(foto)) return zrzut();
        if (foto != null) return zdjecie(foto.equals("selfie"), Tekst.czas(k).sekundy);
        String e = ekran(k, oryg);
        if (e != NIE_ZNAM) return e;
        String z = zapiski(k, oryg);
        if (z != NIE_ZNAM) return z;
        return telefon(k);
    }

    /** Czyj głos, pisanie, noc, przypomnienia, nagrywanie i skopiowany tekst. */
    private String nowe(String k, String oryg) {
        Matcher m = Pattern.compile("(?:(?:hej|no|dobra|proszę) )*(?:naucz się|nauczyć się|zapamiętaj|zapisz|nagraj) (?:rozpoznawać |poznawać )?(mojego|mój|głosu?)(?!\\p{L}) ?(?:głosu?(?!\\p{L}))? ?(.*)").matcher(k);
        if (m.matches() && k.contains("głos")) {
            String kto = m.group(1).startsWith("m") ? "" : m.group(2).trim();
            return ciastek.nauczGlosu(kto.isEmpty() ? "Ty" : kto.substring(0, 1).toUpperCase(Tekst.PL) + kto.substring(1));
        }
        if (k.matches("(słuchaj|reaguj) tylko (na )?(mnie|mój głos|mojego głosu)|(włącz )?rozpoznawanie (mojego )?głosu( włącz)?")) return trybGlosu("wl");
        if (k.matches("(włącz )?(tryb )?próbn\\S*( tryb)?( rozpoznawania głosu| głosu)?|tryb próbny( włącz)?")) return trybGlosu("proba");
        if (k.matches("(słuchaj|reaguj na) (wszystkich|każdego)|wyłącz (rozpoznawanie (mojego )?głosu|tryb próbny)")) return trybGlosu("wyl");
        if ((m = Pattern.compile("to (nie )?(byłem|byłam|był|była|ja byłem|ja byłam) ?(ja)?").matcher(k)).matches()) {
            List<String> l = u.lista("proba");
            if (!Odcisk.ocen(l, m.group(1) == null)) return "Nie mam jeszcze czego poprawić";
            u.zapisz("proba", l);
            return "Dobra, zaznaczyłem to w raporcie";
        }
        if (k.matches("(ja )?(wpiszę|wpisze|napiszę|napisze|piszę|pisze) (to|ci)( to)?|chcę (to |coś |ci coś )?(na|w)?pisać( .*)?|(pokaż|daj|otwórz|włącz) (mi )?(klawiaturę|pisanie|pole do pisania)|tryb pisania")) return ciastek.pisz(true);
        if (k.matches("wracam do głosu|(schowaj|zamknij|wyłącz) (klawiaturę|pisanie|pole do pisania)")) return ciastek.pisz(false);
        if (k.matches("(włącz )?tryb nocny( włącz)?|bądź cicho w nocy")) {
            u.noc(true);
            return "Tryb nocny do rana. Mówię ciszej i nie spaceruję";
        }
        if (k.matches("wyłącz tryb nocny|koniec trybu nocnego|tryb dzienny")) {
            u.noc(false);
            return "Koniec trybu nocnego";
        }
        m = Pattern.compile("(?:wyłącz|zatrzymaj|zakończ|skończ|przerwij|stop) (?:to )?(?:nagrywanie|nagranie|nagrywać)(?: ekranu)?(?: (za .+))?|(za .+) (?:wyłącz|zatrzymaj|zakończ) nagrywanie(?: ekranu)?").matcher(k);
        if (m.matches()) {
            if (ekran() == null) return bezEkranu();
            String za = m.group(1) != null ? m.group(1) : m.group(2);
            int s = za == null ? 0 : Tekst.czas(za).sekundy;
            return za != null && s <= 0 ? "Nie wiem, za ile. Powiedz na przykład: wyłącz nagrywanie za godzinę" : ciastek.zatrzymajNagrywanie(s);
        }
        if (k.matches("(anuluj|nie) (wyłączaj|zatrzymuj|wyłączanie|zatrzymanie|zatrzymywanie) nagrywani\\S+")) return ciastek.zatrzymajNagrywanie(-1);
        m = Pattern.compile("(skróć|streść|przetłumacz|popraw|wytłumacz|wyjaśnij|odpisz na|odpowiedz na)(?: mi)? (?:to co skopiował\\S+|(?:ten )?(?:skopiowan\\S+)(?: tekst| wiadomość)?|schowek|ze schowka|tekst ze schowka)(?: (.+))?").matcher(k);
        if (m.matches()) {
            String co = m.group(1);
            int r = co.startsWith("s") ? 0 : co.startsWith("prz") ? 1 : co.startsWith("pop") ? 2 : co.startsWith("wy") ? 3 : 4;
            TekstActivity.zlecone = true;
            return start(new Intent(c, TekstActivity.class).putExtra("schowek", true).putExtra("rodzaj", r).putExtra("dopisek", m.group(2)))
                    ? "" : "Nie mogę otworzyć okienka";
        }
        return przypomnienia(k, oryg);
    }

    private String trybGlosu(String jaki) {
        if (!jaki.equals("wyl") && u.lista("glosy").isEmpty()) return "Najpierw muszę poznać Twój głos. Powiedz: naucz się mojego głosu";
        u.ustaw("glos_tryb", jaki);
        return jaki.equals("wl") ? "Dobra, słucham tylko Ciebie. Stop i dotknięcie dalej działają u każdego" : jaki.equals("proba")
                ? "Tryb próbny. Słucham wszystkich i zapisuję, kogo bym posłuchał" : "Dobra, słucham wszystkich";
    }

    private String przypomnienia(String k, String oryg) {
        Matcher m = Pattern.compile("(?:zapamiętaj|zapisz)(?: sobie)?,? (?:(?:to |te )?miejsce|że (?:tu|tutaj)(?: jest)?)(?: jako| to)? ?(?:mój |moja |moje )?(.*)").matcher(k);
        if (m.matches()) {
            String nazwa = m.group(1).replaceAll("[\\[\\]]", "").trim();
            if (Miejsca.rdzen(nazwa).equals("dom")) nazwa = "dom";
            if (nazwa.isEmpty() || nazwa.split(" ").length > 4) return k.contains("miejsce") ? "Powiedz też nazwę, na przykład: zapamiętaj to miejsce jako dom" : NIE_ZNAM;
            if (!Okolica.zgoda(c) || !Okolica.wlaczona(c)) {
                start(new Intent(c, ZgodaActivity.class));
                return "Potrzebuję lokalizacji. Potwierdź na ekranie i powiedz to jeszcze raz";
            }
            String gdzie = ciastek.tutaj();
            if (gdzie == null) return "Nie udało mi się ustalić, gdzie jesteś. Spróbuj przy oknie albo na dworze";
            List<String> l = new ArrayList<>();
            for (String s : u.lista("miejsca")) if (!Miejsca.rdzen(Tekst.male(s.split("\t")[0])).equals(Miejsca.rdzen(nazwa))) l.add(s);
            l.add(nazwa + "\t" + gdzie);
            u.zapisz("miejsca", l);
            return "Zapamiętane: " + nazwa;
        }
        String[] gdzie = Miejsca.prosba(oryg);
        if (gdzie != null) {
            String[] z = Miejsca.znajdz(gdzie[0], u.lista("miejsca"));
            if (z == null) return "Nie wiem, gdzie to jest. Gdy tam będziesz, powiedz: zapamiętaj to miejsce jako " + gdzie[0];
            Miejsca.Wpis w = new Miejsca.Wpis();
            w.rodzaj = "miejsce";
            w.nazwa = z[0];
            w.filtr = z[1];
            w.tresc = gdzie[1];
            Przypomnienia.dodaj(c, u, w);
            boolean gotowe = Okolica.zgoda(c) && Okolica.wlaczona(c);
            start(new Intent(c, ZgodaActivity.class));                 // także po to, żeby usługa mogła użyć lokalizacji
            return "Zapisane. " + z[0] + ": " + w.tresc.replaceFirst("^Pamiętaj ", "") + (gotowe ? "" : ". Potwierdź jeszcze lokalizację na ekranie");
        }
        if (k.matches(".*\\bprzypomnieni\\S*.*")) {
            List<Miejsca.Wpis> l = Przypomnienia.lista(u);
            l.removeIf(w -> !w.czeka());
            if (k.matches("(usuń|skasuj|wyczyść|anuluj) (wszystkie|moje) .*")) return potwierdz("Usunąć wszystkie przypomnienia?", () -> {
                for (Miejsca.Wpis w : Przypomnienia.lista(u)) Przypomnienia.usun(c, u, w.id);
                return "Usunięte";
            });
            m = Pattern.compile("(?:usuń|skasuj|anuluj) (?:to )?przypomnienie(?: o)? (.+)").matcher(k);
            if (m.matches()) {
                Miejsca.Wpis naj = null;
                double o = .6;
                for (Miejsca.Wpis w : l) if (Tekst.podobienstwo(m.group(1), w.tresc) > o) o = Tekst.podobienstwo(m.group(1), (naj = w).tresc);
                if (naj == null) return "Nie mam takiego przypomnienia";
                Przypomnienia.usun(c, u, naj.id);
                return "Usunięte: " + naj.tresc;
            }
            if (!k.matches("(jakie|pokaż|powiedz|wymień|co|moje|czy) .*")) return NIE_ZNAM;
            List<String> n = new ArrayList<>();
            for (Miejsca.Wpis w : l) n.add(Przypomnienia.opis(w));
            return n.isEmpty() ? "Nie masz żadnych przypomnień" : String.join(". ", n);
        }
        Kiedy kiedy = Kiedy.z(oryg, LocalDateTime.now());
        if (kiedy == null) return NIE_ZNAM;
        Miejsca.Wpis w = new Miejsca.Wpis();
        w.kiedy = Przypomnienia.milis(kiedy.czas);
        String film = u.p.getString("film", "");
        w.tresc = !film.isEmpty() && kiedy.co.matches("(?iu).*(ten|tego|tym) film\\S*.*") ? kiedy.co + ": " + film : kiedy.co;
        for (Miejsca.Wpis x : Przypomnienia.lista(u)) if (!x.miejsce() && x.czeka() && Math.abs(x.kiedy - w.kiedy) < 60_000
                && Tekst.podobienstwo(x.tresc, w.tresc) > .5) Przypomnienia.usun(c, u, x.id);         // poprawia stare, zamiast dodawać drugie
        Przypomnienia.dodaj(c, u, w);
        return "Przypomnę " + Kiedy.opis(kiedy.czas, LocalDateTime.now()) + ": " + w.tresc.replaceFirst("^Pamiętaj ", "");
    }

    /** Wykonywany jest krok umiejętności, więc nie szuka kolejnej umiejętności. */
    boolean wUmiejetnosci;

    private String nauka(String k, String oryg) throws Gemini.Blad {
        if (wUmiejetnosci) return NIE_ZNAM;
        List<Umiejetnosci.Umiejetnosc> znane = Umiejetnosci.lista(u.lista("umiejetnosci"));
        Matcher m = Pattern.compile("(zmień|popraw|zapomnij|usuń|skasuj|opisz|co robi) umiejętno\\S+\\s+(.+)").matcher(k);
        if (m.matches()) {
            String co = m.group(1), reszta = m.group(2), zmiana = "";
            Umiejetnosci.Umiejetnosc x = Umiejetnosci.znajdz(znane, "umiejętność " + reszta.split(":")[0].trim());
            if (x != null && reszta.contains(":")) zmiana = reszta.substring(reszta.indexOf(':') + 1).trim();
            if (x == null) for (Umiejetnosci.Umiejetnosc y : znane)          // nazwa i zmiana jednym ciągiem
                if (reszta.startsWith(Tekst.male(y.nazwa)) && (x == null || y.nazwa.length() > x.nazwa.length())) {
                    x = y;
                    zmiana = reszta.substring(Tekst.male(y.nazwa).length()).replaceFirst("^[\\s,]+", "");
                }
            if (x == null && !znane.isEmpty() && reszta.matches(".*ostatni.*|(którą|której) (się )?.*nauczył.*")) x = znane.get(znane.size() - 1);
            if (x == null) return "Nie znam takiej umiejętności";
            if (co.equals("opisz") || co.equals("co robi")) return x.nazwa + ": " + x.opis();
            if (co.equals("zmień") || co.equals("popraw")) return ciastek.naucz(zmiana, x);
            String nazwa = x.nazwa;
            return potwierdz("Zapomnieć umiejętność " + nazwa + "?", () -> {
                usunUmiejetnosc(u, nazwa);
                return "Zapomniana";
            });
        }
        if (k.matches("((pokaż|powiedz|wymień)( mi)?,? )?(czego się (już )?nauczyłeś|((jakie|swoje|nauczone|moje) )*umiejętności( masz| znasz)?)")) {
            if (znane.isEmpty()) return "Jeszcze niczego. Powiedz: naucz się, i czego";
            List<String> n = new ArrayList<>();
            for (Umiejetnosci.Umiejetnosc x : znane.subList(Math.max(0, znane.size() - 10), znane.size())) n.add(x.nazwa);
            return "Nauczyłem się: " + String.join(", ", n);
        }
        if (k.matches("czego (jeszcze )?nie umiesz|(pokaż|co jest w) (mi )?brak\\S*")) {
            List<String> b = u.lista("braki");
            return b.isEmpty() ? "Na razie nic mi nie brakuje" : "Ostatnio nie umiałem: " + String.join("; ", Tozsamosc.koniec(b, 3));
        }
        if (k.matches(".*\\bdziennicz(ek|ka|ku|kiem)\\b.*")) {
            List<String> d = u.lista("dziennik");
            if (k.matches("(wyczyść|usuń|skasuj|zapomnij).*")) return potwierdz("Usunąć cały mój dzienniczek?", () -> {
                u.zapisz("dziennik", new ArrayList<>());
                return "Usunięty";
            });
            if (d.isEmpty()) return u.rozwoj() ? "Jeszcze pusty. Piszę w nim po naszych rozmowach" : "Dzienniczek jest wyłączony w ustawieniach";
            return "Ostatnie wpisy. " + String.join(" ", Tozsamosc.koniec(d, 3));
        }
        if (u.rozwoj() && k.matches("jaki (masz|jest twój)( teraz)? charakter")) return Tozsamosc.oSobie(u.cechy());
        if (k.matches("(zresetuj|wyzeruj|zacznij od nowa) ((swój|swoją|twój|twoją) )?(charakter|osobowość|tożsamość)"))
            return potwierdz("Zacząć moją osobowość od nowa? Dzienniczek i charakter przepadną.", () -> {
                u.nowaTozsamosc();
                return "Zaczynam od nowa. Cześć, jestem Ciastek!";
            });
        String czego = Umiejetnosci.nauka(oryg);
        if (czego != null) return ciastek.naucz(czego, null);
        Umiejetnosci.Umiejetnosc x = Umiejetnosci.znajdz(znane, k);
        return x == null ? NIE_ZNAM : ciastek.wykonajUmiejetnosc(x, 0);
    }

    static void usunUmiejetnosc(Ustawienia u, String nazwa) {
        List<String> l = new ArrayList<>();
        for (Umiejetnosci.Umiejetnosc x : Umiejetnosci.lista(u.lista("umiejetnosci"))) if (!x.nazwa.equalsIgnoreCase(nazwa)) l.add(x.linia());
        u.zapisz("umiejetnosci", l);
    }

    private String ekran(String k, String oryg) throws Gemini.Blad {
        Matcher m;
        if (k.matches("(czy )?(ty )?(teraz )?(patrzysz|widzisz mój ekran|masz otwarte oczy).*"))
            return ciastek.oczyOtwarte() ? "Tak, patrzę" : "Nie, mam zamknięte oczy";
        String oczy = Tekst.oczy(k);
        if ("zamknij".equals(oczy)) {
            ciastek.oczy(false);
            return "Zamykam oczy, już nie patrzę";
        }
        if (oczy != null) {
            if (ekran() == null) return bezEkranu();
            if (oczy.equals("pytaj")) return ciastek.spojrz(k);
            ciastek.oczy(true);
            return "Dobra, patrzę";
        }
        m = Pattern.compile("(?:kliknij|naciśnij|dotknij)(?: mi)?(?: (?:w|na))?(?: przycisk| ikonę)?\\s+(.+)").matcher(k);
        if (m.matches()) {
            if (ekran() == null) return bezEkranu();
            final EkranService.Element el = ekran().znajdz(m.group(1));
            if (el == null) return "Nie widzę tego na ekranie";
            if (RYZYKO.matcher(el.nazwa).find())
                return potwierdz("Na pewno kliknąć: " + skroc(el.nazwa) + "?", () -> klik(el));
            return klik(el);
        }
        m = Pattern.compile("(?:wpisz|napisz tekst)\\s+(.+)").matcher(k);
        if (m.matches()) {
            if (ekran() == null) return bezEkranu();
            return ekran().wpisz(oryg.substring(Math.min(m.start(1), oryg.length()))) ? "Wpisane"
                    : "Najpierw dotknij pola, w którym mam pisać";
        }
        int ruch = k.matches("wstecz|cofnij|wróć do tyłu") ? AccessibilityService.GLOBAL_ACTION_BACK
                : k.matches("(ekran główny|pokaż pulpit|pulpit|wyjdź z aplikacji|do domu)") ? AccessibilityService.GLOBAL_ACTION_HOME
                : k.matches("(ostatnie|otwarte) aplikacje") ? AccessibilityService.GLOBAL_ACTION_RECENTS
                : k.matches("(pokaż |rozwiń )?powiadomienia") ? AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
                : k.matches("(zablokuj|zgaś)( telefon| ekran)?") ? 8 : 0;
        if (ruch != 0) {
            if (ekran() == null) return bezEkranu();
            return ekran().performGlobalAction(ruch) ? "" : "Ten telefon na to nie pozwala";
        }
        m = Pattern.compile("(?:przewiń|zjedź|scrolluj|skroluj).*(dół|dołu|górę|góry).*").matcher(k);
        if (m.matches()) {
            if (ekran() == null) return bezEkranu();
            ekran().przewin(m.group(1).startsWith("d"));
            return "";
        }
        return NIE_ZNAM;
    }

    /** Zwykły zrzut ekranu telefonu. Ciastek na chwilę znika, żeby go nie zasłaniać. */
    private String zrzut() {
        if (ekran() == null) return bezEkranu();
        if (android.os.Build.VERSION.SDK_INT < 28) return "Do tego potrzeba Androida 9 albo nowszego";
        ciastek.zniknijNaChwile(1800);
        SystemClock.sleep(350);
        boolean ok = ekran() != null && ekran().performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT);
        SystemClock.sleep(1300);
        return ok ? "Zrobione" : "Ten telefon nie pozwala mi zrobić zrzutu";
    }

    /** Otwiera aparat telefonu i naciska migawkę. Widać, co robi, a zdjęcie trafia do galerii tak jak zwykle. */
    private String zdjecie(boolean selfie, int zaIle) {
        Intent i = new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        if (selfie) i.putExtra("android.intent.extras.CAMERA_FACING", 1).putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                .putExtra("android.intent.extra.USE_FRONT_CAMERA", true);
        if (!start(i)) return "Nie mogę otworzyć aparatu";
        if (ekran() == null) return "Aparat otwarty, naciśnij migawkę. Gdy włączysz mi patrzenie i klikanie, zrobię to sam";
        SystemClock.sleep(1800 + 1000L * Math.min(30, zaIle));       // aparat musi zdążyć się włączyć i złapać ostrość
        for (int n = 0; n < 10; n++) {
            EkranService s = ekran();
            if (s != null && s.migawka(n >= 6)) return "Cyk! Zdjęcie zrobione";
            SystemClock.sleep(400);
        }
        return "Aparat otwarty, ale nie widzę migawki. Naciśnij ją sam";
    }

    private static String skroc(String s) { return s.length() > 60 ? s.substring(0, 60) : s; }

    private String klik(EkranService.Element el) {
        EkranService s = ekran();
        return s != null && s.kliknij(el) ? "Kliknięte: " + skroc(el.nazwa) : "Nie udało się kliknąć";
    }

    private String zapiski(String k, String oryg) {
        Matcher m;
        if ((m = Pattern.compile("(?:zanotuj|zapisz)\\s+(.+)").matcher(k)).matches()) {
            u.dopisz("notatki", oryg.substring(Math.min(m.start(1), oryg.length())), 200);
            return "Zapisane";
        }
        if (k.contains("notatki")) {
            List<String> l = u.lista("notatki");
            if (l.isEmpty()) return "Nie masz żadnych notatek";
            if (k.matches(".*(usuń|skasuj|wyczyść).*")) return potwierdz("Usunąć wszystkie notatki?", () -> {
                u.zapisz("notatki", new ArrayList<>());
                return "Usunięte";
            });
            return "Ostatnie notatki: " + String.join("; ", l.subList(Math.max(0, l.size() - 5), l.size()));
        }
        if ((m = Pattern.compile("dodaj (?:do listy(?: zakupów)?\\s+(.+)|(.+?) do listy(?: zakupów)?)").matcher(k)).matches()) {
            u.dopisz("lista", m.group(1) != null ? m.group(1) : m.group(2), 100);
            return "Dodane do listy";
        }
        if ((m = Pattern.compile("(?:odhacz|skreśl|usuń z listy)\\s+(.+)").matcher(k)).matches()) {
            List<String> l = u.lista("lista");
            String naj = null;
            double o = .7;
            for (String s : l) if (Tekst.podobienstwo(m.group(1), s) > o) o = Tekst.podobienstwo(m.group(1), naj = s);
            if (naj == null) return "Nie mam tego na liście";
            l.remove(naj);
            u.zapisz("lista", l);
            return "Skreślone: " + naj;
        }
        if (k.matches(".*(wyczyść|usuń|skasuj) (całą )?listę.*")) return potwierdz("Wyczyścić całą listę?", () -> {
            u.zapisz("lista", new ArrayList<>());
            return "Lista jest pusta";
        });
        if (k.matches(".*co (mam |jest )?na liście.*|(przeczytaj|pokaż) (moją )?listę.*"))
            return u.lista("lista").isEmpty() ? "Lista jest pusta" : "Na liście: " + String.join(", ", u.lista("lista"));
        if ((m = Pattern.compile("zapamiętaj(?: sobie)?,?(?: że)?\\s+(.+)").matcher(k)).matches()) {
            u.dopisz("pamiec", oryg.substring(Math.min(m.start(1), oryg.length())), 40);
            return "Zapamiętane";
        }
        if (k.matches(".*co (o mnie )?(pamiętasz|wiesz o mnie).*"))
            return u.lista("pamiec").isEmpty() ? "Na razie nic" : "Pamiętam: " + String.join("; ", u.lista("pamiec"));
        if (k.matches("(zapomnij|usuń|wyczyść|skasuj) .*(rozmow|gadali|rozmawiali).*")) return potwierdz("Zapomnieć nasze rozmowy?", () -> {
            zapomnijRozmowy(u);
            return "Zapomniane";
        });
        if (k.matches("zapomnij (wszystko|o wszystkim).*")) return potwierdz("Zapomnieć wszystko, co o Tobie wiem?", () -> {
            zapomnijRozmowy(u);
            u.zapisz("pamiec", new ArrayList<>());
            return "Zapomniane";
        });
        return NIE_ZNAM;
    }

    static void zapomnijRozmowy(Ustawienia u) {
        for (String l : new String[]{"rozmowy", "historia", "nowe", "dziennik", "zdania"}) u.zapisz(l, new ArrayList<>());
    }

    private String telefon(String k) {
        Matcher m;
        LocalDateTime teraz = LocalDateTime.now();
        if (k.split(" ").length <= 7 && k.matches(".*(któr\\S* (\\S+ ){0,2}godzin|(podaj|powiedz)( mi)? godzin).*"))
            return "Jest " + teraz.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (k.matches(".*(jaki|który) (jest |mamy )?(dziś|dzisiaj|dzień).*"))
            return "Dziś " + teraz.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Tekst.PL));
        if (k.matches(".*(ile|jaki|stan|poziom).*bateri.*")) {
            Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int p = b == null ? -1 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
            boolean lad = b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            return "Bateria ma " + p + " procent" + (lad ? " i się ładuje" : "");
        }
        if (k.contains("latark")) {
            boolean wl = !k.matches(".*(wyłącz|zgaś).*");
            return latarka(wl) ? (wl ? "Świecę" : "Zgaszone") : "Nie mogę włączyć latarki";
        }
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int swoja = Tekst.glosnoscCiastka(k, u.glosnosc());
        if (swoja > 0) {
            u.ustaw("glosnosc", swoja);
            return "Mówię teraz na " + swoja + " procent";
        }
        if ((m = Pattern.compile("(?:ustaw |zrób )?głośność (?:na )?(.+)").matcher(k)).matches() && Tekst.liczba(m.group(1)) >= 0) {
            int p = Math.min(100, Tekst.liczba(m.group(1)));
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * p / 100f), AudioManager.FLAG_SHOW_UI);
            return "Głośność " + p + " procent";
        }
        if (k.matches("(zrób |trochę )?(głośniej|podgłośnij|ciszej|przycisz).*")) {
            boolean wGore = k.contains("głośn");
            for (int i = 0; i < Math.max(1, max / 8); i++)
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, wGore ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI);
            return wGore ? "Robię głośniej" : "Robię ciszej";
        }
        if (k.matches("wycisz.*")) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI);
            return "";
        }
        int klawisz = k.matches("pauza|zatrzymaj( muzykę)?|(wznów|włącz|puść) muzykę") ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                : k.matches("następn\\S*( piosenka| utwór)?") ? KeyEvent.KEYCODE_MEDIA_NEXT
                : k.matches("poprzedni\\S*( piosenka| utwór)?") ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : 0;
        if (klawisz != 0) {
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, klawisz));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, klawisz));
            return "";
        }
        if (k.contains("budzik")) {
            m = Pattern.compile("(\\d{1,2})[:. ](\\d{2})").matcher(k);
            if (m.find() && Integer.parseInt(m.group(1)) < 24 && Integer.parseInt(m.group(2)) < 60)
                return start(new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(m.group(1)))
                        .putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(m.group(2))).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                        ? "Budzik ustawiony na " + m.group(1) + ":" + m.group(2) : "Nie widzę aplikacji zegara";
            return NIE_ZNAM;                    // godzinę słownie zamieni na cyfry AI
        }
        if (k.matches(".*\\b(minutnik|timer|odlicz)\\b.*")) {
            Tekst.Czas cz = Tekst.czas(k);
            if (cz.sekundy <= 0) return NIE_ZNAM;
            return start(new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, cz.sekundy)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, cz.reszta.isEmpty() ? "Ciastek" : cz.reszta).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
                    ? "Ustawione. Czas: " + Tekst.opiszCzas(cz.sekundy) : "Nie widzę aplikacji zegara";
        }
        if (k.matches("(sprawdź |jaka )?(jest |będzie )?(dziś |dzisiaj )?pogoda( jest)?( dziś| dzisiaj)?|jaka (jest )?(dziś |dzisiaj )?pogoda.*")) return pogoda();
        if ((m = Pattern.compile("(?:zadzwoń|zadzwonić|dzwoń|przedzwoń|połącz mnie|wykręć)(?: mi| teraz| proszę)*(?: do| na| z)?(?: numer)?\\s+(.+)").matcher(k)).matches())
            return zadzwon(m.group(1));
        if ((m = Pattern.compile("(?:wyszukaj|szukaj|znajdź)\\b\\s*(.*)").matcher(k)).matches()) {
            String h = m.group(1);
            Matcher yt = Pattern.compile("na (?:youtube|you tube|jutub\\S*)\\s*(.*)").matcher(h);
            boolean naYt = yt.matches();
            if (naYt) h = yt.group(1);
            if (h.isEmpty()) return "Ale czego mam szukać?";
            strona((naYt ? "https://www.youtube.com/results?search_query=" : "https://www.google.com/search?q=") + url(h));
            return "Szukam: " + h;
        }
        if ((m = Pattern.compile("nawiguj (?:do )?(.+)|prowadź (?:do )?(.+)").matcher(k)).matches())
            return strona("geo:0,0?q=" + url(m.group(1) != null ? m.group(1) : m.group(2))) ? "Otwieram mapę" : "Nie widzę aplikacji z mapą";
        if (k.matches("(otwórz )?ustawienia( telefonu)?")) return start(new Intent(Settings.ACTION_SETTINGS)) ? "Otwieram ustawienia" : "Nie mogę";
        String co = Tekst.coOtworzyc(k);
        if (co != null) {
            Matcher strona = Strony.WPROST.matcher(co);
            if (strona.matches()) {
                String adres = Strony.adres(strona.group(1));
                if (adres != null) return strona("https://" + adres) ? "Otwieram " + adres.replaceFirst("/.*", "") : "Nie widzę przeglądarki";
                strona("https://www.google.com/search?q=" + url(strona.group(1)));
                return "Nie znam adresu tej strony, więc szukam w Google: " + strona.group(1);
            }
            String naj = null;
            double o = .7;
            for (String n : aplikacje().keySet()) {
                double p = Tekst.podobienstwo(co, n);
                if (p > o || (p == o && naj != null && n.length() < naj.length())) {
                    o = p;
                    naj = n;
                }
            }
            if (naj == null) {                  // nie ma takiej aplikacji, ale może to strona
                String adres = Strony.adres(co);
                return adres != null && strona("https://" + adres) ? "Otwieram " + adres.replaceFirst("/.*", "") : NIE_ZNAM;
            }
            Intent i = c.getPackageManager().getLaunchIntentForPackage(aplikacje().get(naj));
            if (i == null || !start(i)) return "Nie mogę otworzyć " + naj;
            return otwarteNaprawde(aplikacje().get(naj)) ? "Otwieram " + naj
                    : "Telefon nie pozwolił mi otworzyć: " + naj + ". Sprawdź zgody w informacjach o aplikacji Ciastek";
        }
        return NIE_ZNAM;
    }

    private boolean zgoda(String jaka) { return c.checkSelfPermission(jaka) == android.content.pm.PackageManager.PERMISSION_GRANTED; }

    /** Dzwoni pod numer albo do osoby z kontaktów. Zawsze najpierw pyta, a kontaktów nie wysyła do AI. */
    /** Zawsze czyta treść i pyta, zanim wyśle. */
    String sms(String kogo, String tresc) {
        if (!zgoda(android.Manifest.permission.SEND_SMS)) return "Nie mam zgody na SMS-y. Włącz ją w mojej aplikacji, w Zgodach";
        String t = tresc.trim().substring(0, 1).toUpperCase(Tekst.PL) + tresc.trim().substring(1);
        String cyfry = kogo.replaceAll("[ -]", "");
        if (cyfry.matches("\\+?\\d{9,}")) return potwierdzSms(kogo, cyfry, t);
        return osoba(kogo, (kto, numer) -> potwierdzSms(kto, numer, t), "Dobra, nie wysyłam");
    }

    private String potwierdzSms(String kto, String numer, String t) {
        return potwierdz("Wysłać do: " + kto + ", taki SMS: " + t + ".", () -> {
            try {
                android.telephony.SmsManager m = android.os.Build.VERSION.SDK_INT >= 31 ? c.getSystemService(android.telephony.SmsManager.class) : android.telephony.SmsManager.getDefault();
                m.sendMultipartTextMessage(numer, null, m.divideMessage(t), null, null);
                return "Wysłane";
            } catch (RuntimeException e) {
                Dziennik.pisz("SMS: " + e);
                return "Nie udało się wysłać SMS-a";
            }
        });
    }

    private String zadzwon(String kogo) {
        String cyfry = kogo.replaceAll("[ -]", "");
        if (cyfry.matches("\\+?\\d{3,}")) {
            if (cyfry.length() < 7) return polacz(cyfry, "", false);      // numery alarmowe i krótkie: tylko pokazuje klawiaturę
            return potwierdz("Dzwonić pod " + kogo + "?", () -> polacz(cyfry, kogo, true));
        }
        return osoba(kogo, this::pytajOPolaczenie, "Dobra, nie dzwonię");
    }

    private String osoba(String kogo, java.util.function.BiFunction<String, String, String> dalej, String rezygnacja) {
        if (!zgoda(android.Manifest.permission.READ_CONTACTS)) return "Nie mam zgody na kontakty. Włącz dzwonienie w mojej aplikacji";
        Map<String, String> numery = new TreeMap<>();
        double naj = .8;
        List<String> pasuja = new ArrayList<>();
        try (android.database.Cursor k = c.getContentResolver().query(android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, android.provider.ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC")) {
            while (k != null && k.moveToNext()) {
                String nazwa = k.getString(0), numer = k.getString(1);
                if (nazwa == null || numer == null || numery.containsKey(nazwa)) continue;
                double o = Tekst.pasujeOsoba(kogo, nazwa);
                if (o < naj - .02) continue;
                if (o > naj + .02) pasuja.clear();
                naj = Math.max(naj, o);
                numery.put(nazwa, numer);
                pasuja.add(nazwa);
            }
        }
        if (pasuja.isEmpty()) return NIE_ZNAM;                      // AI może lepiej usłyszeć imię
        if (pasuja.size() == 1) return dalej.apply(pasuja.get(0), numery.get(pasuja.get(0)));
        List<String> wybor = pasuja.subList(0, Math.min(4, pasuja.size()));
        ciastek.zapytaj(odp -> {
            if (odp.matches("(nie|nikt|nieważne|anuluj)( .*)?")) return rezygnacja;
            String kto = null;
            double o = .7;
            for (String n : wybor) {
                double x = Math.max(Tekst.pasujeOsoba(odp, n), .9 * Tekst.podobienstwo(odp, n));
                if (x > o) {
                    o = x;
                    kto = n;
                }
            }
            return kto == null ? null : dalej.apply(kto, numery.get(kto));
        });
        return "Do kogo dokładnie? " + String.join(", ", wybor);
    }

    private String pytajOPolaczenie(String kto, String numer) {
        return potwierdz("Dzwonić? " + kto + ".", () -> polacz(numer, kto, true));
    }

    private String polacz(String numer, String kto, boolean odRazu) {
        boolean moge = odRazu && zgoda(android.Manifest.permission.CALL_PHONE);
        Intent i = new Intent(moge ? Intent.ACTION_CALL : Intent.ACTION_DIAL, Uri.fromParts("tel", numer, null));
        if (!start(i)) return "To urządzenie nie może dzwonić";
        return moge ? "Dzwonię" : "Naciśnij zieloną słuchawkę";
    }

    private boolean latarka(boolean wl) {
        try {
            CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList())
                if (Boolean.TRUE.equals(cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) {
                    cm.setTorchMode(id, wl);
                    return true;
                }
        } catch (Exception e) {
            Dziennik.pisz("Latarka: " + e);
        }
        return false;
    }

    private String pogoda() {
        try {
            JSONArray miejsca = pobierz("https://geocoding-api.open-meteo.com/v1/search?count=1&language=pl&name=" + url(u.miasto())).optJSONArray("results");
            if (miejsca == null || miejsca.length() == 0) return "Nie znam miejscowości " + u.miasto();
            JSONObject g = miejsca.getJSONObject(0);
            JSONObject d = pobierz("https://api.open-meteo.com/v1/forecast?forecast_days=1&timezone=auto&current=temperature_2m"
                    + "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&latitude=" + g.getDouble("latitude")
                    + "&longitude=" + g.getDouble("longitude"));
            JSONObject dzien = d.getJSONObject("daily");
            return u.miasto() + ": teraz " + Math.round(d.getJSONObject("current").getDouble("temperature_2m")) + " stopni, dziś od "
                    + Math.round(dzien.getJSONArray("temperature_2m_min").getDouble(0)) + " do "
                    + Math.round(dzien.getJSONArray("temperature_2m_max").getDouble(0)) + ". Szansa na opady: "
                    + dzien.getJSONArray("precipitation_probability_max").optInt(0) + " procent";
        } catch (Exception e) {
            Dziennik.pisz("Pogoda: " + e);
            return "Nie mogę teraz sprawdzić pogody";
        }
    }
}
