package pl.ciastek;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Drugie, dokładniejsze słuchanie. Dostaje nagranie zdania skierowanego do Ciastka i oddaje tekst z rozpoznawania
 * wbudowanego w telefon (zwykle Google). Wymaga Androida 13, bo dopiero on przyjmuje gotowe nagranie zamiast mikrofonu.
 */
final class Rozpoznawanie {
    private final Context c;
    private final Handler h = new Handler(Looper.getMainLooper());
    private int sposob, bledy;                  // 0 = zwykłe, 1 = takie, które działa w telefonie, 2 = żadne nie działa
    private long znowu;

    Rozpoznawanie(Context c) { this.c = c; }

    /** Tekst z nagrania WAV 16 kHz albo "", gdy się nie udało. */
    /** vosk = co usłyszał mały model, albo null, gdy nic (wtedy nie ma z czym porównać). */
    String popraw(byte[] wav, String vosk) {
        if (Build.VERSION.SDK_INT < 33 || wav == null || wav.length < 6000) return "";
        if (sposob >= 2) {
            if (SystemClock.elapsedRealtime() < znowu) return "";
            sposob = bledy = 0;
        }
        long start = SystemClock.elapsedRealtime();
        String t = zapytaj(wav, sposob == 1);
        if (!t.isEmpty() && (vosk == null || Tekst.toSamo(vosk, t))) {
            bledy = 0;
            Dziennik.pisz("Dokładniej: " + t + " (" + (SystemClock.elapsedRealtime() - start) + " ms)");
            return t;
        }
        if (!t.isEmpty()) Dziennik.pisz("Dokładniejsze rozpoznawanie usłyszało coś zupełnie innego, więc pomijam");
        if (++bledy >= 2) {
            bledy = 0;
            sposob++;
            znowu = SystemClock.elapsedRealtime() + 1_800_000;
            Dziennik.pisz("Dokładniejsze rozpoznawanie: " + (sposob == 1 ? "próbuję innego sposobu" : "nie działa na tym telefonie, wrócę za pół godziny"));
        }
        return "";
    }

    @TargetApi(33)
    private String zapytaj(byte[] wav, boolean wTelefonie) {
        final String[] wynik = {""};
        final CountDownLatch gotowe = new CountDownLatch(1);
        final SpeechRecognizer[] r = {null};
        final ParcelFileDescriptor[] rura;
        try {
            rura = ParcelFileDescriptor.createPipe();
        } catch (IOException e) {
            return "";
        }
        h.post(() -> {
            try {
                if (wTelefonie ? !SpeechRecognizer.isOnDeviceRecognitionAvailable(c) : !SpeechRecognizer.isRecognitionAvailable(c)) {
                    Dziennik.pisz("Telefon nie ma takiego rozpoznawania mowy");
                    gotowe.countDown();
                    return;
                }
                r[0] = wTelefonie ? SpeechRecognizer.createOnDeviceSpeechRecognizer(c) : SpeechRecognizer.createSpeechRecognizer(c);
                r[0].setRecognitionListener(new Sluchacz(wynik, gotowe));
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pl-PL")
                        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                        .putExtra(RecognizerIntent.EXTRA_MASK_OFFENSIVE_WORDS, false)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, rura[0])
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Sluch.HZ)
                        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                        .putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, new ArrayList<>(Arrays.asList(
                                "Ciastek", "TikTok", "YouTube", "Snapchat", "Instagram", "Messenger", "zerknij na ekran", "idź spać", "włącz się", "zesraj się")));
                r[0].startListening(i);
            } catch (RuntimeException e) {
                Dziennik.pisz("Dokładniejsze rozpoznawanie: " + e);
                gotowe.countDown();
            }
        });
        Thread pisze = new Thread(() -> {
            try (OutputStream o = new ParcelFileDescriptor.AutoCloseOutputStream(rura[1])) {
                o.write(wav, 44, wav.length - 44);
                o.write(new byte[Sluch.HZ]);                            // pół sekundy ciszy na koniec
            } catch (IOException ignored) {
                // rozpoznawanie skończyło wcześniej
            }
        }, "nagranie");
        pisze.start();
        try {
            if (!gotowe.await(4500, TimeUnit.MILLISECONDS)) Dziennik.pisz("Dokładniejsze rozpoznawanie nie zdążyło");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        h.post(() -> {
            if (r[0] != null) r[0].destroy();
            try { rura[0].close(); } catch (IOException ignored) { /* już zamknięte */ }
        });
        synchronized (wynik) {
            return wynik[0];
        }
    }

    private static final class Sluchacz implements RecognitionListener {
        private final String[] wynik;
        private final CountDownLatch gotowe;
        Sluchacz(String[] wynik, CountDownLatch gotowe) {
            this.wynik = wynik;
            this.gotowe = gotowe;
        }
        private void wez(Bundle b) {
            ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l != null && !l.isEmpty() && l.get(0) != null && !l.get(0).trim().isEmpty()) synchronized (wynik) {
                wynik[0] = l.get(0).trim();
            }
        }
        @Override public void onResults(Bundle b) {
            wez(b);
            gotowe.countDown();
        }
        @Override public void onError(int kod) {
            Dziennik.pisz("Dokładniejsze rozpoznawanie, błąd " + kod);
            gotowe.countDown();
        }
        @Override public void onReadyForSpeech(Bundle b) { }
        @Override public void onBeginningOfSpeech() { }
        @Override public void onRmsChanged(float v) { }
        @Override public void onBufferReceived(byte[] b) { }
        @Override public void onEndOfSpeech() { }
        @Override public void onPartialResults(Bundle b) { }
        @Override public void onEvent(int typ, Bundle b) { }
    }
}
