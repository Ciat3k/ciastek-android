package pl.ciastek;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Głos z telefonu (synteza mowy Androida), darmowy i działający bez internetu. */
final class Glos {
    interface Sluchacz { void mowi(boolean tak); }

    private TextToSpeech tts;
    private volatile boolean gotowy;
    private final AtomicInteger wKolejce = new AtomicInteger();
    private final Sluchacz sluchacz;
    private final Ustawienia u;
    private int nr;

    Glos(Context c, Ustawienia u, Sluchacz sluchacz) {
        this.u = u;
        this.sluchacz = sluchacz;
        tts = new TextToSpeech(c, stan -> {
            if (stan != TextToSpeech.SUCCESS) {
                Dziennik.pisz("Synteza mowy nie działa, kod " + stan);
                return;
            }
            int jezyk = tts.setLanguage(Tekst.PL);
            if (jezyk < TextToSpeech.LANG_AVAILABLE) Dziennik.pisz("Brak polskiego głosu, zainstaluj go w ustawieniach telefonu");
            wybierzGlos();
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { sluchacz.mowi(true); }
                @Override public void onDone(String id) { koniecJednego(); }
                @Override public void onError(String id) { koniecJednego(); }
                @Override public void onError(String id, int kod) { koniecJednego(); }
            });
            gotowy = true;
        });
    }

    /** Najładniejszy polski głos, który działa bez internetu. */
    private void wybierzGlos() {
        try {
            Set<Voice> glosy = tts.getVoices();
            if (glosy == null) return;
            Voice najlepszy = null;
            for (Voice v : glosy) {
                if (!v.getLocale().getLanguage().equals("pl") || v.isNetworkConnectionRequired()
                        || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (najlepszy == null || v.getQuality() > najlepszy.getQuality()) najlepszy = v;
            }
            if (najlepszy != null) tts.setVoice(najlepszy);
        } catch (RuntimeException e) {
            Dziennik.pisz("Wybór głosu: " + e);
        }
    }

    private void koniecJednego() {
        if (wKolejce.decrementAndGet() <= 0) {
            wKolejce.set(0);
            sluchacz.mowi(false);
        }
    }

    /** Dokłada zdanie do kolejki. */
    void mow(String tekst) {
        if (!gotowy || tekst.trim().isEmpty()) return;
        float tempo = u.tempo() / 100f, wysokosc = u.wysokosc() / 100f;
        if (u.charakter().equals("szalony")) { tempo *= 1.15f; wysokosc *= 1.2f; }
        tts.setSpeechRate(tempo);
        tts.setPitch(wysokosc);
        wKolejce.incrementAndGet();
        if (tts.speak(tekst, TextToSpeech.QUEUE_ADD, new Bundle(), "c" + nr++) != TextToSpeech.SUCCESS) koniecJednego();
    }

    boolean mowi() { return wKolejce.get() > 0; }

    void cicho() {
        wKolejce.set(0);
        if (gotowy) tts.stop();
        sluchacz.mowi(false);
    }

    void zamknij() {
        if (tts != null) tts.shutdown();
    }
}
