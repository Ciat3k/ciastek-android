package pl.ciastek;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Przypomnienia o godzinie i o miejscu. Zwykłe powiadomienie, zawsze z tą samą jedną krótką wibracją. */
public final class Przypomnienia extends BroadcastReceiver {
    private static final String CZAS = "pl.ciastek.CZAS", KUPIONE = "pl.ciastek.KUPIONE", ZNOWU = "pl.ciastek.ZNOWU";
    private static final String KANAL = "przypomnienia";

    @Override public void onReceive(Context c, Intent i) {
        String co = i.getAction() == null ? "" : i.getAction();
        Ustawienia u = new Ustawienia(c);
        if (co.equals(Intent.ACTION_BOOT_COMPLETED) || co.equals(Intent.ACTION_MY_PACKAGE_REPLACED)) {
            zaplanujWszystkie(c, u);
            return;
        }
        long id = i.getLongExtra("id", -1);
        Miejsca.Wpis w = null;
        for (Miejsca.Wpis x : lista(u)) if (x.id == id) w = x;
        if (w == null) return;
        if (co.equals(CZAS)) pokaz(c, u, w);
        else {
            c.getSystemService(NotificationManager.class).cancel(numer(id));
            if (co.equals(KUPIONE)) {
                usun(c, u, id);
                return;
            }
            w.stan = "czeka";                                        // miejsce: dopiero przy następnej wizycie, czas: za 10 minut
            w.kiedy = System.currentTimeMillis() + (w.miejsce() ? 3_600_000 : 600_000);
            zmien(u, w);
            if (!w.miejsce()) zaplanuj(c, w);
        }
    }

    private static int numer(long id) { return 1000 + (int) (id % 1_000_000); }

    static synchronized List<Miejsca.Wpis> lista(Ustawienia u) { return Miejsca.wpisy(u.lista("przypomnienia")); }

    /** Przypomnienia o miejscach, które jeszcze czekają. Tylko dla nich używana jest lokalizacja. */
    static List<Miejsca.Wpis> miejsca(Ustawienia u) {
        List<Miejsca.Wpis> l = new ArrayList<>();
        for (Miejsca.Wpis w : lista(u)) if (w.miejsce() && w.czeka()) l.add(w);
        return l;
    }

    private static synchronized void zmien(Ustawienia u, Miejsca.Wpis w) {
        List<String> l = new ArrayList<>();
        for (Miejsca.Wpis x : lista(u)) l.add(x.id == w.id ? w.linia() : x.linia());
        u.zapisz("przypomnienia", l);
    }

    static synchronized void dodaj(Context c, Ustawienia u, Miejsca.Wpis w) {
        long max = 0;
        for (Miejsca.Wpis x : lista(u)) max = Math.max(max, x.id);
        w.id = Math.max(max + 1, System.currentTimeMillis() / 1000);
        u.dopisz("przypomnienia", w.linia(), 200);
        if (!w.miejsce()) zaplanuj(c, w);
    }

    static synchronized void usun(Context c, Ustawienia u, long id) {
        List<String> l = new ArrayList<>();
        for (Miejsca.Wpis x : lista(u)) {
            if (x.id != id) l.add(x.linia());
            else {
                c.getSystemService(AlarmManager.class).cancel(akcja(c, CZAS, id));
                c.getSystemService(NotificationManager.class).cancel(numer(id));
            }
        }
        u.zapisz("przypomnienia", l);
    }

    private static PendingIntent akcja(Context c, String co, long id) {
        return PendingIntent.getBroadcast(c, numer(id), new Intent(c, Przypomnienia.class).setAction(co).putExtra("id", id),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void zaplanuj(Context c, Miejsca.Wpis w) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent p = akcja(c, CZAS, w.id);
        try {
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, w.kiedy, p);
                return;
            }
        } catch (SecurityException e) {
            Dziennik.pisz("Dokładny budzik niedozwolony: " + e.getMessage());
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, w.kiedy, p);           // może się spóźnić o parę minut
    }

    /** Po włączeniu telefonu albo aktualizacji system zapomina budziki. */
    static void zaplanujWszystkie(Context c, Ustawienia u) {
        for (Miejsca.Wpis w : lista(u)) if (!w.miejsce() && w.czeka()) zaplanuj(c, w);
    }

    static void pokaz(Context c, Ustawienia u, Miejsca.Wpis w) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel k = new NotificationChannel(KANAL, "Przypomnienia", NotificationManager.IMPORTANCE_HIGH);
        k.enableVibration(true);
        k.setVibrationPattern(new long[]{0, 180});
        nm.createNotificationChannel(k);
        w.stan = "bylo";
        zmien(u, w);
        PendingIntent otworz = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(c, KANAL).setSmallIcon(R.drawable.ic_powiadomienie)
                .setContentTitle(w.miejsce() ? "Jesteś przy: " + w.nazwa : "Przypomnienie").setContentText(w.tresc)
                .setStyle(new Notification.BigTextStyle().bigText(w.tresc)).setContentIntent(otworz).setCategory(Notification.CATEGORY_REMINDER)
                .addAction(new Notification.Action.Builder(null, w.miejsce() ? "Kupione" : "Gotowe", akcja(c, KUPIONE, w.id)).build())
                .addAction(new Notification.Action.Builder(null, w.miejsce() ? "Następnym razem" : "Za 10 minut", akcja(c, ZNOWU, w.id)).build());
        if (w.miejsce() && miejsca(u).isEmpty() && u.p.getBoolean("gps_bylo_wylaczone", false)) {
            b.addAction(new Notification.Action.Builder(null, "Wyłącz lokalizację", PendingIntent.getActivity(c, 1,
                    new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS), PendingIntent.FLAG_IMMUTABLE)).build());
            u.ustaw("gps_bylo_wylaczone", false);
        }
        nm.notify(numer(w.id), b.build());
        Dziennik.pisz("Przypomnienie: " + w.nazwa);
    }

    static long milis(LocalDateTime d) { return d.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }

    static String opis(Miejsca.Wpis w) {
        return (w.miejsce() ? w.nazwa : Kiedy.opis(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(w.kiedy), ZoneId.systemDefault()), LocalDateTime.now()))
                + ": " + w.tresc;
    }
}
