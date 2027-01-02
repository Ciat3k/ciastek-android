package pl.ciastek;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.graphics.Bitmap;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Łączy Ciastka z {@link LektorProces}. Gdy tamten proces padnie, stawia go od nowa razem z głosem. */
final class PomocnikLektora {
    private final Context c;
    private final Runnable poKwestii, poAwarii;
    private final Handler h = new Handler(Looper.getMainLooper());
    private volatile IBinder proces;
    private volatile String nazwa = "";
    private volatile boolean dziala = true;
    private boolean zwiazany;                                        // tylko główny wątek
    volatile int awarie;

    private final Binder odbiera = new Binder() {
        @Override protected boolean onTransact(int co, Parcel d, Parcel o, int flagi) throws RemoteException {
            if (co != LektorProces.KONIEC_KWESTII) return super.onTransact(co, d, o, flagi);
            if (Binder.getCallingUid() == android.os.Process.myUid()) poKwestii.run();
            return true;
        }
    };

    private final ServiceConnection laczy = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName n, IBinder b) {
            if (!dziala) return;
            proces = b;
            String g = nazwa;
            if (!g.isEmpty()) new Thread(() -> {
                try {
                    wyslijGlos(b, g);
                } catch (IOException x) {
                    Dziennik.pisz("Lektor, głos po wznowieniu: " + x.getMessage());
                }
            }, "glos po awarii").start();
        }
        @Override public void onServiceDisconnected(ComponentName n) { padl(); }
        @Override public void onBindingDied(ComponentName n) { if (proces != null) padl(); }
    };

    private final Runnable polacz = this::polacz;

    /** poKwestii: po każdej kwestii. poAwarii: czytnik i głos padły, więc rozpoczęte kwestie już się nie skończą. */
    PomocnikLektora(Context c, Runnable poKwestii, Runnable poAwarii) {
        this.c = c.getApplicationContext();
        this.poKwestii = poKwestii;
        this.poAwarii = poAwarii;
        h.post(polacz);
    }

    private void polacz() {
        if (!dziala) return;
        rozlacz();
        zwiazany = true;
        if (!c.bindService(new Intent(c, LektorProces.class), laczy, Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT)) Dziennik.pisz("Lektor: Android nie pozwolił jeszcze wznowić czytnika");
        h.postDelayed(pilnuj, 10_000);
    }

    /** Gdy system zwleka ze wznowieniem, prosi jeszcze raz. */
    private final Runnable pilnuj = () -> { if (dziala && proces == null) polacz(); };

    private void rozlacz() {
        h.removeCallbacks(pilnuj);
        h.removeCallbacks(polacz);
        if (zwiazany) try { c.unbindService(laczy); } catch (IllegalArgumentException ignored) { /* nie zdążył się połączyć */ }
        zwiazany = false;
    }

    private void padl() {
        proces = null;
        if (!dziala) return;
        awarie++;
        Dziennik.pisz("Lektor: czytnik się wywrócił, stawiam go od nowa (" + awarie + ")");
        poAwarii.run();
        polacz();
        h.postDelayed(() -> Awarie.zapisz(c), 4000);                 // Android potrzebuje chwili na opis
    }

    private IBinder czekaj(int ms) {
        for (long do_ = SystemClock.elapsedRealtime() + ms; proces == null && dziala && SystemClock.elapsedRealtime() < do_; ) SystemClock.sleep(20);
        return proces;
    }

    /** null: czytnik właśnie wstaje. */
    List<Napisy.Linia> czytaj(Bitmap b) throws IOException {
        IBinder p = czekaj(3000);
        if (p == null) return null;
        Parcel d = Parcel.obtain(), o = Parcel.obtain();
        try {
            b.writeToParcel(d, 0);
            p.transact(LektorProces.CZYTAJ, d, o, 0);
            o.readException();
            List<Napisy.Linia> l = new ArrayList<>();
            for (int i = o.readInt(); i > 0; i--) l.add(new Napisy.Linia(o.readString(), o.readInt(), o.readInt(), o.readInt(), o.readInt(), o.readInt() == 1));
            return l;
        } catch (RemoteException x) {
            SystemClock.sleep(200);                                  // zaraz przyjdzie wiadomość, że proces padł
            return null;
        } catch (RuntimeException x) {
            throw new IOException(x.getMessage());
        } finally {
            d.recycle();
            o.recycle();
        }
    }

    private void wyslijGlos(IBinder p, String ktory) throws IOException {
        Parcel d = Parcel.obtain(), o = Parcel.obtain();
        try {
            d.writeString(ktory);
            d.writeStrongBinder(odbiera);
            p.transact(LektorProces.GLOS, d, o, 0);
            o.readException();
        } catch (RemoteException | RuntimeException x) {
            throw new IOException(x.toString());
        } finally {
            d.recycle();
            o.recycle();
        }
    }

    void wczytajGlos(String ktory) throws IOException {
        IBinder p = czekaj(8000);
        if (p == null) throw new IOException("proces lektora nie wstał");
        wyslijGlos(p, ktory);
        nazwa = ktory;
    }

    /** false: nie ma komu tego powiedzieć. */
    boolean mow(String t, float tempo) {
        IBinder p = proces;
        if (p == null) return false;
        Parcel d = Parcel.obtain();
        try {
            d.writeString(t);
            d.writeFloat(tempo);
            d.writeInt(GlosLektora.uczucia ? 1 : 0);
            d.writeStrongBinder(odbiera);
            return p.transact(LektorProces.MOW, d, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException x) {
            return false;
        } finally {
            d.recycle();
        }
    }

    void bezGlosu() {
        nazwa = "";
        IBinder p = proces;
        if (p == null) return;
        Parcel d = Parcel.obtain();
        try {
            p.transact(LektorProces.BEZ_GLOSU, d, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException ignored) {
            // proces padł, więc głosu i tak już nie ma
        } finally {
            d.recycle();
        }
    }

    void zamknij() {
        dziala = false;
        bezGlosu();
        proces = null;
        h.post(this::rozlacz);
    }
}
