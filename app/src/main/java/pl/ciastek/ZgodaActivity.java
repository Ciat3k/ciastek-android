package pl.ciastek;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Toast;

/** Przezroczyste okienko, które pyta o lokalizację. Pojawia się tylko przy przypomnieniach o miejscach. */
public final class ZgodaActivity extends Activity {
    private boolean wUstawieniach;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Okolica.zgoda(this)) dalej();
        else requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
    }

    @Override public void onRequestPermissionsResult(int kod, String[] z, int[] w) {
        super.onRequestPermissionsResult(kod, z, w);
        if (Okolica.zgoda(this)) {
            dalej();
            return;
        }
        Toast.makeText(this, "Bez dokładnej lokalizacji nie przypomnę przy sklepie", Toast.LENGTH_LONG).show();
        finish();
    }

    private void dalej() {
        if (Okolica.wlaczona(this)) {
            koniec();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Włączyć lokalizację?").setMessage("Potrzebuję jej tylko do czasu, aż przypomnienie się pokaże.")
                .setPositiveButton("Włącz", (d, n) -> {
                    new Ustawienia(this).ustaw("gps_bylo_wylaczone", true);
                    wUstawieniach = true;
                    startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                }).setNegativeButton("Nie teraz", (d, n) -> finish()).setOnCancelListener(d -> finish()).show();
    }

    @Override protected void onRestart() {
        super.onRestart();
        if (wUstawieniach) koniec();
    }

    private void koniec() {
        // Usługa musi dostać lokalizację wtedy, gdy widać okno aplikacji
        if (CiastekService.dziala) startService(new Intent(this, CiastekService.class).setAction(CiastekService.ODSWIEZ));
        getWindow().getDecorView().postDelayed(this::finish, 700);
    }
}
