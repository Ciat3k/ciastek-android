package pl.ciastek;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Nowe wersje z GitHuba. Pobiera dopiero po "tak", a instalację i tak potwierdza się w oknie Androida. */
public final class Aktualizacja extends BroadcastReceiver {
    private static final String REPO = "https://api.github.com/repos/Ciat3k/ciastek-android/releases/latest";
    private static final String WYNIK = "pl.ciastek.INSTALACJA";
    private static volatile boolean pracuje;

    /** Numer wersji, "" gdy jest najnowsza, null gdy nie da się sprawdzić. */
    static String nowa(Context c, Ustawienia u) {
        try {
            HttpURLConnection p = (HttpURLConnection) new URL(REPO).openConnection();
            p.setConnectTimeout(10000);
            p.setReadTimeout(15000);
            p.setRequestProperty("User-Agent", "Ciastek");
            if (p.getResponseCode() != 200) return null;
            String o;
            try (InputStream in = p.getInputStream()) {
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                byte[] t = new byte[16384];
                for (int n; (n = in.read(t)) > 0 && b.size() < 1_000_000; ) b.write(t, 0, n);
                o = b.toString("UTF-8");
            }
            Matcher m = Pattern.compile("\"tag_name\"\\s*:\\s*\"v1\\.0\\.(\\d+)\"").matcher(o);
            if (!m.find()) return null;
            u.ustaw("wersja_nowa", Integer.parseInt(m.group(1)));
            return Integer.parseInt(m.group(1)) > moja(c) ? "1.0." + m.group(1) : "";
        } catch (IOException | RuntimeException e) {
            Dziennik.pisz("Aktualizacja: " + e);
            return null;
        }
    }

    private static int moja(Context c) {
        Matcher m = Pattern.compile("\\.(\\d+)$").matcher(MainActivity.wersja(c));
        return m.find() ? Integer.parseInt(m.group(1)) : Integer.MAX_VALUE;
    }

    /** Raz dziennie. */
    static void sprawdzCzasem(Context c, Ustawienia u, Consumer<String> jest) {
        long t = System.currentTimeMillis();
        if (pracuje || !u.p.getBoolean("aktualizacje", true) || t < u.p.getLong("aktualizacja_od", 0)) return;
        pracuje = true;
        u.p.edit().putLong("aktualizacja_od", t + 3_600_000).apply();
        new Thread(() -> {
            try {
                String n = nowa(c, u);
                if (n == null) return;
                u.p.edit().putLong("aktualizacja_od", t + 86_400_000).apply();
                if (!n.isEmpty()) jest.accept(n);
            } finally {
                pracuje = false;
            }
        }, "aktualizacja").start();
    }

    static String zainstaluj(Context c, Ustawienia u) {
        if (!c.getPackageManager().canRequestPackageInstalls()) {
            c.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + c.getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return "Pozwól mi najpierw instalować aplikacje, właśnie otwieram to ustawienie. Potem powiedz: zaktualizuj się";
        }
        if (pracuje) return "Już pobieram";
        pracuje = true;
        String plik = Akcje.maEkran(c) ? "Ciastek-z-patrzeniem.apk" : "Ciastek.apk";
        new Thread(() -> {
            try {
                pobierz(c, "https://github.com/Ciat3k/ciastek-android/releases/download/v1.0." + u.p.getInt("wersja_nowa", 0) + "/" + plik);
            } catch (IOException | RuntimeException e) {
                Dziennik.pisz("Aktualizacja: " + e);
                powiadom(c, "Nie udało się pobrać nowej wersji. Spróbuj później", null);
            } finally {
                pracuje = false;
            }
        }, "aktualizacja").start();
        return "Pobieram. Za chwilę Android zapyta o instalację";
    }

    private static void pobierz(Context c, String adres) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams par = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        par.setAppPackageName(c.getPackageName());                   // obcej aplikacji pod innym podpisem Android i tak nie przyjmie
        int id = pi.createSession(par);
        try (PackageInstaller.Session s = pi.openSession(id)) {
            HttpURLConnection p = (HttpURLConnection) new URL(adres).openConnection();
            p.setConnectTimeout(15000);
            p.setReadTimeout(60000);
            if (p.getResponseCode() != 200) throw new IOException("kod " + p.getResponseCode());
            long ile = p.getContentLengthLong(), mam = 0;
            try (InputStream in = p.getInputStream(); OutputStream o = s.openWrite("ciastek", 0, ile)) {
                byte[] b = new byte[65536];
                for (int n; (n = in.read(b)) > 0; mam += n) o.write(b, 0, n);
                s.fsync(o);
            }
            if (ile > 0 && mam != ile) throw new IOException("plik urwany");
            s.commit(PendingIntent.getBroadcast(c, 9, new Intent(c, Aktualizacja.class).setAction(WYNIK),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)).getIntentSender());
        } catch (IOException | RuntimeException e) {
            pi.abandonSession(id);
            throw e;
        }
    }

    @Override public void onReceive(Context c, Intent i) {
        Dziennik.otworz(c);
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            powiadom(c, "Zaktualizowany. Dotknij, żeby mnie włączyć", new Intent(c, MainActivity.class));
            return;
        }
        if (!WYNIK.equals(i.getAction())) return;
        int stan = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -99);
        if (stan == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent okno = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (okno == null) return;
            okno.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                c.startActivity(okno);
            } catch (RuntimeException e) {
                powiadom(c, "Dotknij, żeby zainstalować nową wersję", okno);
            }
        } else if (stan != PackageInstaller.STATUS_SUCCESS && stan != PackageInstaller.STATUS_FAILURE_ABORTED) {
            Dziennik.pisz("Instalacja: " + stan + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            powiadom(c, "Instalacja się nie udała", null);
        }
    }

    private static void powiadom(Context c, String t, Intent co) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("aktualizacje", "Aktualizacje", NotificationManager.IMPORTANCE_DEFAULT));
        Notification.Builder b = new Notification.Builder(c, "aktualizacje").setSmallIcon(R.drawable.ic_powiadomienie).setContentTitle("Ciastek").setContentText(t).setAutoCancel(true);
        if (co != null) b.setContentIntent(PendingIntent.getActivity(c, 10, co, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        nm.notify(3, b.build());
    }
}
