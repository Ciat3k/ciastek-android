package pl.ciastek;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/** Nieobowiązkowe: czyta powiadomienia na głos, tylko na prośbę albo w trybie jazdy. Niczego nie zapisuje ani nie wysyła. */
public final class Powiadomienia extends NotificationListenerService {
    interface Nowe { void wiadomosc(String t); }

    static volatile Powiadomienia ja;
    /** Ustawione tylko w trybie jazdy. */
    static volatile Nowe nowe;
    private String ostatnie = "";

    @Override public void onListenerConnected() { ja = this; }
    @Override public void onListenerDisconnected() { ja = null; }

    @Override public void onNotificationPosted(StatusBarNotification s) {
        Nowe n = nowe;
        if (n == null || s == null || !Notification.CATEGORY_MESSAGE.equals(s.getNotification().category)) return;
        String t = opis(s);
        if (t.isEmpty() || t.equals(ostatnie)) return;
        ostatnie = t;
        n.wiadomosc(t);
    }

    List<String> lista() {
        List<String> l = new ArrayList<>();
        StatusBarNotification[] w = getActiveNotifications();
        if (w == null) return l;
        for (StatusBarNotification s : w) {
            if (s.isOngoing() || s.getPackageName().equals(getPackageName()) || (s.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            String t = opis(s);
            if (!t.isEmpty() && !l.contains(t)) l.add(t);
        }
        return l;
    }

    private String opis(StatusBarNotification s) {
        Bundle b = s.getNotification().extras;
        CharSequence tytul = b.getCharSequence(Notification.EXTRA_TITLE), tekst = b.getCharSequence(Notification.EXTRA_TEXT);
        if (tytul == null && tekst == null) return "";
        String app = s.getPackageName();
        try {
            app = getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(app, 0)).toString();
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { /* zostaje nazwa pakietu */ }
        return bezKodow(app + ", " + (tytul == null ? "" : tytul) + ": " + (tekst == null ? "" : tekst));
    }

    /** Kodów z banku czy logowania nie czyta na głos. */
    static String bezKodow(String t) {
        t = t.replaceAll("\\s+", " ").trim();
        if (t.toLowerCase(Tekst.PL).matches(".*(kod|hasł|code|pin\\b|autoryz|verif|weryfik|otp|logowan).*")) t = t.replaceAll("\\b[\\d -]{4,}\\b", " (kod ukryty) ");
        return t.length() > 300 ? t.substring(0, 300) + "…" : t;
    }
}
