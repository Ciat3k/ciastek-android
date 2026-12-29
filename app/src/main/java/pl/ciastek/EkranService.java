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
