package pl.ciastek;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Pole do pisania nad aplikacjami i mały przycisk z ołówkiem. Wszystko w głównym wątku. */
final class Pisanie {
    interface Odbiorca { void napisane(String t); }

    private static final int BRAZ = Color.rgb(60, 31, 18), KREM = Color.rgb(255, 250, 240), CZERWONY = Color.rgb(200, 52, 46);
    private final Context c;
    private final WindowManager wm;
    private final Odbiorca odbiorca;
    private LinearLayout okno;
    private TextView olowek;
    private final Runnable schowajOlowek = this::bezOlowka;

    Pisanie(Context c, WindowManager wm, Odbiorca o) {
        this.c = c;
        this.wm = wm;
        odbiorca = o;
    }

    private int dp(float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    private GradientDrawable tlo(int kolor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(kolor);
        g.setCornerRadius(dp(16));
        g.setStroke(dp(2), BRAZ);
        return g;
    }

    private TextView guzik(String t, int kolor, int napis, View.OnClickListener co) {
        TextView g = new TextView(c);
        g.setText(t);
        g.setTextSize(15);
        g.setTextColor(napis);
        g.setGravity(Gravity.CENTER);
        g.setMinHeight(dp(46));
        g.setPadding(dp(14), dp(6), dp(14), dp(6));
        g.setBackground(tlo(kolor));
        g.setOnClickListener(co);
        return g;
    }

    boolean otwarte() { return okno != null; }

    /** podpowiedz = ostatnie zdanie, żeby dało się poprawić jedno źle usłyszane słowo. */
    void otworz(String podpowiedz) {
        bezOlowka();
        if (okno != null) return;
        EditText pole = new EditText(c);
        okno = new LinearLayout(c) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
                if (e.getAction() == KeyEvent.ACTION_UP) zamknij();
                return true;
            }
        };
        okno.setOrientation(LinearLayout.VERTICAL);
        okno.setPadding(dp(12), dp(10), dp(12), dp(12));
        okno.setBackground(tlo(KREM));
        pole.setTextColor(BRAZ);
        pole.setHintTextColor(Color.rgb(150, 120, 100));
        pole.setHint("Napisz do Ciastka");
        pole.setTextSize(17);
        pole.setMaxLines(5);
        pole.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        pole.setHorizontallyScrolling(false);
        pole.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        pole.setText(podpowiedz);
        pole.setSelection(pole.length());
        pole.setOnEditorActionListener((v, co, e) -> {
            if (co != EditorInfo.IME_ACTION_SEND && (e == null || e.getAction() != KeyEvent.ACTION_DOWN)) return false;
            wyslij(pole);
            return true;
        });
        okno.addView(pole, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout dol = new LinearLayout(c);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, -2, 1), b = new LinearLayout.LayoutParams(0, -2, 1);
        a.rightMargin = dp(8);
        dol.addView(guzik("Wracam do głosu", KREM, BRAZ, v -> zamknij()), a);
        dol.addView(guzik("Wyślij", CZERWONY, Color.WHITE, v -> wyslij(pole)), b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        okno.addView(dol, lp);
        int szer = Math.min(c.getResources().getDisplayMetrics().widthPixels - dp(24), dp(520));
        WindowManager.LayoutParams w = new WindowManager.LayoutParams(szer, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        w.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        w.y = dp(56);
        w.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
        wm.addView(okno, w);
        pole.requestFocus();
        pole.postDelayed(() -> c.getSystemService(InputMethodManager.class).showSoftInput(pole, 0), 250);
    }

    private void wyslij(EditText pole) {
        String t = pole.getText().toString().trim();
        if (t.isEmpty()) return;
        pole.setText("");
        odbiorca.napisane(t);
    }

    void zamknij() {
        if (okno == null) return;
        c.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(okno.getWindowToken(), 0);
        wm.removeView(okno);
        okno = null;
    }

    /** Ołówek obok Ciastka, znika po kilku sekundach. */
    void olowek(int x, int y, int bok, int szerEkranu, int wysEkranu, Runnable co) {
        bezOlowka();
        if (okno != null) return;
        olowek = guzik("✎ Napisz", KREM, BRAZ, v -> co.run());
        olowek.measure(0, 0);
        int s = olowek.getMeasuredWidth(), h = olowek.getMeasuredHeight();
        WindowManager.LayoutParams w = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        w.gravity = Gravity.TOP | Gravity.START;
        boolean zLewej = x + bok / 2 > szerEkranu / 2;
        w.x = Math.max(dp(4), Math.min(szerEkranu - s - dp(4), zLewej ? x - s - dp(4) : x + bok + dp(4)));
        w.y = Math.max(dp(30), Math.min(wysEkranu - h - dp(30), y + (bok - h) / 2));
        wm.addView(olowek, w);
        olowek.postDelayed(schowajOlowek, 6000);
    }

    void bezOlowka() {
        if (olowek == null) return;
        olowek.removeCallbacks(schowajOlowek);
        wm.removeView(olowek);
        olowek = null;
    }
}
