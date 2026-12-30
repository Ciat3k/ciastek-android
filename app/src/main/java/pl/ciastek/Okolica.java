package pl.ciastek;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Sprawdza, czy jesteś przy sklepie, ale tylko wtedy, gdy czeka jakieś przypomnienie o miejscu. */
final class Okolica implements LocationListener {
    private static final class Mapa {
        double lat, lon;
        long kiedy;
        List<double[]> punkty = new ArrayList<>();
    }

    private final Context c;
    private final Ustawienia u;
    private final LocationManager lm;
    private final Map<String, Mapa> mapy = new HashMap<>();
    private final Map<Long, Long> blisko = new HashMap<>();
    private int coIle;
    private volatile boolean pyta;
    private long nieWczesniej, nastepnaProba;
    private Location ostatnia;

    Okolica(Context c, Ustawienia u) {
        this.c = c;
        this.u = u;
        lm = c.getSystemService(LocationManager.class);
    }

    static boolean zgoda(Context c) { return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    static boolean wlaczona(Context c) {
        LocationManager lm = c.getSystemService(LocationManager.class);
        return android.os.Build.VERSION.SDK_INT >= 28 ? lm.isLocationEnabled() : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                || lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
    }

    /** Wołane co chwilę. Włącza sprawdzanie, gdy coś czeka, a po ostatnim przypomnieniu je wyłącza. */
    void sprawdz() {
        boolean trzeba = !Przypomnienia.miejsca(u).isEmpty() && zgoda(c);
        if (trzeba && coIle == 0 && System.currentTimeMillis() > nastepnaProba && wlaczona(c)) sluchaj(30_000);
        else if (!trzeba && coIle > 0) stop();
    }

    @SuppressLint("MissingPermission")
    private void sluchaj(int ms) {
        try {
            lm.removeUpdates(this);
            boolean jest = false;
            for (String p : new String[]{"fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER}) {
                if (!lm.getAllProviders().contains(p) || (jest && p.equals(LocationManager.NETWORK_PROVIDER))) continue;
                if (p.equals(LocationManager.GPS_PROVIDER) && jest && ms > 40_000) continue;       // daleko od sklepów GPS tylko zużywa baterię
                lm.requestLocationUpdates(p, ms, 0, this, Looper.getMainLooper());
                jest = true;
            }
            if (coIle == 0) Dziennik.pisz("Lokalizacja: pilnuję przypomnień o miejscach");
            coIle = jest ? ms : 0;
        } catch (RuntimeException e) {
            Dziennik.pisz("Lokalizacja: " + e);
            coIle = 0;
        }
        nastepnaProba = System.currentTimeMillis() + 60_000;
    }

    void stop() {
        if (coIle > 0) Dziennik.pisz("Lokalizacja: już niepotrzebna");
        lm.removeUpdates(this);
        coIle = 0;
        mapy.clear();
        blisko.clear();
    }

    @Override public void onLocationChanged(Location l) {
        if (l.hasAccuracy() && l.getAccuracy() > 150) return;
        long teraz = System.currentTimeMillis();
        double szybko = l.hasSpeed() ? l.getSpeed() : ostatnia == null || l.getTime() - ostatnia.getTime() < 5000 ? 0
                : l.distanceTo(ostatnia) * 1000.0 / (l.getTime() - ostatnia.getTime());
        ostatnia = l;
        double naj = 1e9;
        List<Miejsca.Wpis> czekaja = Przypomnienia.miejsca(u);
        for (Miejsca.Wpis w : czekaja) {
            List<double[]> punkty = new ArrayList<>();
            if (w.filtr.startsWith("@")) {
                String[] x = w.filtr.substring(1).split(",");
                punkty.add(new double[]{Double.parseDouble(x[0]), Double.parseDouble(x[1])});
            } else {
                Mapa m = mapy.get(w.filtr);
                if (m == null || Miejsca.metry(m.lat, m.lon, l.getLatitude(), l.getLongitude()) > 1800) {
                    if (szybko < 5 || m == null) pobierz(w.filtr, l.getLatitude(), l.getLongitude());       // w aucie nie pyta co chwilę
                }
                if (m != null) punkty = m.punkty;
            }
            double d = 1e9;
            for (double[] p : punkty) d = Math.min(d, Miejsca.metry(p[0], p[1], l.getLatitude(), l.getLongitude()));
            naj = Math.min(naj, d);
            if (teraz < w.kiedy) continue;                           // "następnym razem"
            if (d > 80 + (l.hasAccuracy() ? Math.min(25, l.getAccuracy() / 2) : 0) || szybko > 3) {
                blisko.remove(w.id);
                continue;
            }
            Long od = blisko.get(w.id);
            if (od == null) blisko.put(w.id, teraz);
            else if (teraz - od > 15_000) {                          // drugi raz z rzędu blisko, więc nie tylko przechodzi obok
                blisko.remove(w.id);
                Przypomnienia.pokaz(c, u, w);
            }
        }
        int ile = naj < 500 ? 20_000 : naj < 2000 ? 45_000 : 120_000;
        if (mapy.isEmpty() && naj == 1e9) ile = 30_000;
        if (coIle > 0 && ile != coIle && !czekaja.isEmpty()) sluchaj(ile);
    }

    private void pobierz(String filtr, double lat, double lon) {
        if (pyta || System.currentTimeMillis() < nieWczesniej) return;
        pyta = true;
        new Thread(() -> {
            Mapa m = new Mapa();
            m.lat = lat;
            m.lon = lon;
            String blad = "";
            for (String serwer : new String[]{"https://overpass-api.de/api/interpreter", "https://overpass.kumi.systems/api/interpreter"}) {
                try {
                    HttpURLConnection p = (HttpURLConnection) new URL(serwer).openConnection();
                    p.setConnectTimeout(15000);
                    p.setReadTimeout(40000);
                    p.setDoOutput(true);
                    p.setRequestProperty("User-Agent", "Ciastek/1.0 (github.com/Ciat3k/ciastek-android)");
                    p.getOutputStream().write(("data=" + URLEncoder.encode(Miejsca.zapytanie(filtr, lat, lon), "UTF-8")).getBytes(StandardCharsets.UTF_8));
                    if (p.getResponseCode() != 200) throw new IOException("kod " + p.getResponseCode());
                    try (java.io.InputStream in = p.getInputStream()) {
                        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
                        byte[] b = new byte[32768];
                        for (int n; (n = in.read(b)) > 0 && o.size() < 4_000_000; ) o.write(b, 0, n);
                        m.punkty = Miejsca.punkty(o.toString("UTF-8"));
                    }
                    blad = "";
                    break;
                } catch (IOException | RuntimeException e) {
                    blad = e.toString();
                }
            }
            String wynik = blad;
            new android.os.Handler(Looper.getMainLooper()).post(() -> {
                pyta = false;
                nieWczesniej = System.currentTimeMillis() + (wynik.isEmpty() ? 5_000 : 180_000);
                if (wynik.isEmpty()) mapy.put(filtr, m);
                Dziennik.pisz(wynik.isEmpty() ? "Mapa: znalezione miejsca w okolicy: " + m.punkty.size() : "Mapa nie odpowiada: " + wynik);
            });
        }, "mapa").start();
    }

    /** Miejsce, w którym teraz jesteś, "szerokość,długość" albo null. */
    @SuppressLint("MissingPermission")
    String tutaj() {
        if (!zgoda(c)) return null;
        Location naj = null;
        for (String p : lm.getAllProviders()) {
            Location l = lm.getLastKnownLocation(p);
            if (l != null && System.currentTimeMillis() - l.getTime() < 300_000 && l.getAccuracy() < 100 && (naj == null || l.getAccuracy() < naj.getAccuracy())) naj = l;
        }
        if (naj == null && android.os.Build.VERSION.SDK_INT >= 30 && wlaczona(c)) {
            Location[] w = {null};
            java.util.concurrent.CountDownLatch g = new java.util.concurrent.CountDownLatch(1);
            String p = lm.getAllProviders().contains("fused") ? "fused" : LocationManager.GPS_PROVIDER;
            lm.getCurrentLocation(p, null, Runnable::run, l -> {
                w[0] = l;
                g.countDown();
            });
            try {
                g.await(15, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            naj = w[0];
        }
        return naj == null ? null : String.format(java.util.Locale.ROOT, "%.5f,%.5f", naj.getLatitude(), naj.getLongitude());
    }

    @Override public void onStatusChanged(String p, int s, Bundle b) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
}
