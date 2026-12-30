package pl.ciastek;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;

import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.SpeakerModel;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Mikrofon i rozpoznawanie mowy na telefonie (Vosk). Działa we własnym wątku. */
final class Sluch {
    interface Sluchacz {
        /** tekst jest pusty, gdy słychać było mowę, ale mały model nic nie zrozumiał. */
        void zdanie(String tekst, byte[] wav, boolean szeptem);
        /** Sterowanie w trakcie czytania na głos, np. "pauza". true = zrozumiał. */
        boolean steruj(String tekst);
        void stop(String czym);
        /** Czy Ciastek teraz mówi (wtedy słyszy też sam siebie). */
        boolean mowi();
        /** Czy Ciastek jest zajęty i czekamy tylko na "stop". */
        boolean zajety();
        void stan(String opis);
    }

    static final int HZ = 16000, PROBKA = 1600;
    private static final String NAZWA = "vosk-model-small-pl-0.22", GLOSY = "vosk-model-spk-0.4";
    private final Context c;
    private final Sluchacz s;
    private final Ustawienia u;
    private volatile boolean dziala, ma;
    /** Po dotknięciu wyłapuje też szept, którego mały model nie słyszy. */
    volatile boolean uwaznie;
    private Thread watek;
    private volatile Model model;
    private SpeakerModel glosy;
    /** Osobny, bo pobieranie trwa długo, a główny wątek nie może na nie czekać. */
    private final Object zamek = new Object();

    Sluch(Context c, Ustawienia u, Sluchacz s) {
        this.c = c;
        this.u = u;
        this.s = s;
    }

    static boolean pobrany(Context c) { return jest(c, NAZWA); }
    private static boolean jest(Context c, String nazwa) { return new File(new File(c.getFilesDir(), nazwa), "gotowe").exists(); }

    /** Wczytuje model do rozpoznawania osób, a za pierwszym razem go pobiera (około 13 MB). Zwraca opis błędu albo "". */
    String przygotujGlosy() {
        synchronized (zamek) {
            return wczytajGlosy();
        }
    }

    private String wczytajGlosy() {
        if (glosy != null) return "";
        try {
            if (!jest(c, GLOSY)) pobierz(GLOSY, "model głosu");
            glosy = new SpeakerModel(new File(c.getFilesDir(), GLOSY).getAbsolutePath());
            s.stan("");
            Dziennik.pisz("Model głosu gotowy");
            return "";
        } catch (Exception | UnsatisfiedLinkError e) {
            Dziennik.pisz("Model głosu: " + e);
            s.stan("");
            return "Nie udało się wczytać modelu głosu. " + e.getMessage();
        }
    }

    /** Odcisk głosu z nagrania albo null, gdy mowy było za mało. */
    double[] odcisk(byte[] wav) {
        synchronized (zamek) {
            return policz(wav);
        }
    }

    private double[] policz(byte[] wav) {
        if (model == null || !przygotujGlosy().isEmpty()) return null;
        java.util.List<String> l = new java.util.ArrayList<>();
        try (Recognizer r = new Recognizer(model, HZ, glosy)) {
            for (int i = 44; i < wav.length; i += 6400) {
                byte[] p = java.util.Arrays.copyOfRange(wav, i, Math.min(wav.length, i + 6400));
                if (r.acceptWaveForm(p, p.length)) l.add(r.getResult());
            }
            l.add(r.getFinalResult());
            return Odcisk.z(l);
        } catch (IOException | RuntimeException e) {
            Dziennik.pisz("Odcisk głosu: " + e);
            return null;
        }
    }

    /** Włącza albo wyłącza mikrofon. */
    synchronized void sluchaj(boolean tak) {
        ma = tak;
        if (tak && !dziala) {
            dziala = true;
            watek = new Thread(this::pracuj, "sluch");
            watek.start();
        }
        notifyAll();
    }

    synchronized void zamknij() {
        dziala = false;
        ma = false;
        notifyAll();
    }

    private void pracuj() {
        try {
            if (!pobrany(c)) pobierz(NAZWA, "model mowy");
            LibVosk.setLogLevel(LogLevel.WARNINGS);
            if (model == null) model = new Model(new File(c.getFilesDir(), NAZWA).getAbsolutePath());
            Dziennik.pisz("Model mowy gotowy");
            s.stan("");
            while (dziala) {
                synchronized (this) {
                    while (dziala && !ma) wait();
                }
                if (dziala) nagrywaj();
            }
        } catch (InterruptedException ignored) {
            // koniec pracy
        } catch (Exception | UnsatisfiedLinkError e) {
            Dziennik.pisz("Słuch: " + e);
            s.stan("Nie mogę słuchać: " + e.getMessage());
        } finally {
            dziala = false;
            synchronized (zamek) {
                if (model != null) model.close();
                if (glosy != null) glosy.close();
                model = null;
                glosy = null;
            }
        }
    }

    @SuppressLint("MissingPermission")
    private void nagrywaj() throws IOException, InterruptedException {
        int bufor = Math.max(AudioRecord.getMinBufferSize(HZ, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), HZ);
        AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, HZ, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, bufor);
        if (r.getState() != AudioRecord.STATE_INITIALIZED) {
            r.release();
            s.stan("Mikrofon jest zajęty albo nie mam zgody");
            Thread.sleep(3000);
            return;
        }
        AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        try (Recognizer pelny = new Recognizer(model, HZ);
             Recognizer tylkoStop = new Recognizer(model, HZ,
                     "[\"ciastek\", \"ciastku\", \"stop\", \"przestań\", \"cicho\", \"wystarczy\", \"stój\", "
                             + "\"pauza\", \"powtórz\", \"szybciej\", \"wolniej\", \"[unk]\"]")) {
            Zdanie zdanie = new Zdanie(new UchoVosk(pelny));
            ArrayDeque<short[]> nagranie = new ArrayDeque<>();
            Szept szept = new Szept();
            boolean bylZajety = false;
            r.startRecording();
            while (dziala && ma) {
                short[] p = new short[PROBKA];
                int n = r.read(p, 0, PROBKA);
                if (n <= 0) {
                    Thread.sleep(50);
                    continue;
                }
                if (am.getMode() != AudioManager.MODE_NORMAL) {      // trwa rozmowa telefoniczna, więc nie słucha
                    nagranie.clear();
                    zdanie.odNowa();
                    continue;
                }
                if (s.zajety()) {
                    bylZajety = true;
                    boolean koniec = tylkoStop.acceptWaveForm(p, n);
                    String t = koniec ? Tekst.wartosc(tylkoStop.getResult(), "text")
                            : Tekst.wartosc(tylkoStop.getPartialResult(), "partial");
                    if (Tekst.stop(t, s.mowi())) {
                        tylkoStop.reset();
                        s.stop("głos: " + t);
                    } else if (!t.isEmpty() && s.steruj(t)) tylkoStop.reset();
                    continue;
                }
                if (bylZajety) {                                     // wyrzuca to, co słyszał, gdy sam mówił
                    bylZajety = false;
                    nagranie.clear();
                    zdanie.odNowa();
                    szept.odNowa();
                    tylkoStop.reset();
                }
                nagranie.add(p);
                while (nagranie.size() > 250) nagranie.poll();       // najwyżej 25 sekund
                zdanie.cisza = u.cisza() / 10.0;
                String t = zdanie.dodaj(p, n, .1);
                if (uwaznie && szept.dodaj(p, n, .1, zdanie.cisza) && (t == null || t.isEmpty()) && nagranie.size() > 5) {
                    boolean cicho = Szept.szeptem(nagranie);
                    if (cicho || (t != null && t.isEmpty())) {       // zwykłą mowę, którą model rozumie, kończy on sam
                        byte[] wav = wav(nagranie, cicho ? 40 : 8);
                        nagranie.clear();
                        zdanie.odNowa();
                        s.zdanie("", wav, cicho);
                        continue;
                    }
                }
                if (t == null) continue;
                if (t.isEmpty()) {
                    if (uwaznie && szept.trwa()) continue;
                    while (nagranie.size() > 15) nagranie.poll();      // model reaguje z opóźnieniem, a początek zdania jest ważny
                    continue;
                }
                boolean cicho = Szept.szeptem(nagranie);
                byte[] wav = wav(nagranie, cicho ? 40 : 8);
                nagranie.clear();
                szept.odNowa();
                s.zdanie(t, wav, cicho);
            }
        } finally {
            try { r.stop(); } catch (IllegalStateException ignored) { /* nie zdążył ruszyć */ }
            r.release();
        }
    }

    private static final class UchoVosk implements Zdanie.Ucho {
        private final Recognizer r;
        UchoVosk(Recognizer r) { this.r = r; }
        @Override public boolean przyjmij(short[] p, int n) { return r.acceptWaveForm(p, n); }
        @Override public String calosc() { return Tekst.wartosc(r.getResult(), "text"); }
        @Override public String czesc() { return Tekst.wartosc(r.getPartialResult(), "partial"); }
        @Override public String koniec() { return Tekst.wartosc(r.getFinalResult(), "text"); }
        @Override public void odNowa() { r.reset(); }
    }

    private static byte[] wav(ArrayDeque<short[]> probki, int najwyzej) {
        int bajty = probki.size() * PROBKA * 2;
        ByteArrayOutputStream b = new ByteArrayOutputStream(bajty + 44);
        napis(b, "RIFF"); liczba(b, 36 + bajty, 4); napis(b, "WAVEfmt "); liczba(b, 16, 4); liczba(b, 1, 2); liczba(b, 1, 2);
        liczba(b, HZ, 4); liczba(b, HZ * 2, 4); liczba(b, 2, 2); liczba(b, 16, 2); napis(b, "data"); liczba(b, bajty, 4);
        // Ciche nagranie podgłaśnia, szept dużo mocniej
        int szczyt = 1;
        for (short[] p : probki) for (short x : p) szczyt = Math.max(szczyt, Math.abs(x));
        float razy = Math.max(1, Math.min(najwyzej, 24000f / szczyt));
        for (short[] p : probki) for (short x : p) liczba(b, Math.round(x * razy), 2);
        return b.toByteArray();
    }

    private static void napis(ByteArrayOutputStream b, String s) { for (char z : s.toCharArray()) b.write(z); }
    private static void liczba(ByteArrayOutputStream b, int v, int ile) { for (int i = 0; i < ile; i++) b.write(v >> (8 * i)); }

    /** Pobiera model (mowy: około 50 MB). Tylko przy pierwszym uruchomieniu. */
    private void pobierz(String nazwa, String opis) throws IOException {
        File cel = new File(c.getFilesDir(), nazwa);
        usun(cel);
        s.stan("Pobieram " + opis + "...");
        HttpURLConnection p = (HttpURLConnection) new URL("https://alphacephei.com/vosk/models/" + nazwa + ".zip").openConnection();
        p.setConnectTimeout(15000);
        p.setReadTimeout(30000);
        long razem = p.getContentLengthLong(), mam = 0;
        int ostatni = -1;
        String baza = c.getFilesDir().getCanonicalPath() + File.separator;
        try (InputStream in = new BufferedInputStream(p.getInputStream()); ZipInputStream z = new ZipInputStream(in)) {
            byte[] b = new byte[65536];
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File f = new File(c.getFilesDir(), e.getName());
                if (!f.getCanonicalPath().startsWith(baza)) throw new IOException("Zły plik w archiwum");
                if (e.isDirectory()) {
                    f.mkdirs();
                    continue;
                }
                File rodzic = f.getParentFile();
                if (rodzic != null) rodzic.mkdirs();
                try (OutputStream o = new FileOutputStream(f)) {
                    for (int n; (n = z.read(b)) > 0; ) o.write(b, 0, n);
                }
                mam += Math.max(0, e.getCompressedSize());
                int procent = razem > 0 ? (int) Math.min(99, mam * 100 / razem) : 0;
                if (procent != ostatni) s.stan("Pobieram " + opis + ": " + (ostatni = procent) + "%");
            }
        }
        if (!new File(cel, "gotowe").createNewFile()) throw new IOException("Nie mogę zapisać modelu");
    }

    private static void usun(File f) {
        File[] w = f.listFiles();
        if (w != null) for (File x : w) usun(x);
        f.delete();
    }
}
