package pl.ciastek;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Rysuje Ciastka i oszczędza baterię: płynnie tylko wtedy, gdy coś się dzieje. */
@SuppressLint("ViewConstructor")
final class CiastekView extends View {
    interface Dotyk {
        void klik();
        void dlugo();
        void przesun(float dx, float dy, boolean koniec);
        void wysokosc(double czescBoku);
    }

    final Animator animator = new Animator(teraz());
    private Rysownik rysownik;
    private int bokRysownika;
    private final Dotyk dotyk;
    private float x0, y0;
    private boolean przesuwa, dlugo;
    volatile boolean widoczny = true;
    private final Runnable przytrzymanie = this::przytrzymano;

    CiastekView(Context c, Dotyk dotyk) {
        super(c);
        this.dotyk = dotyk;
    }

    static double teraz() { return SystemClock.uptimeMillis() / 1000.0; }

    void polecenie(String co) {
        animator.polecenie(co, teraz());
        postInvalidate();
    }

    void widoczny(boolean tak) {
        widoczny = tak;
        if (tak) postInvalidate();
    }

    private void przytrzymano() {
        dlugo = true;
        dotyk.dlugo();
    }

    @Override protected void onDraw(Canvas c) {
        int bok = Math.min(getWidth(), getHeight());
        if (bok <= 0) return;
        if (rysownik == null || bok > bokRysownika * 1.3) {
            bokRysownika = bok;
            rysownik = new Rysownik(bok);
        }
        Animator.Poza p = animator.poza(teraz());
        c.save();
        c.scale(bok / 400f, bok / 400f);
        rysownik.rysuj(c, p);
        c.restore();
        dotyk.wysokosc(p.wGore);
        if (!widoczny) return;                          // ekran zgaszony: nic nie rysuje
        if (animator.zajety()) postInvalidateOnAnimation();
        else postInvalidateDelayed(p.spi ? 140 : p.powieki > 0 ? 33 : 70);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                x0 = e.getRawX();
                y0 = e.getRawY();
                przesuwa = dlugo = false;
                postDelayed(przytrzymanie, 600);
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                if (!przesuwa && Math.hypot(dx, dy) > ViewConfiguration.get(getContext()).getScaledTouchSlop() * 1.5) {
                    przesuwa = true;
                    removeCallbacks(przytrzymanie);
                }
                if (przesuwa && !dlugo) {
                    dotyk.przesun(dx, dy, false);
                    x0 = e.getRawX();
                    y0 = e.getRawY();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(przytrzymanie);
                if (przesuwa) dotyk.przesun(0, 0, true);
                else if (!dlugo && e.getActionMasked() == MotionEvent.ACTION_UP) dotyk.klik();
                return true;
            default:
                return false;
        }
    }
}
