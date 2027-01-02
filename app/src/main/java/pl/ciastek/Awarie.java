package pl.ciastek;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Pisze w dzienniku, dlaczego Android zamknął aplikację. Gdy wywróci się biblioteka, sama aplikacja nie zdąży nic zapisać. */
final class Awarie {
    private static final String[] POWODY = {"nieznany", "sama się zamknęła", "zabita sygnałem", "zabrakło pamięci w urządzeniu", "błąd w aplikacji", "błąd w bibliotece", "przestała odpowiadać", "nie udało się uruchomić",
            "zmiana zgód", "zużywała za dużo", "zamknięta przez użytkownika", "użytkownik zatrzymany", "padło coś, od czego zależy", "inny", "zamrożona"};

    private Awarie() {}

    static synchronized void zapisz(Context c) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            SharedPreferences p = c.getSharedPreferences("awarie", Context.MODE_PRIVATE);
            long ostatnia = p.getLong("ostatnia", 0), nowa = ostatnia;
            List<ApplicationExitInfo> l = ((ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).getHistoricalProcessExitReasons(null, 0, 16);
            for (int i = l.size() - 1; i >= 0; i--) {                // od najstarszej
                ApplicationExitInfo x = l.get(i);
                if (x.getTimestamp() <= ostatnia) continue;
                nowa = Math.max(nowa, x.getTimestamp());
                int r = x.getReason();
                if (r == 1 || r == 8 || r == 10 || r == 11) continue;      // zwykłe zamknięcia
                String n = String.valueOf(x.getProcessName());
                Dziennik.pisz("Zamknięcie z " + new SimpleDateFormat("dd.MM HH:mm:ss", Locale.US).format(new Date(x.getTimestamp())) + (n.endsWith(":lektor") ? " (czytnik lektora)" : "") + ": "
                        + (r >= 0 && r < POWODY.length ? POWODY[r] : "powód " + r) + ", status " + x.getStatus() + ", pamięć " + x.getPss() / 1024 + " MB" + (x.getDescription() == null ? "" : ", " + x.getDescription()));
                if (r == ApplicationExitInfo.REASON_CRASH_NATIVE && Build.VERSION.SDK_INT >= 31) try (InputStream in = x.getTraceInputStream()) {
                    if (in != null) Dziennik.pisz("Ślad: " + slad(bajty(in)));
                }
            }
            p.edit().putLong("ostatnia", nowa).apply();
        } catch (Exception x) {
            Dziennik.pisz("Opis awarii: " + x);
        }
    }

    private static byte[] bajty(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0 && o.size() < 20_000_000; ) o.write(b, 0, n);
        return o.toByteArray();
    }

    // ----- opis awarii od Androida (protobuf, tombstone.proto) -----

    interface Pole { void pole(int nr, long liczba, byte[] d, int od, int po); }

    static void czytaj(byte[] d, int od, int po, Pole p) {
        int[] i = {od};
        while (i[0] < po) {
            long k = liczba(d, i, po);
            int nr = (int) (k >>> 3);
            switch ((int) k & 7) {
                case 0: p.pole(nr, liczba(d, i, po), d, 0, 0); break;
                case 1: i[0] += 8; break;
                case 5: i[0] += 4; break;
                case 2:
                    long n = liczba(d, i, po);
                    if (n < 0 || n > po - i[0]) return;
                    p.pole(nr, n, d, i[0], i[0] + (int) n);
                    i[0] += (int) n;
                    break;
                default: return;
            }
        }
    }

    private static long liczba(byte[] d, int[] i, int po) {
        long w = 0;
        for (int s = 0; i[0] < po && s < 64; s += 7) {
            byte b = d[i[0]++];
            w |= (long) (b & 127) << s;
            if (b >= 0) break;
        }
        return w;
    }

    private static String napis(byte[] d, int od, int po) { return new String(d, od, Math.min(po - od, 300), StandardCharsets.UTF_8).replace('\n', ' '); }

    /** Sygnał, wątek i miejsca w bibliotekach. Zawartości pamięci nie przepisuje. */
    static String slad(byte[] t) {
        long[] tid = {0};
        StringBuilder w = new StringBuilder();
        czytaj(t, 0, t.length, (nr, l, d, od, po) -> {
            if (nr == 6) tid[0] = l;
            if (nr == 10) czytaj(d, od, po, (n, x, e, a, b) -> { if (n == 2 || n == 4) w.append(napis(e, a, b)).append(' '); });
            if (nr == 14) w.append("| ").append(napis(d, od, po)).append(' ');
            if (nr == 15) czytaj(d, od, po, (n, x, e, a, b) -> { if (n == 1) w.append("| ").append(napis(e, a, b)).append(' '); });
        });
        czytaj(t, 0, t.length, (nr, l, d, od, po) -> {
            if (nr != 16) return;
            long[] kto = {0};
            int[] tu = {0, 0};
            czytaj(d, od, po, (n, x, e, a, b) -> {
                if (n == 1) kto[0] = x;
                if (n == 2) { tu[0] = a; tu[1] = b; }
            });
            if (kto[0] != tid[0]) return;
            List<String> ramki = new ArrayList<>();
            czytaj(d, tu[0], tu[1], (n, x, e, a, b) -> {
                if (n == 2) w.append("| wątek ").append(napis(e, a, b));
                if (n != 4 || ramki.size() > 15) return;
                String[] f = {"", "?", ""};
                czytaj(e, a, b, (m, y, g, q, r) -> {
                    if (m == 1) f[0] = Long.toHexString(y);
                    if (m == 4) f[2] = " " + napis(g, q, Math.min(r, q + 110));
                    if (m == 6) f[1] = napis(g, q, r).replaceAll(".*/", "");
                });
                ramki.add(f[1] + "+" + f[0] + f[2]);
            });
            w.append(" | ").append(String.join(" < ", ramki));
        });
        return w.toString();
    }
}
