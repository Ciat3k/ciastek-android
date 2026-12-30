package pl.ciastek;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;

/** Ustawienia, notatki, lista i pamięć. Wszystko zostaje w prywatnych plikach aplikacji. */
final class Ustawienia {
    final SharedPreferences p;

    Ustawienia(Context c) { p = c.getApplicationContext().getSharedPreferences("ciastek", Context.MODE_PRIVATE); }

    String klucz() { return p.getString("klucz", ""); }
    String charakter() { return p.getString("charakter", "normalny"); }
    String miasto() { return p.getString("miasto", "Gniewczyna Łańcucka"); }
    /** "imie" = czeka na imię, gdy ekran jest włączony. "dotyk" = słucha dopiero po dotknięciu. */
    String tryb() { return p.getString("tryb", "imie"); }
    int wielkosc() { return p.getInt("wielkosc", 110); }
    int cisza() { return p.getInt("cisza", 13); }
    int wysokosc() { return p.getInt("wysokosc", 125); }
    /** Głośność samego Ciastka. 100 = tak głośno jak multimedia, więcej = podgłośniony. */
    int glosnosc() { return p.getInt("glosnosc", 100); }
    int tempo() { return p.getInt("tempo", 108); }
    boolean nagranie() { return p.getBoolean("nagranie", true); }
    String glos() { return p.getString("glos", ""); }
    boolean zgaszony() { return p.getBoolean("zgaszony", false); }
    boolean rozmowy() { return p.getBoolean("rozmowy", true); }
    /** Prowadzi dzienniczek, a jego charakter powoli się zmienia. */
    boolean rozwoj() { return p.getBoolean("rozwoj", true); }
    boolean ukrywanie() { return p.getBoolean("ukrywanie", true); }
    boolean dokladniej() { return p.getBoolean("dokladniej", true); }
    boolean spacer() { return p.getBoolean("spacer", false); }
    String cfKonto() { return p.getString("cf_konto", ""); }
    String cfKlucz() { return p.getString("cf_klucz", ""); }
    boolean dymek() { return p.getBoolean("dymek", true); }

    void ustaw(String nazwa, String v) { p.edit().putString(nazwa, v).apply(); }
    void ustaw(String nazwa, int v) { p.edit().putInt(nazwa, v).apply(); }
    void ustaw(String nazwa, boolean v) { p.edit().putBoolean(nazwa, v).apply(); }

    List<String> lista(String nazwa) { return new ArrayList<>(Tekst.linie(p.getString("l_" + nazwa, ""))); }
    void zapisz(String nazwa, List<String> l) { p.edit().putString("l_" + nazwa, String.join("\n", l)).apply(); }

    void dopisz(String nazwa, String co, int najwyzej) {
        List<String> l = lista(nazwa);
        l.add(co.replace('\n', ' '));
        while (l.size() > najwyzej) l.remove(0);
        zapisz(nazwa, l);
    }

    /** Za pierwszym razem losuje upodobania i charakter, więc każdy Ciastek jest trochę inny. */
    void upewnijTozsamosc() {
        if (!p.getString("toz_cechy", "").isEmpty()) return;
        java.util.Random r = new java.util.Random();
        p.edit().putString("toz_cechy", Tozsamosc.losoweCechy(r)).putString("toz_lubi", Tozsamosc.losowe(r))
                .putString("toz_od", java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d.MM.yyyy"))).apply();
    }

    String cechy() {
        upewnijTozsamosc();
        return p.getString("toz_cechy", "");
    }

    String tozsamosc() {
        if (!rozwoj()) return "";
        return Tozsamosc.opis(p.getString("toz_od", "dziś"), p.getString("toz_lubi", ""), cechy(), lista("zdania"), lista("dziennik"));
    }

    void nowaTozsamosc() {
        p.edit().remove("toz_cechy").remove("toz_lubi").remove("toz_od").remove("l_zdania").remove("l_dziennik").apply();
        upewnijTozsamosc();
    }

    /** Czyj głos słucha: wyl = każdy, proba = każdy, ale zapisuje raport, wl = tylko zapisane osoby. */
    String trybGlosu() { return p.getString("glos_tryb", "wyl"); }
    int prog() { return p.getInt("glos_prog", 50); }

    /** Tryb nocny: ręcznie do rana albo sam, w wybranych godzinach. */
    boolean noc() {
        String recznie = p.getString("noc_recznie", "");
        if (!recznie.isEmpty() && System.currentTimeMillis() < p.getLong("noc_recznie_do", 0)) return recznie.equals("tak");
        if (!p.getBoolean("noc_sam", false)) return false;
        int g = java.time.LocalTime.now().getHour(), od = p.getInt("noc_od", 22), doo = p.getInt("noc_do", 7);
        return od <= doo ? g >= od && g < doo : g >= od || g < doo;
    }

    void noc(boolean tak) {
        java.time.LocalDateTime t = java.time.LocalDateTime.now(), rano = t.toLocalDate().atTime(p.getInt("noc_do", 7), 0);
        if (!rano.isAfter(t)) rano = rano.plusDays(1);
        p.edit().putString("noc_recznie", tak ? "tak" : "nie").putLong("noc_recznie_do", Przypomnienia.milis(rano)).apply();
    }

    static String opisCharakteru(String c) {
        switch (c) {
            case "sarkastyczny": return "Jesteś sarkastyczny i lekko przemądrzały, żartujesz z sytuacji, ale zawsze pomagasz i nie obrażasz.";
            case "miły": return "Jesteś bardzo ciepły i serdeczny, ale mówisz prawdę, gdy coś jest złym pomysłem.";
            case "szalony": return "Jesteś zwariowany i pełen energii, rzucasz dziwne ciastkowe porównania, ale odpowiedź ma być zrozumiała.";
            default: return "Jesteś wesoły i pomocny.";
        }
    }
}
