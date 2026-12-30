package pl.ciastek;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

/** Ekran aplikacji: zgody, klucz i ustawienia. */
public final class MainActivity extends Activity {
    private static final int BRAZ = Color.rgb(60, 31, 18), KREM = Color.rgb(255, 246, 229), BIEL = Color.rgb(255, 252, 246), CZERWONY = Color.rgb(200, 52, 46);
    private Ustawienia u;
    private LinearLayout srodek;
    private Button start;
    private TextView stan;
    private CiastekView ciastko;
    private Glos glos;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final java.util.List<Runnable> odswiezane = new java.util.ArrayList<>();
    private final Runnable co = new Runnable() {
        @Override public void run() {
            for (Runnable r : odswiezane) r.run();
            start.setText(CiastekService.ukryty ? "Pokaż Ciastka" : CiastekService.dziala ? "Wyłącz Ciastka" : "Włącz Ciastka");
            stan.setText(CiastekService.ukryty ? "Jestem ukryty, ale słucham. Powiedz „Ciastek, włącz się”" : !CiastekService.opis.isEmpty() ? CiastekService.opis : CiastekService.dziala
                    ? "Działam. Powiedz „Ciastek, która godzina?”" : "Daj zgody poniżej i włącz mnie");
            h.postDelayed(this, 1000);
        }
    };

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @SuppressLint("BatteryLife")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Dziennik.otworz(this);
        u = new Ustawienia(this);
        glos = new Glos(this, u, tak -> { });
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(KREM);
        s.setFillViewport(true);
        LinearLayout zew = new LinearLayout(this);
        zew.setGravity(Gravity.CENTER_HORIZONTAL);
        srodek = new LinearLayout(this);
        srodek.setOrientation(LinearLayout.VERTICAL);
        srodek.setPadding(dp(18), dp(14), dp(18), dp(40));
        int szer = Math.min(getResources().getDisplayMetrics().widthPixels, dp(600));       // na tablecie nie rozciąga się na cały ekran
        zew.addView(srodek, new LinearLayout.LayoutParams(szer, ViewGroup.LayoutParams.WRAP_CONTENT));
        s.addView(zew);
        setContentView(s);
        s.setClipToPadding(false);
        s.setOnApplyWindowInsetsListener((v, i) -> {                 // Android 15 rysuje też pod paskami i klawiaturą
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets p = i.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                v.setPadding(p.left, p.top, p.right, p.bottom);
            }
            return i;
        });

        ciastko = new CiastekView(this, new CiastekView.Dotyk() {
            @Override public void klik() { ciastko.polecenie("salto"); }
            @Override public void dlugo() { ciastko.polecenie("tancz"); }
            @Override public void przesun(float x, float y, boolean k) { }
            @Override public void wysokosc(double w) { ciastko.setTranslationY((float) (-w * ciastko.getHeight() * .4)); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(170), dp(170));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(20);
        srodek.addView(ciastko, lp);
        TextView tytul = tekst(srodek, "Ciastek", 30, true);
        tytul.setGravity(Gravity.CENTER);
        tekst(srodek, wersja(this), 13, false).setGravity(Gravity.CENTER);
        stan = tekst(srodek, "", 15, false);
        stan.setGravity(Gravity.CENTER);
        start = przycisk(srodek, "Włącz Ciastka", v -> przelacz());
        start.setTextSize(18);

        LinearLayout k = karta("Zgody");
        zgoda(k, "Mikrofon i powiadomienia", "Bez mikrofonu Ciastek nie słyszy.",
                () -> checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED, this::mikrofon);
        zgoda(k, "Wyświetlanie nad aplikacjami", "Żeby było go widać nad innymi aplikacjami.", () -> Settings.canDrawOverlays(this),
                () -> otworz(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        zgoda(k, "Praca w tle", "Żeby telefon go nie zamykał.",
                () -> ((PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName()),
                () -> otworz(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))));
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) zgoda(k, "Dzwonienie (nieobowiązkowe)",
                "Powiedz „zadzwoń do mamy”. Ciastek szuka osoby w kontaktach i zawsze pyta, zanim zadzwoni. Kontaktów nie wysyła do Gemini.",
                () -> checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
                        && checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED,
                () -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE}, 2));
        if (Akcje.maEkran(this)) zgoda(k, "Patrzenie i klikanie (nieobowiązkowe)", "Po włączeniu Ciastek może czytać ekran i klikać, gdy go poprosisz. Ekran wysyła do "
                + "Gemini tylko na prośbę albo gdy ma założone okulary. Gdy telefon blokuje włączenie: Informacje o aplikacji, trzy kropki, "
                + "„Zezwól na ustawienia z ograniczeniami”.", () -> EkranService.ja != null,
                () -> otworz(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        if (Akcje.maEkran(this)) {
            zgoda(k, "Czytanie powiadomień (nieobowiązkowe)", "Na prośbę „przeczytaj powiadomienia” i w trybie jazdy. Zostają w telefonie, a kody pomija.",
                    () -> {
                        String w = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
                        return w != null && w.contains(getPackageName() + "/");
                    }, () -> otworz(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
            if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) zgoda(k, "Wysyłanie SMS-ów (nieobowiązkowe)",
                    "Powiedz „wyślij SMS do mamy, że będę później”. Zawsze przeczyta treść i zapyta, zanim wyśle.",
                    () -> checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.READ_CONTACTS)
                            == PackageManager.PERMISSION_GRANTED, () -> requestPermissions(new String[]{Manifest.permission.SEND_SMS, Manifest.permission.READ_CONTACTS}, 3));
        }
        przycisk(k, "Informacje o aplikacji", v -> otworz(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));

        k = karta("Klucz Gemini");
        tekst(k, "Ten sam co na komputerze. Zostaje tylko w tym telefonie.", 14, false);
        EditText klucz = pole(k, "Wklej klucz", u.klucz(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        przycisk(k, "Zapisz klucz", v -> {
            u.ustaw("klucz", klucz.getText().toString().trim());
            odswiezUsluge();
            Toast.makeText(this, "Zapisane", Toast.LENGTH_SHORT).show();
        });

        k = karta("Obrazki");
        tekst(k, "Powiedz „narysuj smoka jedzącego pizzę”. Potrzebne jest darmowe konto Cloudflare: identyfikator konta i klucz z uprawnieniem "
                + "Workers AI. Oba zostają tylko w tym telefonie.", 14, false);
        EditText konto = pole(k, "Identyfikator konta (Account ID)", u.cfKonto(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText cf = pole(k, "Klucz (API Token)", u.cfKlucz(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        przycisk(k, "Zapisz", v -> {
            u.ustaw("cf_konto", konto.getText().toString().trim());
            u.ustaw("cf_klucz", cf.getText().toString().trim());
            Toast.makeText(this, "Zapisane", Toast.LENGTH_SHORT).show();
        });
        przycisk(k, "Otwórz stronę Cloudflare", v -> otworz(new Intent(Intent.ACTION_VIEW, Uri.parse("https://dash.cloudflare.com/"))));

        k = karta("Słuchanie");
        tekst(k, "Szept: dotknij Ciastka i szepcz. Odpowie też cicho.", 14, false);
        tekst(k, "Tryb słuchania: powiedz „tylko słuchaj”. Nic nie mówi, dopóki nie powiesz „możesz już mówić” albo go nie dotkniesz. Nagranie trafia do Gemini tylko wtedy, gdy potem zapytasz, co o tym myśli.", 14, false);
        przelacznik(k, "Czekaj na „Ciastek”. Bez tego słucha dopiero po dotknięciu i zużywa mniej baterii", u.tryb().equals("imie"),
                v -> u.ustaw("tryb", v ? "imie" : "dotyk"));
        przelacznik(k, "Po „wyłącz się” schowaj się i czekaj na „włącz się”. Mikrofon wtedy dalej działa", u.ukrywanie(), v -> u.ustaw("ukrywanie", v));
        przelacznik(k, "Słuchaj też przy zgaszonym ekranie. Mocno zużywa baterię", u.zgaszony(), v -> u.ustaw("zgaszony", v));
        if (Build.VERSION.SDK_INT >= 33) przelacznik(k, "Dokładniejsze rozpoznawanie mowy wbudowane w telefon (zwykle Google)", u.dokladniej(), v -> u.ustaw("dokladniej", v));
        przelacznik(k, "Wysyłaj nagranie pytania do Gemini, wtedy lepiej rozumie", u.nagranie(), v -> u.ustaw("nagranie", v));
        suwak(k, "cisza", 8, 30, u.cisza(), v -> "Czeka po zdaniu: " + v / 10 + "," + v % 10 + " s");

        k = karta("Kto mówi");
        tekst(k, "Ciastek może słuchać tylko Ciebie. Najpierw nagraj 6 zdań. To wygoda, a nie zabezpieczenie: ktoś z podobnym głosem może przejść. "
                + "Nagrań nie zapisuje, tylko liczby opisujące głos, i zostają one w telefonie.", 14, false);
        android.widget.RadioGroup rg = new android.widget.RadioGroup(this);
        String[][] tryby = {{"wyl", "Wyłączone: słucha wszystkich"}, {"proba", "Tryb próbny: słucha wszystkich i zapisuje raport"}, {"wl", "Włączone: słucha tylko zapisanych osób"}};
        for (int i = 0; i < tryby.length; i++) {
            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setId(i + 1);
            rb.setText(tryby[i][1]);
            rb.setTextSize(15);
            rb.setTextColor(BRAZ);
            rb.setMinHeight(dp(44));
            rb.setButtonTintList(ColorStateList.valueOf(CZERWONY));
            rg.addView(rb);
            if (u.trybGlosu().equals(tryby[i][0])) rg.check(i + 1);
        }
        rg.setOnCheckedChangeListener((g, id) -> {
            if (id < 1) return;
            if (id > 1 && u.lista("glosy").isEmpty()) {
                Toast.makeText(this, "Najpierw nagraj swój głos", Toast.LENGTH_LONG).show();
                g.check(1);
                return;
            }
            u.ustaw("glos_tryb", tryby[id - 1][0]);
        });
        k.addView(rg);
        przycisk(k, "Nagraj mój głos", v -> nagrajGlos("Ty"));
        przycisk(k, "Dodaj drugą osobę", v -> {
            EditText imie = new EditText(this);
            imie.setHint("Imię, np. Brat");
            new android.app.AlertDialog.Builder(this).setTitle("Kogo dodać?").setView(imie).setPositiveButton("Dalej", (d, n) -> {
                String i = imie.getText().toString().trim();
                if (!i.isEmpty()) nagrajGlos(i);
            }).setNegativeButton("Anuluj", null).show();
        });
        suwak(k, "glos_prog", 25, 85, u.prog(), v -> "Jak ostro sprawdza: " + v + "% (mniej = luźniej)");
        przycisk(k, "Raport z trybu próbnego", v -> {
            String r = Odcisk.raport(u.lista("proba"), u.prog());
            new android.app.AlertDialog.Builder(this).setTitle("Raport").setMessage(r).setPositiveButton("Zamknij", null)
                    .setNeutralButton("Wyślij", (d, n) -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "raport głosu").putExtra(Intent.EXTRA_TEXT, r), "Wyślij raport")))
                    .setNegativeButton("Wyczyść", (d, n) -> u.zapisz("proba", new java.util.ArrayList<>())).show();
        });
        przycisk(k, "Usuń zapisane głosy", v -> new android.app.AlertDialog.Builder(this).setMessage("Usunąć wszystkie zapisane głosy?")
                .setPositiveButton("Usuń", (d, n) -> {
                    u.zapisz("glosy", new java.util.ArrayList<>());
                    rg.check(1);
                }).setNegativeButton("Zostaw", null).show());

        k = karta("Przypomnienia");
        tekst(k, "Powiedz „przypomnij mi jutro o 8 o plecaku” albo „jak będę w sklepie, przypomnij o mleku”. Lokalizacja działa tylko, gdy czeka przypomnienie "
                + "o miejscu, i tylko, gdy Ciastek jest włączony (może być ukryty). Sklepów szuka w mapie OpenStreetMap, której wysyła przybliżone położenie.", 14, false);
        przycisk(k, "Pokaż przypomnienia", v -> {
            java.util.List<Miejsca.Wpis> l = Przypomnienia.lista(u);
            l.removeIf(w -> !w.czeka());
            String[] n = new String[l.size()];
            for (int i = 0; i < n.length; i++) n[i] = Przypomnienia.opis(l.get(i));
            android.app.AlertDialog.Builder okno = new android.app.AlertDialog.Builder(this).setTitle(n.length == 0 ? "Nic nie czeka" : "Dotknij, żeby usunąć")
                    .setPositiveButton("Zamknij", null);
            if (n.length > 0) okno.setItems(n, (d, i) -> new android.app.AlertDialog.Builder(this).setMessage("Usunąć: " + n[i] + "?")
                    .setPositiveButton("Usuń", (d2, x) -> Przypomnienia.usun(this, u, l.get(i).id)).setNegativeButton("Zostaw", null).show());
            okno.show();
        });

        k = karta("Tryb nocny");
        tekst(k, "Mówi dużo ciszej, krócej i sam nie spaceruje. Działa też „włącz tryb nocny”.", 14, false);
        przelacznik(k, "Włączaj sam o wybranych godzinach", u.p.getBoolean("noc_sam", false), v -> u.ustaw("noc_sam", v));
        suwak(k, "noc_od", 18, 23, u.p.getInt("noc_od", 22), v -> "Od " + v + ":00");
        suwak(k, "noc_do", 4, 11, u.p.getInt("noc_do", 7), v -> "Do " + v + ":00");

        k = karta("Głos");
        TextView ktory = tekst(k, "Klikaj, aż trafisz na głos, który Ci pasuje. Męskie i damskie są wymieszane.", 14, false);
        przycisk(k, "Następny głos", v -> ktory.setText(glos.nastepny()));
        przycisk(k, "Posłuchaj próbki", v -> glos.probka());
        suwak(k, "glosnosc", 10, 250, u.glosnosc(), v -> "Głośność Ciastka: " + v + "%");
        suwak(k, "tempo", 60, 180, u.tempo(), v -> "Szybkość mówienia: " + v + "%");
        suwak(k, "wysokosc", 60, 190, u.wysokosc(), v -> "Wysokość głosu: " + v + "%");
        przycisk(k, "Pobierz głosy w telefonie", v -> otworz(new Intent("com.android.settings.TTS_SETTINGS")));

        k = karta("Wygląd");
        suwak(k, "wielkosc", 70, 240, u.wielkosc(), v -> "Wielkość: " + v);
        przelacznik(k, "Czasem sam spaceruje po dole ekranu", u.spacer(), v -> u.ustaw("spacer", v));
        przelacznik(k, "Dymek z tekstem", u.dymek(), v -> u.ustaw("dymek", v));

        k = karta("Połączenie z komputerem");
        tekst(k, "Na komputerze powiedz Ciastkowi „połącz z telefonem” i wpisz tu kod z ekranu. Potem mów np. „na komputerze włącz Spotify”, „wyłącz komputer” albo „idź na komputer”. "
                + "Oba urządzenia muszą być w tym samym Wi-Fi.", 14, false);
        EditText kod = pole(k, "XXXX-XXXX-XXXX", u.p.getString("pc_kod", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextView pcStan = tekst(k, u.p.getString("pc_kod", "").isEmpty() ? "Niepołączony" : "Połączony z: " + u.p.getString("pc_nazwa", "komputer"), 14, false);
        przycisk(k, "Połącz", v -> {
            String t = Polaczenie.czystyKod(kod.getText().toString());
            if (t.length() != 12) {
                pcStan.setText("Kod ma 12 znaków. Sprawdź go jeszcze raz.");
                return;
            }
            pcStan.setText("Szukam komputera...");
            new Thread(() -> {
                String wynik;
                try {
                    Polaczenie p = new Polaczenie(t);
                    org.json.JSONObject o = new org.json.JSONObject(p.wyslij("{\"typ\":\"co_nowego\",\"czas\":" + System.currentTimeMillis() + "}", 6000));
                    u.p.edit().putString("pc_kod", t).putString("pc_adres", p.adres).putString("pc_nazwa", o.optString("nazwa")).putString("pc_mac", o.optString("mac")).apply();
                    wynik = "Połączony z: " + o.optString("nazwa");
                } catch (java.io.IOException | org.json.JSONException | java.security.GeneralSecurityException e) {
                    wynik = "Nie udało się. " + (e.getMessage() == null ? "" : e.getMessage()) + ". Sprawdź kod, to samo Wi-Fi i czy zapora Windowsa pozwala Ciastkowi na sieci prywatne.";
                }
                String w = wynik;
                runOnUiThread(() -> pcStan.setText(w));
            }, "parowanie").start();
        });
        przycisk(k, "Rozłącz", v -> {
            android.content.SharedPreferences.Editor ed = u.p.edit();
            for (String n : u.p.getAll().keySet()) if (n.startsWith("pc_") || n.startsWith("baza_") || n.startsWith("l_baza_")) ed.remove(n);
            ed.apply();
            kod.setText("");
            pcStan.setText("Niepołączony");
        });

        k = karta("Zagadywanie");
        tekst(k, "Ciastek czasem sam pokaże dymek z pomysłem albo wspomnieniem. Nigdy w nocy ani na głos.", 14, false);
        suwak(k, "zagaduje", 0, 5, u.p.getInt("zagaduje", 2), v -> v == 0 ? "Nie zagaduje" : "Najwyżej " + v + " razy dziennie");

        k = karta("Umiejętności");
        tekst(k, "Powiedz: „naucz się…” albo „jak powiem dobranoc, to ścisz telefon i ustaw budzik na siódmą”. Ciastek ułoży to z tego, co umie, opisze i zapyta, "
                + "czy dodać.", 14, false);
        przycisk(k, "Pokaż umiejętności", v -> {
            java.util.List<Umiejetnosci.Umiejetnosc> l = Umiejetnosci.lista(u.lista("umiejetnosci"));
            if (l.isEmpty()) {
                new android.app.AlertDialog.Builder(this).setTitle("Umiejętności").setMessage("Jeszcze niczego się nie nauczył.").setPositiveButton("Zamknij", null).show();
                return;
            }
            String[] nazwy = new String[l.size()];
            for (int i = 0; i < nazwy.length; i++) nazwy[i] = l.get(i).nazwa;
            new android.app.AlertDialog.Builder(this).setTitle("Umiejętności").setItems(nazwy, (d, i) -> new android.app.AlertDialog.Builder(this)
                    .setTitle(nazwy[i]).setMessage("Uruchamia się na: " + String.join(", ", l.get(i).zwroty) + "\n\nKroki:\n" + String.join("\n", l.get(i).kroki))
                    .setPositiveButton("Zamknij", null).setNegativeButton("Usuń", (d2, n) -> Akcje.usunUmiejetnosc(u, nazwy[i])).show())
                    .setPositiveButton("Zamknij", null).show();
        });
        przycisk(k, "Czego jeszcze nie umie", v -> {
            java.util.List<String> braki = u.lista("braki");
            java.util.Collections.reverse(braki);
            String t = braki.isEmpty() ? "Na razie pusto." : String.join("\n", braki);
            new android.app.AlertDialog.Builder(this).setTitle("Czego nie umie").setMessage(t).setPositiveButton("Zamknij", null)
                    .setNeutralButton("Kopiuj", (d, n) -> ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                            .setPrimaryClip(android.content.ClipData.newPlainText("braki", t)))
                    .setNegativeButton("Wyczyść", (d, n) -> u.zapisz("braki", new java.util.ArrayList<>())).show();
        });

        k = karta("Charakter i dzienniczek");
        tekst(k, "Ma swoje ulubione rzeczy i pisze dzienniczek po rozmowach. Jego charakter powoli się zmienia, zależnie od tego, jak go traktujesz. "
                + "Wszystko zostaje w telefonie, a do Gemini idzie krótki opis razem z pytaniem.", 14, false);
        przelacznik(k, "Niech się rozwija (działa z pamięcią rozmów)", u.rozwoj(), v -> u.ustaw("rozwoj", v));
        przycisk(k, "Zajrzyj do dzienniczka", v -> {
            java.util.List<String> d = u.lista("dziennik");
            java.util.Collections.reverse(d);
            new android.app.AlertDialog.Builder(this).setTitle("Dzienniczek Ciastka").setMessage(Tozsamosc.oSobie(u.cechy()) + ".\n\n"
                    + (d.isEmpty() ? "Nie ma jeszcze żadnego wpisu." : String.join("\n\n", d))).setPositiveButton("Zamknij", null).show();
        });
        przycisk(k, "Zacznij od nowa", v -> new android.app.AlertDialog.Builder(this).setMessage("Usunąć dzienniczek i wylosować nowy charakter?")
                .setPositiveButton("Usuń", (d, n) -> u.nowaTozsamosc()).setNegativeButton("Zostaw", null).show());

        k = karta("Pamięć rozmów");
        tekst(k, "Po rozmowie Gemini robi krótkie streszczenie, a Ciastek zapisuje je w telefonie i dołącza do następnych pytań.", 14, false);
        przelacznik(k, "Pamiętaj, o czym rozmawialiśmy", u.rozmowy(), v -> u.ustaw("rozmowy", v));
        przycisk(k, "Pokaż, co pamięta", v -> {
            java.util.List<String> r = u.lista("rozmowy"), f = u.lista("pamiec");
            java.util.Collections.reverse(r);
            String t = (f.isEmpty() ? "" : "Kazałeś zapamiętać:\n" + String.join("\n", f) + "\n\n")
                    + (r.isEmpty() ? "Nie ma jeszcze żadnej zapisanej rozmowy." : "Rozmowy:\n" + String.join("\n\n", r));
            new android.app.AlertDialog.Builder(this).setTitle("Pamięć Ciastka").setMessage(t).setPositiveButton("Zamknij", null).show();
        });
        przycisk(k, "Usuń zapisane rozmowy", v -> new android.app.AlertDialog.Builder(this).setMessage("Usunąć wszystkie zapisane rozmowy? Zniknie też dzienniczek.")
                .setPositiveButton("Usuń", (d, n) -> Akcje.zapomnijRozmowy(u)).setNegativeButton("Zostaw", null).show());

        k = karta("Ostatnio zrobione");
        przycisk(k, "Ostatnie rozwiązanie", v -> startActivity(new Intent(this, WynikActivity.class)));
        przycisk(k, "Ostatni obrazek", v -> startActivity(new Intent(this, WynikActivity.class).putExtra("obraz", true)));

        k = karta("Pogoda");
        EditText miasto = pole(k, "Miejscowość", u.miasto(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        przycisk(k, "Zapisz miejscowość", v -> {
            String m = miasto.getText().toString().trim();
            if (!m.isEmpty()) u.ustaw("miasto", m);
            Toast.makeText(this, "Zapisane", Toast.LENGTH_SHORT).show();
        });

        k = karta("Aktualizacje");
        tekst(k, "Raz dziennie sprawdza, czy jest nowa wersja, i pyta, zanim ją pobierze. Działa też „zaktualizuj się”.", 14, false);
        przelacznik(k, "Sprawdzaj nowe wersje", u.p.getBoolean("aktualizacje", true), v -> u.ustaw("aktualizacje", v));

        k = karta("Coś nie działa?");
        tekst(k, "Log zawiera to, co mówisz do Ciastka, i jego odpowiedzi. Klucza w nim nie ma.", 14, false);
        przycisk(k, "Wyślij log", v -> {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "latest.log").putExtra(Intent.EXTRA_TEXT, Dziennik.czytaj());
            startActivity(Intent.createChooser(i, "Wyślij log"));
        });
    }

    static String wersja(android.content.Context c) {
        try {
            return "wersja " + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    @Override protected void onResume() {
        super.onResume();
        ciastko.widoczny(true);
        h.post(co);
    }

    @Override protected void onPause() {
        h.removeCallbacks(co);
        ciastko.widoczny(false);
        super.onPause();
    }

    @Override protected void onDestroy() {
        glos.zamknij();
        super.onDestroy();
    }

    private void mikrofon() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS}, 1);
        else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
    }

    private void nagrajGlos(String kto) {
        if (!CiastekService.dziala) {
            Toast.makeText(this, "Najpierw włącz Ciastka", Toast.LENGTH_LONG).show();
            return;
        }
        startService(new Intent(this, CiastekService.class).setAction(CiastekService.NAUKA_GLOSU).putExtra("kto", kto));
    }

    private void przelacz() {
        Intent i = new Intent(this, CiastekService.class);
        if (CiastekService.ukryty) startService(i.setAction(CiastekService.POKAZ));
        else if (CiastekService.dziala) stopService(i);
        else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) mikrofon();
        else if (!Settings.canDrawOverlays(this))
            otworz(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        else startForegroundService(i);
    }

    private void odswiezUsluge() {
        if (CiastekService.dziala) startService(new Intent(this, CiastekService.class).setAction(CiastekService.ODSWIEZ));
    }

    private void otworz(Intent i) {
        try {
            startActivity(i);
        } catch (RuntimeException e) {
            Toast.makeText(this, "Ten telefon nie ma takiego ekranu", Toast.LENGTH_LONG).show();
        }
    }

    // ----- klocki ekranu -----

    private GradientDrawable tlo(int kolor, int promien) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(kolor);
        g.setCornerRadius(dp(promien));
        return g;
    }

    private LinearLayout karta(String tytul) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setPadding(dp(16), dp(14), dp(16), dp(14));
        k.setBackground(tlo(BIEL, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        srodek.addView(k, lp);
        tekst(k, tytul, 19, true);
        return k;
    }

    private TextView tekst(LinearLayout gdzie, String t, int wielkosc, boolean gruby) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(wielkosc);
        v.setTextColor(BRAZ);
        if (gruby) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0, dp(4), 0, dp(4));
        gdzie.addView(v, new LinearLayout.LayoutParams(-1, -2));
        return v;
    }

    private Button przycisk(LinearLayout gdzie, String t, View.OnClickListener co) {
        Button p = new Button(this);
        p.setText(t);
        p.setAllCaps(false);
        p.setTextSize(15);
        p.setTextColor(Color.WHITE);
        p.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), tlo(CZERWONY, 14), null));
        p.setOnClickListener(co);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
        lp.topMargin = dp(8);
        gdzie.addView(p, lp);
        return p;
    }

    private void zgoda(LinearLayout k, String nazwa, String po, BooleanSupplier jest, Runnable popros) {
        TextView t = tekst(k, nazwa, 16, true);
        tekst(k, po, 14, false);
        Button p = przycisk(k, "Włącz", v -> popros.run());
        odswiezane.add(() -> {
            boolean ok = jest.getAsBoolean();
            t.setText(ok ? "✓ " + nazwa : nazwa);
            p.setVisibility(ok ? View.GONE : View.VISIBLE);
        });
    }

    private EditText pole(LinearLayout k, String podpowiedz, String v, int typ) {
        EditText e = new EditText(this);
        e.setHint(podpowiedz);
        e.setInputType(typ);
        e.setText(v);
        e.setTextColor(BRAZ);
        e.setHintTextColor(Color.rgb(130, 96, 74));
        k.addView(e, new LinearLayout.LayoutParams(-1, dp(52)));
        return e;
    }

    private interface Zmiana { void na(boolean v); }

    private void przelacznik(LinearLayout k, String t, boolean v, Zmiana z) {
        CheckBox c = new CheckBox(this);
        c.setText(t);
        c.setTextSize(15);
        c.setTextColor(BRAZ);
        c.setButtonTintList(ColorStateList.valueOf(CZERWONY));
        c.setMinHeight(dp(48));
        c.setChecked(v);
        c.setOnCheckedChangeListener((w, n) -> {
            z.na(n);
            odswiezUsluge();
        });
        k.addView(c, new LinearLayout.LayoutParams(-1, -2));
    }

    private void suwak(LinearLayout k, String nazwa, int od, int doIlu, int teraz, IntFunction<String> opis) {
        TextView t = tekst(k, opis.apply(teraz), 15, false);
        SeekBar s = new SeekBar(this);
        s.setMax(doIlu - od);
        s.setProgress(teraz - od);
        s.setProgressTintList(ColorStateList.valueOf(CZERWONY));
        s.setThumbTintList(ColorStateList.valueOf(CZERWONY));
        s.setContentDescription(opis.apply(teraz));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar x, int v, boolean czlowiek) { t.setText(opis.apply(od + v)); }
            @Override public void onStartTrackingTouch(SeekBar x) { }
            @Override public void onStopTrackingTouch(SeekBar x) {
                u.ustaw(nazwa, od + x.getProgress());
                odswiezUsluge();
            }
        });
        k.addView(s, new LinearLayout.LayoutParams(-1, dp(44)));
    }
}
