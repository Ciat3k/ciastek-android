package pl.ciastek;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Rozmowa z Gemini. Odpowiedź przychodzi kawałkami, więc Ciastek zaczyna mówić, zanim AI skończy. */
final class Gemini {
    static final class Blad extends Exception {
        Blad(String co) { super(co); }
    }

    interface Kawalek { void nowy(String calyTekst); }
    interface Log { void pisz(String co); }

    static final List<String> SZYBKIE = Arrays.asList("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.6-flash");
    static final List<String> DOKLADNE = Arrays.asList("gemini-3.6-flash", "gemini-3.8-flash", "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite");
    static final String SCHEMAT = "{\"type\":\"OBJECT\",\"properties\":{\"slysze\":{\"type\":\"STRING\"},"
            + "\"komenda\":{\"type\":\"STRING\"},\"szukaj\":{\"type\":\"STRING\"},\"mina\":{\"type\":\"STRING\"},"
            + "\"mow\":{\"type\":\"STRING\"}},\"required\":[\"slysze\",\"komenda\",\"szukaj\",\"mina\",\"mow\"],"
            + "\"propertyOrdering\":[\"slysze\",\"komenda\",\"szukaj\",\"mina\",\"mow\"]}";

    private final String adres;
    private final Log log;
    volatile String klucz = "";
    private final Map<String, Long> odpoczywa = new ConcurrentHashMap<>();
    private volatile HttpURLConnection biezace;
    private volatile boolean przerwane;

    Gemini(String adres, Log log) {
        this.adres = adres;
        this.log = log;
    }

    /** Można wołać z innego wątku. */
    void przerwij() {
        przerwane = true;
        HttpURLConnection p = biezace;
        if (p != null) new Thread(p::disconnect).start();
    }

    static String wiadomosc(String rola, String tekst) {
        return "{\"role\":\"" + rola + "\",\"parts\":[{\"text\":" + Tekst.json(tekst) + "}]}";
    }

    static String wiadomosc(String tekst, byte[] wav, byte[] jpeg) {
        StringBuilder b = new StringBuilder("{\"role\":\"user\",\"parts\":[{\"text\":" + Tekst.json(tekst) + "}");
        if (wav != null) dolacz(b, "audio/wav", wav);
        if (jpeg != null) dolacz(b, "image/jpeg", jpeg);
        return b.append("]}").toString();
    }

    static String wiadomosc(String tekst, List<byte[]> jpegi) {
        StringBuilder b = new StringBuilder("{\"role\":\"user\",\"parts\":[{\"text\":" + Tekst.json(tekst) + "}");
        for (byte[] j : jpegi) dolacz(b, "image/jpeg", j);
        return b.append("]}").toString();
    }

    private static void dolacz(StringBuilder b, String typ, byte[] co) {
        b.append(",{\"inline_data\":{\"mime_type\":\"").append(typ).append("\",\"data\":\"")
                .append(Base64.getEncoder().encodeToString(co)).append("\"}}");
    }

    /** Pyta modele po kolei i zwraca cały tekst odpowiedzi. */
    String pytaj(List<String> modele, String instrukcja, List<String> wiadomosci, String schemat, int limitMs,
                 Kawalek kawalek) throws Blad {
        return pytaj(modele, instrukcja, wiadomosci, schemat, limitMs, kawalek, "LOW", true, "");
    }

    /** poziom = jak mocno ma myśleć, json = czy odpowiedź ma być obiektem, narzedzia = np. liczenie kodem. */
    String pytaj(List<String> modele, String instrukcja, List<String> wiadomosci, String schemat, int limitMs,
                 Kawalek kawalek, String poziom, boolean json, String narzedzia) throws Blad {
        przerwane = false;
        if (klucz.isEmpty()) throw new Blad("Nie mam klucza Gemini. Wpisz go w aplikacji");
        String ostatni = "AI teraz nie działa, spróbuj za chwilę";
        long koniec = System.currentTimeMillis() + (limitMs < 30_000 ? 2L * limitMs : 10L * limitMs);      // krótkie pytania nie mogą czekać na wszystkie modele po kolei
        for (int runda = 0; runda < 2; runda++) {
            boolean przeciazone = false;
            for (String model : modele) {
                if (przerwane) throw new Blad("");
                if (System.currentTimeMillis() > koniec) throw new Blad(ostatni);
                if (System.currentTimeMillis() < odpoczywa.getOrDefault(model, 0L)) continue;
                StringBuilder tekst = new StringBuilder();
                try {
                    boolean lekki = model.contains("lite");
                    String cialo = "{\"system_instruction\":{\"parts\":[{\"text\":" + Tekst.json(instrukcja) + "}]},\"contents\":["
                            + String.join(",", wiadomosci) + "]" + (narzedzia.isEmpty() ? "" : ",\"tools\":" + narzedzia)
                            + ",\"generationConfig\":{\"responseMimeType\":\"" + (json ? "application/json" : "text/plain") + "\""
                            + (schemat == null ? "" : ",\"responseSchema\":" + schemat)
                            + (lekki ? "" : ",\"thinkingConfig\":{\"thinkingLevel\":\"" + poziom + "\"}") + "}}";
                    int kod = strumien(model, cialo, limitMs, tekst, kawalek);
                    if (kod == 200 && tekst.length() > 0) return tekst.toString();
                    if (kod == 401 || kod == 403 || (kod == 400 && lekki && narzedzia.isEmpty())) throw new Blad("AI odrzuciło zapytanie, sprawdź klucz");
                    if (kod == 429) ostatni = "Darmowy limit AI się skończył, spróbuj później";
                    przeciazone |= kod >= 500;
                } catch (SocketTimeoutException e) {
                    if (tekst.length() > 0) return tekst.toString();
                    log.pisz("AI " + model + ": brak odpowiedzi na czas");
                    ostatni = "Gemini nie odpowiedziało na czas";
                    odpoczywa.put(model, System.currentTimeMillis() + 180_000);
                } catch (IOException e) {
                    if (przerwane) throw new Blad("");
                    if (tekst.length() > 0) return tekst.toString();
                    log.pisz("AI " + model + ": " + e);
                    ostatni = "Nie mam połączenia z internetem";
                    break;
                }
            }
            if (!przeciazone) break;
            try { Thread.sleep(1500); } catch (InterruptedException e) { throw new Blad(""); }
            odpoczywa.values().removeIf(v -> v - System.currentTimeMillis() < 16000);
        }
        throw new Blad(ostatni);
    }

    private int strumien(String model, String cialo, int limitMs, StringBuilder tekst, Kawalek kawalek) throws IOException {
        HttpURLConnection p = (HttpURLConnection) new URL(adres + "/v1beta/models/" + model
                + ":streamGenerateContent?alt=sse").openConnection();
        biezace = p;
        try {
            p.setRequestMethod("POST");
            p.setDoOutput(true);
            p.setConnectTimeout(8000);
            p.setReadTimeout(limitMs);
            p.setRequestProperty("Content-Type", "application/json");
            p.setRequestProperty("x-goog-api-key", klucz);
            byte[] dane = cialo.getBytes(StandardCharsets.UTF_8);
            p.setFixedLengthStreamingMode(dane.length);
            try (OutputStream o = p.getOutputStream()) { o.write(dane); }
            int kod = p.getResponseCode();
            if (kod != 200) {
                odnotuj(model, kod, czytaj(p.getErrorStream()));
                return kod;
            }
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String linia;
                while ((linia = r.readLine()) != null) {
                    if (przerwane) throw new IOException("przerwane");
                    if (!linia.startsWith("data:")) continue;
                    String nowe = teksty(linia);
                    if (nowe.isEmpty()) continue;
                    tekst.append(nowe);
                    if (kawalek != null) kawalek.nowy(tekst.toString());
                }
            }
            return 200;
        } finally {
            biezace = null;
        }
    }

    /** Skleja pola "text" z jednej porcji odpowiedzi. */
    static String teksty(String json) {
        StringBuilder b = new StringBuilder();
        int i = 0;
        while (true) {
            int j = json.indexOf("\"text\"", i);
            if (j < 0) return b.toString();
            Tekst.Pole p = Tekst.pole(json.substring(j), "text");
            if (p != null) b.append(p.wartosc);
            // przeskakuje całą wartość, żeby słowo "text" w środku odpowiedzi niczego nie popsuło
            int k = json.indexOf('"', json.indexOf(':', j) + 1) + 1;
            while (k < json.length() && json.charAt(k) != '"') k += json.charAt(k) == '\\' ? 2 : 1;
            i = k + 1;
            if (k <= 0 || i >= json.length()) return b.toString();
        }
    }

    private void odnotuj(String model, int kod, String tresc) {
        String opis = Tekst.wartosc(tresc, "message");
        log.pisz("AI " + model + ": błąd " + kod + ": " + (opis.length() > 140 ? opis.substring(0, 140) : opis));
        long ile = kod == 429 ? (tresc.contains("PerDay") ? 3600_000L : 60_000L) : kod == 404 ? 86400_000L : kod >= 500 ? 15_000L : 0;
        if (ile > 0) odpoczywa.put(model, System.currentTimeMillis() + ile);
    }

    static String czytaj(InputStream in) throws IOException {
        if (in == null) return "";
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder b = new StringBuilder();
            char[] c = new char[4096];
            int n;
            while ((n = r.read(c)) > 0) b.append(c, 0, n);
            return b.toString();
        }
    }

    static List<String> lista(String... co) { return new ArrayList<>(Arrays.asList(co)); }
}
