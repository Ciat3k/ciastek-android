package pl.ciastek;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/** Polski głos lektora (Piper), który działa w telefonie bez internetu. Model pobiera się raz, około 67 MB. */
final class GlosLektora {
    static final List<String> NAZWY = Arrays.asList("darkman", "mc_speech", "jarvis_wg_glos", "meski_wg_glos", "gosia", "justyna_wg_glos", "zenski_wg_glos");
    static final List<String> LICZBY = Arrays.asList("jeden", "dwa", "trzy", "cztery", "pięć", "sześć", "siedem");
    private static final List<String> SUMY = Arrays.asList(
            "444727aa46eb6db645a2bc88fe73868e4bd7596b7f56ca39fad5ef53c41210d4", "6252744660fb9d2e4c93589b88d8d738df5003b0c651e52ed1202539aed77649",
            "845e1f7a0aada0797085ed68364b220dbb35768b30d85412486d2895008d2eb1", "52e092f458470d109ccc1420fb615ed8354a67c0a4b38c9d800a4b97296673d7",
            "75bd34dcbdc4dd98d763954756b4b34b4208100497c836381542e4d73dcefa9c", "ac8d115c6295831b1315927234302b2689b767231648f85a53a027024373ec4a",
            "0d4312baf0733874eb579dc7d46c33bc94446b5d23c22b67a40dd98e89b22978");

    static String wybrany(Ustawienia u) { return u.p.getString("lektor_ladny", "meski_wg_glos"); }
    static void wybierz(Ustawienia u, String nazwa) { u.ustaw("lektor_ladny", nazwa); }

    private static File folder(Context c, String nazwa) { return new File(c.getFilesDir(), "lektor/" + nazwa); }
    static boolean jest(Context c, String nazwa) { return new File(folder(c, nazwa), "gotowe").exists(); }

    static boolean wifi(Context c) {
        ConnectivityManager m = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities s = m.getNetworkCapabilities(m.getActiveNetwork());
        return s != null && s.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
    }

    /** Pobiera głos i sprawdza, czy to dokładnie ten plik, który był testowany. */
    static synchronized void pobierz(Context c, String nazwa, Consumer<String> powiedz) throws Exception {
        if (jest(c, nazwa)) return;
        Dziennik.pisz("Pobieram głos lektora " + nazwa);
        if (powiedz != null) powiedz.accept("Pobieram ten głos, to 67 megabajtów. Zaraz go usłyszysz");
        File cel = folder(c, nazwa);
        usun(cel);
        if (!cel.mkdirs()) throw new IOException("Nie mogę zapisać głosu");
        HttpURLConnection p = (HttpURLConnection) new URL("https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pl_PL-" + nazwa + "-medium.tar.bz2").openConnection();
        p.setConnectTimeout(15000);
        p.setReadTimeout(30000);
        MessageDigest suma = MessageDigest.getInstance("SHA-256");
        byte[] b = new byte[65536];
        boolean dobrze = false;
        try (DigestInputStream in = new DigestInputStream(new BufferedInputStream(p.getInputStream(), 65536), suma)) {
            TarArchiveInputStream t = new TarArchiveInputStream(new BZip2CompressorInputStream(in));
            String baza = cel.getCanonicalPath() + File.separator;
            for (TarArchiveEntry e; (e = t.getNextEntry()) != null; ) {
                String n = e.getName().replaceFirst("^(\\./)?[^/]+/", "");
                if (!e.isFile() || n.endsWith("_dict") && !n.endsWith("/pl_dict")) continue;       // słowniki innych języków niepotrzebne
                if (n.endsWith(".onnx")) n = "model.onnx";
                File f = new File(cel, n);
                if (!f.getCanonicalPath().startsWith(baza)) throw new IOException("Zły plik w archiwum");
                File rodzic = f.getParentFile();
                if (rodzic != null) rodzic.mkdirs();
                try (OutputStream o = new FileOutputStream(f)) {
                    for (int ile; (ile = t.read(b)) > 0; ) o.write(b, 0, ile);
                }
            }
            while (in.read(b) > 0) { }                               // reszta pliku też wchodzi do sumy
            StringBuilder s = new StringBuilder();
            for (byte x : suma.digest()) s.append(String.format("%02x", x));
            if (!s.toString().equals(SUMY.get(NAZWY.indexOf(nazwa)))) throw new IOException("Pobrany głos ma złą sumę kontrolną");
            dobrze = new File(cel, "gotowe").createNewFile();
        } finally {
            p.disconnect();
            if (!dobrze) usun(cel);
        }
        Dziennik.pisz("Głos lektora pobrany");
    }

    private static void usun(File f) {
        File[] w = f.listFiles();
        if (w != null) for (File x : w) usun(x);
        f.delete();
    }

    // ----- mówienie -----

    static volatile boolean uczucia = true;

    private final OfflineTts silnik;
    private final AudioTrack glosnik;
    private final Runnable poKwestii;
    private final ExecutorService robi = Executors.newSingleThreadExecutor(), gra = Executors.newSingleThreadExecutor();    // następną przygotowuje, gdy poprzednia jeszcze gra
    private volatile boolean dziala = true;
    private int ile;
    private long razem;

    GlosLektora(Context c, String nazwa, AudioAttributes a, Runnable poKwestii) {
        this.poKwestii = poKwestii;
        File f = folder(c, nazwa);
        OfflineTtsConfig k = new OfflineTtsConfig();
        k.getModel().getVits().setModel(new File(f, "model.onnx").getPath());
        k.getModel().getVits().setTokens(new File(f, "tokens.txt").getPath());
        k.getModel().getVits().setDataDir(new File(f, "espeak-ng-data").getPath());
        k.getModel().setNumThreads(3);
        silnik = new OfflineTts(null, k);
        int hz = silnik.sampleRate();
        int bufor = Math.max(AudioTrack.getMinBufferSize(hz, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), hz / 5);
        glosnik = new AudioTrack.Builder().setAudioAttributes(a).setBufferSizeInBytes(bufor).setTransferMode(AudioTrack.MODE_STREAM)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).build();
        robi.execute(() -> silnik.generate("Tak.", 0, 1f));          // pierwsze zdanie zawsze trwa najdłużej
    }

    /** Zostawia tylko polskie litery, cyfry i zwykłe znaki. Silnik głosu potrafi się wywrócić na obcej literze, np. na "ậ" na końcu słowa. */
    static String bezpieczny(String t) {
        t = Slownik.bezObcych(t);
        StringBuilder o = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char z = t.charAt(i);
            if (z > 127 && "ąćęłńóśźżĄĆĘŁŃÓŚŹŻ…".indexOf(z) < 0) {
                z = z == '’' ? '\'' : z == '–' || z == '—' ? '-' : java.text.Normalizer.normalize(String.valueOf(z), java.text.Normalizer.Form.NFD).charAt(0);
                if (z > 127) z = ' ';
            }
            o.append(z >= 'a' && z <= 'z' || z >= 'A' && z <= 'Z' || z >= '0' && z <= '9' || z > 127 || " .,;:?!'%-".indexOf(z) >= 0 ? z : ' ');
        }
        return o.toString().replaceAll("\\s+", " ").trim();
    }

    /** Ustawia kwestię w kolejce. Po każdej, także nieudanej, woła poKwestii. Zdania gra od razu, gdy są gotowe. */
    void mow(String t, float tempo) {
        t = bezpieczny(t);
        if (!t.matches("(?s).*[\\p{L}\\d].*")) {
            poKwestii.run();
            return;
        }
        List<Uczucia.Kawalek> l = uczucia ? Uczucia.podziel(t) : java.util.Collections.singletonList(new Uczucia.Kawalek(t.replace("…", "."), "", 0));
        if (l.isEmpty()) {
            poKwestii.run();
            return;
        }
        for (int i = 0; i < l.size(); i++) {
            Uczucia.Kawalek k = l.get(i);
            boolean ostatni = i == l.size() - 1;
            try {
                robi.execute(() -> przygotuj(k, tempo, ostatni));
            } catch (RejectedExecutionException x) {
                poKwestii.run();
                return;
            }
        }
    }

    private void przygotuj(Uczucia.Kawalek k, float tempo, boolean ostatni) {
        short[] d = new short[0];
        try {
            if (dziala) {
                long start = android.os.SystemClock.elapsedRealtime();
                GeneratedAudio w = silnik.generate(k.tekst.matches(".*[.?!…]") ? k.tekst : k.tekst + ".", 0, Uczucia.tempo(k, tempo));
                d = Uczucia.zagraj(w.getSamples(), w.getSampleRate(), k, ostatni);
                ile++;
                razem += android.os.SystemClock.elapsedRealtime() - start;
            }
        } catch (RuntimeException x) {
            Dziennik.pisz("Lektor, głos: " + x);
        }
        short[] gotowe = d;
        try {
            gra.execute(() -> zagraj(gotowe, ostatni));
        } catch (RejectedExecutionException x) {
            if (ostatni) poKwestii.run();
        }
    }

    private int zapisane;

    private void zagraj(short[] d, boolean ostatni) {
        try {
            if (dziala && d.length > 0) {
                if (glosnik.getPlayState() != AudioTrack.PLAYSTATE_PLAYING) {
                    zapisane = 0;
                    glosnik.play();
                }
                for (int i = 0; i < d.length && dziala; ) {
                    int n = glosnik.write(d, i, Math.min(2048, d.length - i));
                    if (n <= 0) break;
                    i += n;
                    zapisane += n;
                }
            }
            if (ostatni && dziala && glosnik.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                glosnik.stop();                                      // dogrywa to, co już dostał
                long koniec = android.os.SystemClock.elapsedRealtime() + 600;
                while (dziala && glosnik.getPlaybackHeadPosition() < zapisane && glosnik.getPlaybackHeadPosition() != 0 && android.os.SystemClock.elapsedRealtime() < koniec) android.os.SystemClock.sleep(15);
            }
        } catch (IllegalStateException x) {
            Dziennik.pisz("Lektor, odtwarzanie: " + x);
        }
        if (ostatni) poKwestii.run();
    }

    void zamknij() {
        if (!dziala) return;
        dziala = false;
        robi.execute(() -> Dziennik.pisz("Lektor, przygotowanie głosu średnio " + razem / Math.max(1, ile) + " ms"));
        robi.execute(silnik::free);                                  // po zdaniu, które właśnie powstaje
        robi.shutdown();
        try {
            glosnik.pause();
            glosnik.flush();
        } catch (IllegalStateException ignored) { }
        gra.execute(glosnik::release);
        gra.shutdown();
    }
}
