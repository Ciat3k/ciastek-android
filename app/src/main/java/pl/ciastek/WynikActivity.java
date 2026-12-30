package pl.ciastek;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** Pokazuje to, co za długie na dymek: rozwiązanie problemu albo obrazek. */
public final class WynikActivity extends Activity {
    private static final int BRAZ = Color.rgb(60, 31, 18), KREM = Color.rgb(255, 246, 229), CZERWONY = Color.rgb(200, 52, 46);

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pokaz();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        pokaz();
    }

    private void pokaz() {
        Ustawienia u = new Ustawienia(this);
        boolean obraz = getIntent().getBooleanExtra("obraz", false);
        String tytul = u.p.getString(obraz ? "obrazek_opis" : "wynik_pytanie", ""), tresc = obraz ? "" : u.p.getString("wynik", "");
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(KREM);
        s.setClipToPadding(false);
        s.setOnApplyWindowInsetsListener((v, i) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets p = i.getInsets(android.view.WindowInsets.Type.systemBars());
                v.setPadding(p.left, p.top, p.right, p.bottom);
            }
            return i;
        });
        LinearLayout zew = new LinearLayout(this), l = new LinearLayout(this);
        zew.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18), dp(18), dp(18), dp(40));
        zew.addView(l, new LinearLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels, dp(680)), -2));
        s.addView(zew);
        setContentView(s);

        TextView t = tekst(l, tytul.isEmpty() ? "Nic tu jeszcze nie ma" : tytul, 21);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        if (obraz) {
            File f = new File(getFilesDir(), "obrazek.jpg");
            if (f.exists()) {
                ImageView w = new ImageView(this);
                w.setAdjustViewBounds(true);
                w.setImageBitmap(BitmapFactory.decodeFile(f.getPath()));
                w.setContentDescription(tytul);
                l.addView(w, new LinearLayout.LayoutParams(-1, -2));
            }
            String uri = u.p.getString("obrazek_uri", "");
            if (!uri.isEmpty()) {
                tekst(l, "Zapisany w galerii, w albumie Ciastek.", 14);
                przycisk(l, "Udostępnij", v -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("image/jpeg")
                        .putExtra(Intent.EXTRA_STREAM, Uri.parse(uri)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Udostępnij")));
            }
            return;
        }
        tekst(l, tresc, 16).setTextIsSelectable(true);
        if (tresc.isEmpty()) return;
        tekst(l, "To odpowiedź AI. Ważne rzeczy sprawdź też sam.", 13);
        przycisk(l, "Kopiuj", v -> {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Ciastek", tresc));
            Toast.makeText(this, "Skopiowane", Toast.LENGTH_SHORT).show();
        });
        przycisk(l, "Udostępnij", v -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, tytul + "\n\n" + tresc), "Udostępnij")));
    }

    private TextView tekst(LinearLayout l, String co, int wielkosc) {
        TextView t = new TextView(this);
        t.setText(co);
        t.setTextSize(wielkosc);
        t.setTextColor(BRAZ);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(0, dp(6), 0, dp(6));
        l.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private void przycisk(LinearLayout l, String co, View.OnClickListener k) {
        Button p = new Button(this);
        p.setText(co);
        p.setAllCaps(false);
        p.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(CZERWONY);
        g.setCornerRadius(dp(14));
        p.setBackground(g);
        p.setOnClickListener(k);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
        lp.topMargin = dp(10);
        l.addView(p, lp);
    }
}
