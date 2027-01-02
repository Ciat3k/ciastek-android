package pl.ciastek;

import android.app.Service;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.media.AudioAttributes;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.MlKit;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Czytnik napisów i głos lektora w osobnym procesie. Gdy któraś z tych bibliotek się wywróci, ginie tylko ten proces,
 * a Ciastek i patrzenie na ekran działają dalej. Rozmawia z nim {@link PomocnikLektora}.
 */
public final class LektorProces extends Service {
    static final int CZYTAJ = 1, GLOS = 2, MOW = 3, BEZ_GLOSU = 4, KONIEC_KWESTII = 1;

    private TextRecognizer czytnik;
    private GlosLektora glos;

    @Override public void onCreate() {
        super.onCreate();
        Dziennik.otworz(this);
        try {
            MlKit.initialize(this);                                  // samo włącza się tylko w głównym procesie
        } catch (IllegalStateException ignored) { /* już włączone */ }
        czytnik = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    }

    @Override public IBinder onBind(Intent i) { return laczy; }

    @Override public void onDestroy() {
        bezGlosu();
        czytnik.close();
        super.onDestroy();
    }

    private synchronized void bezGlosu() {
        if (glos != null) glos.zamknij();
        glos = null;
    }

    private final Binder laczy = new Binder() {
        @Override protected boolean onTransact(int co, Parcel d, Parcel o, int flagi) throws RemoteException {
            if (co < CZYTAJ || co > BEZ_GLOSU) return super.onTransact(co, d, o, flagi);
            if (Binder.getCallingUid() != Process.myUid()) return false;
            try {
                switch (co) {
                    case CZYTAJ: {
                        List<Napisy.Linia> l = czytaj(Bitmap.CREATOR.createFromParcel(d));
                        o.writeNoException();
                        o.writeInt(l.size());
                        for (Napisy.Linia x : l) {
                            o.writeString(x.tekst);
                            o.writeInt(x.x);
                            o.writeInt(x.y);
                            o.writeInt(x.wys);
                            o.writeInt(x.szer);
                            o.writeInt(x.dziura ? 1 : 0);
                        }
                        return true;
                    }
                    case GLOS:
                        wczytaj(d.readString(), d.readStrongBinder());
                        o.writeNoException();
                        return true;
                    case MOW: {
                        String t = d.readString();
                        float tempo = d.readFloat();
                        GlosLektora.uczucia = d.readInt() == 1;
                        IBinder kto = d.readStrongBinder();
                        GlosLektora g;
                        synchronized (LektorProces.this) { g = glos; }
                        if (g != null) g.mow(t, tempo);
                        else koniecKwestii(kto);
                        return true;
                    }
                    default:
                        bezGlosu();
                        return true;
                }
            } catch (Exception | LinkageError x) {
                Dziennik.pisz("Proces lektora: " + x);
                if (co != CZYTAJ && co != GLOS) return true;
                o.setDataPosition(0);
                o.writeException(new IllegalStateException(String.valueOf(x)));
                return true;
            }
        }
    };

    private static void koniecKwestii(IBinder kto) {
        Parcel p = Parcel.obtain();
        try {
            kto.transact(KONIEC_KWESTII, p, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException ignored) {
            // główny proces już zniknął
        } finally {
            p.recycle();
        }
    }

    private void wczytaj(String nazwa, IBinder kto) {
        GlosLektora g = new GlosLektora(this, nazwa, glosno(), () -> koniecKwestii(kto)), stary;
        synchronized (this) {
            stary = glos;
            glos = g;
        }
        if (stary != null) stary.zamknij();
    }

    static AudioAttributes glosno() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    }

    private List<Napisy.Linia> czytaj(Bitmap b) throws Exception {
        Task<Text> praca = czytnik.process(InputImage.fromBitmap(b, 0));
        praca.addOnCompleteListener(Runnable::run, x -> b.recycle());        // nigdy wcześniej, bo czytnik mógłby jeszcze patrzeć na to zdjęcie
        List<Napisy.Linia> linie = new ArrayList<>();
        for (Text.TextBlock blok : Tasks.await(praca, 5, TimeUnit.SECONDS).getTextBlocks()) for (Text.Line l : blok.getLines()) {
            Rect r = l.getBoundingBox();
            if (r == null || Math.abs(l.getAngle()) >= 4) continue;
            boolean dziura = false;
            Rect p = null;
            for (Text.Element x : l.getElements()) {
                Rect q = x.getBoundingBox();
                dziura |= p != null && q != null && q.left - p.right > r.height() * 1.1;
                p = q;
            }
            linie.add(new Napisy.Linia(l.getText(), r.left, r.top, r.height(), r.width(), dziura));
        }
        return linie;
    }
}
