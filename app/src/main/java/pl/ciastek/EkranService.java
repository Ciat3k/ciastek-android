package pl.ciastek;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Opcjonalna usługa ułatwień dostępu: widzi ekran i klika, ale tylko wtedy, gdy o to poprosisz.
 * Nie zapisuje zdarzeń i nie czyta pól z hasłami.
 */
public final class EkranService extends AccessibilityService {
    static volatile EkranService ja;

    static final class Element {
        final String nazwa;
        final Rect gdzie;
        final AccessibilityNodeInfo wezel;
        Element(String nazwa, Rect gdzie, AccessibilityNodeInfo wezel) {
            this.nazwa = nazwa;
            this.gdzie = gdzie;
            this.wezel = wezel;
        }
    }

    @Override protected void onServiceConnected() { ja = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { /* niczego nie śledzi */ }
    @Override public void onInterrupt() { }
    @Override public void onDestroy() {
        ja = null;
        super.onDestroy();
    }

    List<Element> elementy() {
        List<Element> l = new ArrayList<>();
        AccessibilityNodeInfo korzen = getRootInActiveWindow();
        if (korzen != null) zbieraj(korzen, l, 0);
        return l;
    }

    private void zbieraj(AccessibilityNodeInfo w, List<Element> l, int glebokosc) {
        if (w == null || glebokosc > 40 || l.size() > 600 || !w.isVisibleToUser()) return;
        if (!w.isPassword()) {
            CharSequence t = w.getText() != null && w.getText().length() > 0 ? w.getText() : w.getContentDescription();
            if (t != null && t.toString().trim().length() > 0) {
                Rect r = new Rect();
                w.getBoundsInScreen(r);
                if (r.width() > 4 && r.height() > 4) l.add(new Element(t.toString().trim(), r, w));
            }
        }
        for (int i = 0; i < w.getChildCount(); i++) zbieraj(w.getChild(i), l, glebokosc + 1);
    }

    /** Komentarze spod filmiku: napisy i zdjęcia, bo nie każda aplikacja oddaje ich treść jako tekst. */
    static final class Komentarze {
        final java.util.LinkedHashSet<String> linie = new java.util.LinkedHashSet<>();
        final List<byte[]> zdjecia = new ArrayList<>();
        String tekst() { return String.join("\n", linie); }
    }

    private int odpowiedzi() {
        int n = 0;
        for (Element e : elementy()) if (e.nazwa.toLowerCase(Tekst.PL).matches("odpowiedz|reply|(zobacz|wyświetl|pokaż|view) .*(odpowiedzi|odpowiedź|replies|reply).*")) n++;
        return n;
    }

    /** Otwiera komentarze (TikTok, Reels, Shorts), przewija je, czyta i zamyka. null = nie ma takiego przycisku. */
    Komentarze komentarze(int ekrany) {
        boolean byly = odpowiedzi() > 1;                             // użytkownik sam je otworzył
        if (!byly) {
            Element naj = null;
            int ocena = 0;
            for (Element e : elementy()) {
                String n = e.nazwa.toLowerCase(Tekst.PL);
                if (n.length() > 90 || !n.matches("(?s).*(komentarz|comment).*")) continue;
                int o = (n.matches("(?s).*(\\d|czytaj|read|zobacz|view|wyświetl).*") ? 3 : 1)      // ikona z liczbą, a nie pole "Dodaj komentarz", bo ono otwiera klawiaturę
                        + (e.gdzie.exactCenterX() > getResources().getDisplayMetrics().widthPixels * .75 ? 2 : 0);
                if (e.wezel.isEditable() || n.matches("(dodaj|napisz|add|leave).*") && !n.matches(".*\\d.*")) o = 1;
                if (o > ocena) {
                    ocena = o;
                    naj = e;
                }
            }
            if (naj == null || !kliknij(naj)) return null;
            for (int i = 0; i < 10 && odpowiedzi() < 2; i++) android.os.SystemClock.sleep(500);
            android.os.SystemClock.sleep(700);
        }
        Komentarze k = new Komentarze();
        for (int i = 0; i < ekrany; i++) {
            int przed = k.linie.size();
            for (Element e : elementy()) {
                String n = e.nazwa.replace('\n', ' ').trim();
                if (n.length() > 2 && n.length() < 600 && !n.toLowerCase(Tekst.PL).matches("odpowiedz|reply|lubię to.*|polub.*|zdjęcie profilowe.*|\\d+.{0,12}")) k.linie.add(n);
            }
            byte[] b = zdjecie();
            if (b != null) k.zdjecia.add(b);
            if (i == ekrany - 1 || i > 0 && k.linie.size() == przed && odpowiedzi() > 0) break;
            int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
            Path p = new Path();
            p.moveTo(w * .45f, h * .82f);
            p.lineTo(w * .45f, h * .50f);
            dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, 420)).build(), null, null);
            android.os.SystemClock.sleep(1300);
        }
        Dziennik.pisz("Komentarze: " + k.linie.size() + " napisów, " + k.zdjecia.size() + " zdjęć" + (byly ? ", były otwarte" : ""));
        if (!byly) {
            performGlobalAction(GLOBAL_ACTION_BACK);
            android.os.SystemClock.sleep(600);
            if (odpowiedzi() > 1) performGlobalAction(GLOBAL_ACTION_BACK);       // pierwsze cofnięcie schowało tylko klawiaturę
        }
        return k;
    }

    /** Akapity widoczne teraz na ekranie, bez przycisków i menu. */
    List<String> akapity() {
        List<Czytanie.Kawalek> l = new ArrayList<>();
        AccessibilityNodeInfo korzen = getRootInActiveWindow();
        if (korzen != null) teksty(korzen, l, 0);
        return Czytanie.akapity(l);
    }

    private void teksty(AccessibilityNodeInfo w, List<Czytanie.Kawalek> l, int glebokosc) {
        if (w == null || glebokosc > 50 || l.size() > 800 || !w.isVisibleToUser() || w.isPassword() || w.isEditable()) return;
        int przed = l.size();
        for (int i = 0; i < w.getChildCount(); i++) teksty(w.getChild(i), l, glebokosc + 1);
        CharSequence t = w.getText();
        if (l.size() > przed || t == null || t.toString().trim().isEmpty()) return;      // tekst mają już dzieci
        Rect r = new Rect();
        w.getBoundsInScreen(r);
        if (r.width() < 5 || r.height() < 5) return;
        boolean klika = w.isClickable() || (w.getParent() != null && w.getParent().isClickable() && w.getParent().getChildCount() < 3);
        l.add(new Czytanie.Kawalek(t.toString().trim(), r.top, r.bottom, klika));
    }

    /** Przewija to, co na ekranie największe. */
    void dalszaStrona() {
        AccessibilityNodeInfo korzen = getRootInActiveWindow(), naj = null;
        if (korzen == null) return;
        List<AccessibilityNodeInfo> l = new ArrayList<>();
        wszystkie(korzen, l, 0);
        long pole = 0;
        for (AccessibilityNodeInfo w : l) {
            if (!w.isScrollable()) continue;
            Rect r = new Rect();
            w.getBoundsInScreen(r);
            if (r.height() > r.width() / 3 && (long) r.width() * r.height() > pole) {
                pole = (long) r.width() * r.height();
                naj = w;
            }
        }
        if (naj == null || !naj.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) przewin(true);
    }

    /** Napisy z ekranu. Przydają się, gdy telefon nie pozwala zrobić zdjęcia. */
    String napisy() {
        StringBuilder b = new StringBuilder();
        String poprzedni = "";
        for (Element e : elementy()) {
            if (e.nazwa.equals(poprzedni)) continue;
            poprzedni = e.nazwa;
            b.append(e.nazwa.replace('\n', ' ')).append('\n');
            if (b.length() > 6000) break;
        }
        return b.toString();
    }

    /** Najlepiej pasujący napis na ekranie albo null. */
    Element znajdz(String opis) {
        Element naj = null;
        double ocena = .74;
        for (Element e : elementy()) {
            if (e.nazwa.length() > 80) continue;
            double o = Tekst.podobienstwo(opis, e.nazwa) - Math.min(.05, e.nazwa.length() / 2000.0);
            if (o > ocena) {
                ocena = o;
                naj = e;
            }
        }
        return naj;
    }

    boolean kliknij(Element e) {
        for (AccessibilityNodeInfo w = e.wezel; w != null; w = w.getParent())
            if (w.isClickable()) return w.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        return dotknij(e.gdzie.exactCenterX(), e.gdzie.exactCenterY());
    }

    boolean dotknij(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null);
    }

    /** Naciska migawkę w otwartym aparacie. zgaduj = gdy nie ma opisu, bierze duży przycisk na dole pośrodku. */
    boolean migawka(boolean zgaduj) {
        AccessibilityNodeInfo korzen = getRootInActiveWindow();
        if (korzen == null || korzen.getPackageName() == null) return false;
        String pakiet = korzen.getPackageName().toString().toLowerCase(java.util.Locale.ROOT);
        if (!pakiet.contains("cam") && !pakiet.contains("aparat") && !pakiet.contains("photo")) return false;
        List<AccessibilityNodeInfo> l = new ArrayList<>();
        wszystkie(korzen, l, 0);
        for (AccessibilityNodeInfo w : l) {
            String opis = (w.getContentDescription() == null ? "" : w.getContentDescription().toString().toLowerCase(Tekst.PL)).trim();
            String id = w.getViewIdResourceName() == null ? "" : w.getViewIdResourceName().toLowerCase(java.util.Locale.ROOT);
            if (opis.matches("(przycisk )?(migawk\\S*|spust\\S*|shutter|take (a )?(photo|picture)|capture|zrób zdjęcie|zdjęcie, migawka|robienie zdjęcia)( .{0,20})?")
                    || id.matches(".*(shutter_button|shutter_btn|/shutter|capture_button|btn_capture)$"))
                return nacisnij(w);
        }
        if (!zgaduj) return false;
        int szer = getResources().getDisplayMetrics().widthPixels, wys = getResources().getDisplayMetrics().heightPixels;
        AccessibilityNodeInfo naj = null;
        int pole = 0;
        for (AccessibilityNodeInfo w : l) {
            Rect r = new Rect();
            w.getBoundsInScreen(r);
            boolean kwadrat = r.height() > 0 && Math.abs(r.width() - r.height()) < r.height() * .25;
            if (w.isClickable() && kwadrat && r.width() > szer * .12 && r.width() < szer * .4 && Math.abs(r.exactCenterX() - szer / 2f) < szer * .06
                    && r.exactCenterY() > wys * .7 && r.width() > pole) {
                pole = r.width();
                naj = w;
            }
        }
        return naj != null && nacisnij(naj);
    }

    /** Aparaty często ignorują zwykłe kliknięcie z ułatwień dostępu, więc dotyka tego miejsca jak palec. */
    private boolean nacisnij(AccessibilityNodeInfo w) {
        Rect r = new Rect();
        w.getBoundsInScreen(r);
        return r.isEmpty() ? w.performAction(AccessibilityNodeInfo.ACTION_CLICK) : dotknij(r.exactCenterX(), r.exactCenterY());
    }

    private void wszystkie(AccessibilityNodeInfo w, List<AccessibilityNodeInfo> l, int glebokosc) {
        if (w == null || glebokosc > 40 || l.size() > 600 || !w.isVisibleToUser()) return;
        l.add(w);
        for (int i = 0; i < w.getChildCount(); i++) wszystkie(w.getChild(i), l, glebokosc + 1);
    }

    /** Pływający pasek nagrywania, np. na Xiaomi i Redmi. 0 = nie ma go, 1 = dotknięty, ale trzeba sprawdzić jeszcze raz, 2 = zatrzymane. */
    private int nakladka() {
        StringBuilder pakiety = new StringBuilder();
        for (android.view.accessibility.AccessibilityWindowInfo o : getWindows()) {
            AccessibilityNodeInfo korzen = o.getRoot();
            if (korzen == null || korzen.getPackageName() == null) continue;
            String p = korzen.getPackageName().toString();
            pakiety.append(p).append(' ');
            if (!p.matches("(?i).*(screen_?record|recorder|screencap).*")) continue;
            List<AccessibilityNodeInfo> l = new ArrayList<>(), klik = new ArrayList<>();
            wszystkie(korzen, l, 0);
            for (AccessibilityNodeInfo w : l) {
                String t = ((w.getContentDescription() == null ? "" : w.getContentDescription()) + " " + (w.getText() == null ? "" : w.getText()) + " "
                        + (w.getViewIdResourceName() == null ? "" : w.getViewIdResourceName().replaceFirst(".*/", ""))).toLowerCase(Tekst.PL);
                if (t.matches(".*(stop|zatrzymaj|zakończ|finish).*")) return nacisnij(w) ? 2 : 0;
                if (w.isClickable()) klik.add(w);
            }
            Rect r = new Rect();
            o.getBoundsInScreen(r);
            byte[] jpg = zdjecie();
            Bitmap b = jpg == null ? null : android.graphics.BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
            if (b != null) {
                android.graphics.Point e = new android.graphics.Point();
                ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(e);
                int w = b.getWidth(), h = b.getHeight();
                float s = w / (float) e.x;
                int[] px = new int[w * h];
                b.getPixels(px, 0, w, 0, 0, w, h);
                int[] xy = r.width() > e.x * .9 && r.height() > e.y * .9 ? Czerwony.stop(px, w, h)      // okno na cały ekran: tylko pewny kształt
                        : Czerwony.plama(px, w, h, (int) (r.left * s), (int) (r.top * s), (int) (r.right * s), (int) (r.bottom * s));
                if (xy != null) {
                    Dziennik.pisz("Nakładka nagrywania: " + p + ", przyciski: " + klik.size());
                    dotknij(xy[0] / s, xy[1] / s);
                    return klik.size() > 1 ? 2 : 1;
                }
            }
            return !klik.isEmpty() && nacisnij(klik.get(klik.size() - 1)) ? 1 : 0;
        }
        Dziennik.pisz("Okna: " + pakiety);
        return 0;
    }

    /** Środek czerwonego przycisku w otwartym panelu powiadomień, w pikselach ekranu, albo null. */
    private float[] czerwonyStop() {
        byte[] jpg = zdjecie();
        Bitmap b = jpg == null ? null : android.graphics.BitmapFactory.decodeByteArray(jpg, 0, jpg.length);
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int[] xy = Czerwony.stop(px, w, h);
        if (xy == null || xy[0] < w / 2 || xy[1] > h / 2) return null;
        android.graphics.Point e = new android.graphics.Point();
        ((android.view.WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealSize(e);
        return new float[]{xy[0] * (float) e.x / w, xy[1] * (float) e.y / h};
    }

    /** Rozwija powiadomienia i naciska w nich "Zatrzymaj" przy nagrywaniu ekranu. */
    boolean zatrzymajNagrywanie() {
        for (int proba = 0; proba < 2; proba++) {                    // pierwsze dotknięcie może tylko rozwinąć zwinięty pasek
            int w = nakladka();
            if (w == 2) return true;
            if (w == 0) break;
            android.os.SystemClock.sleep(700);
        }
        if (!performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)) return false;
        for (int proba = 0; proba < 4; proba++) {
            android.os.SystemClock.sleep(700);
            AccessibilityNodeInfo korzen = getRootInActiveWindow();
            if (korzen == null) continue;
            List<AccessibilityNodeInfo> l = new ArrayList<>();
            wszystkie(korzen, l, 0);
            boolean nagrywa = false;
            AccessibilityNodeInfo naj = null;
            int ocena = 0;
            for (AccessibilityNodeInfo w : l) {
                String t = (w.getText() != null && w.getText().length() > 0 ? w.getText() : w.getContentDescription() == null ? "" : w.getContentDescription())
                        .toString().toLowerCase(Tekst.PL).trim();
                nagrywa |= t.matches("(?s).*(nagrywa(nie|m|sz)?( ekranu)?|rejestr\\S* ekranu|screen record|recording).*");
                int o = t.matches("(zatrzymaj|zakończ|stop|przerwij) (nagrywanie|nagranie|recording).*|naciśnij, aby zatrzymać.*") ? 2
                        : t.matches("zatrzymaj|zakończ|stop") ? 1 : 0;
                if (o > ocena) {
                    ocena = o;
                    naj = w;
                }
            }
            boolean panel = korzen.getPackageName() != null && korzen.getPackageName().toString().contains("systemui");
            if (naj == null && panel && proba > 0) {                 // np. Realme: same ikony, bez napisów
                float[] xy = czerwonyStop();
                if (xy != null) return dotknij(xy[0], xy[1]);
            }
            if (naj == null && proba == 3) {
                StringBuilder b = new StringBuilder();
                for (AccessibilityNodeInfo w : l) if (w.getViewIdResourceName() != null && w.isClickable()) b.append(w.getViewIdResourceName().replaceFirst(".*/", "")).append(' ');
                Dziennik.pisz("Panel: " + korzen.getPackageName() + ", nagrywa: " + nagrywa + ", przyciski: " + b.substring(0, Math.min(400, b.length())));
            }
            if (naj != null && (nagrywa || ocena == 2)) {
                Rect r = new Rect();
                naj.getBoundsInScreen(r);
                return kliknij(new Element("", r, naj));
            }
        }
        performGlobalAction(GLOBAL_ACTION_BACK);
        return false;
    }

    void przewin(boolean wDol) {
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        Path p = new Path();
        p.moveTo(w / 2f, h * (wDol ? .72f : .3f));
        p.lineTo(w / 2f, h * (wDol ? .3f : .72f));
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null);
    }

    boolean wpisz(String tekst) {
        AccessibilityNodeInfo korzen = getRootInActiveWindow();
        AccessibilityNodeInfo pole = korzen == null ? null : korzen.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        if (pole == null || !pole.isEditable() || pole.isPassword()) return false;
        CharSequence bylo = pole.getText();
        boolean pusto = bylo == null || bylo.length() == 0 || pole.isShowingHintText();
        android.os.Bundle b = new android.os.Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, pusto ? tekst : bylo + " " + tekst);
        return pole.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
    }

    /** Zdjęcie ekranu jako JPEG albo null (Android starszy niż 11 lub aplikacja, która na to nie pozwala). */
    byte[] zdjecie() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null;
        final byte[][] wynik = {null};
        final CountDownLatch gotowe = new CountDownLatch(1);
        try {
            zrobZdjecie(wynik, gotowe);
        } catch (RuntimeException e) {
            Dziennik.pisz("Zdjęcie ekranu: " + e);
            return null;
        }
        try {
            gotowe.await(4, TimeUnit.SECONDS);
            if (wynik[0] == null) Dziennik.pisz("Brak zdjęcia ekranu");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return wynik[0];
    }

    /** Dół ekranu do czytania napisów z filmu. Nic nie zapisuje. kod[0]: powód, gdy Android odmówił. */
    Bitmap klatka(int[] kod) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null;
        final Bitmap[] wynik = {null};
        final CountDownLatch gotowe = new CountDownLatch(1);
        try {
            zrobKlatke(wynik, kod, gotowe);
            gotowe.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            Dziennik.pisz("Klatka: " + e);
        }
        return wynik[0];
    }

    @android.annotation.TargetApi(30)
    private void zrobKlatke(Bitmap[] wynik, int[] kod, CountDownLatch gotowe) {
        takeScreenshot(Display.DEFAULT_DISPLAY, Runnable::run, new TakeScreenshotCallback() {
            @Override public void onSuccess(ScreenshotResult r) {
                try (HardwareBuffer h = r.getHardwareBuffer()) {
                    Bitmap b = Bitmap.wrapHardwareBuffer(h, r.getColorSpace());
                    if (b == null) return;
                    Bitmap cale = b.copy(Bitmap.Config.ARGB_8888, false);
                    b.recycle();
                    if (cale == null) return;
                    int sz = cale.getWidth(), w = cale.getHeight();
                    android.graphics.Matrix m = new android.graphics.Matrix();
                    float s = Math.min(1, 1280f / (sz * .84f));
                    m.setScale(s, s);
                    wynik[0] = Bitmap.createBitmap(cale, (int) (sz * .08), (int) (w * .58), (int) (sz * .84), w - (int) (w * .58), m, true);
                    if (wynik[0] != cale) cale.recycle();
                } catch (RuntimeException e) {
                    Dziennik.pisz("Klatka: " + e);
                } finally {
                    gotowe.countDown();
                }
            }
            @Override public void onFailure(int k) {
                kod[0] = k;
                gotowe.countDown();
            }
        });
    }

    @android.annotation.TargetApi(30)
    private void zrobZdjecie(byte[][] wynik, CountDownLatch gotowe) {
        takeScreenshot(Display.DEFAULT_DISPLAY, Runnable::run, new TakeScreenshotCallback() {
            @Override public void onSuccess(ScreenshotResult r) {
                try (HardwareBuffer h = r.getHardwareBuffer()) {
                    Bitmap b = Bitmap.wrapHardwareBuffer(h, r.getColorSpace());
                    if (b != null) {
                        Bitmap zwykly = b.copy(Bitmap.Config.ARGB_8888, false);
                        float s = Math.min(1, 1400f / Math.max(zwykly.getWidth(), zwykly.getHeight()));
                        Bitmap maly = Bitmap.createScaledBitmap(zwykly, Math.round(zwykly.getWidth() * s),
                                Math.round(zwykly.getHeight() * s), true);
                        ByteArrayOutputStream o = new ByteArrayOutputStream();
                        maly.compress(Bitmap.CompressFormat.JPEG, 75, o);
                        wynik[0] = o.toByteArray();
                    }
                } finally {
                    gotowe.countDown();
                }
            }
            @Override public void onFailure(int kod) {
                Dziennik.pisz("Zdjęcie ekranu nie wyszło, kod " + kod);
                gotowe.countDown();
            }
        });
    }
}
