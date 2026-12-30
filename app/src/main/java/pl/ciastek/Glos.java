package pl.ciastek;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.audiofx.LoudnessEnhancer;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.List;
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
    /** Odpowiada bardzo cicho, bo użytkownik szepcze. */
    volatile boolean szeptem;
    private final int sesja;
    private LoudnessEnhancer wzmacniacz;
    private String ustawiony = "";

    Glos(Context c, Ustawienia u, Sluchacz sluchacz) {
        this.u = u;
        this.sluchacz = sluchacz;
        sesja = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).generateAudioSessionId();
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

    /** Polskie głosy, które działają bez internetu, zawsze w tej samej kolejności. */
    List<Voice> glosy() {
        List<Voice> l = new ArrayList<>();
        try {
            Set<Voice> wszystkie = tts != null ? tts.getVoices() : null;
            if (wszystkie != null) for (Voice v : wszystkie)
                if (v.getLocale().getLanguage().equals("pl") && !v.isNetworkConnectionRequired()
                        && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) l.add(v);
        } catch (RuntimeException e) {
            Dziennik.pisz("Lista głosów: " + e);
        }
        l.sort((a, b) -> a.getName().compareTo(b.getName()));
        return l;
    }

    /** Głos wybrany w aplikacji, a gdy żadnego nie wybrano, najładniejszy. */
    private void wybierzGlos() {
        ustawiony = u.glos();
        Voice najlepszy = null;
        for (Voice v : glosy()) {
            if (v.getName().equals(ustawiony)) {
                najlepszy = v;
                break;
            }
            if (najlepszy == null || v.getQuality() > najlepszy.getQuality()) najlepszy = v;
        }
        if (najlepszy != null) tts.setVoice(najlepszy);
    }

    /** Przełącza na kolejny głos i mówi nim próbkę. Zwraca opis, np. "Głos 2 z 5". */
    String nastepny() {
        List<Voice> l = glosy();
        if (!gotowy || l.isEmpty()) return "Nie widzę polskich głosów w telefonie";
        Voice teraz = tts.getVoice();
        int nr = -1;
        for (int i = 0; i < l.size(); i++) if (teraz != null && l.get(i).getName().equals(teraz.getName())) nr = i;
        nr = (nr + 1) % l.size();
        u.ustaw("glos", l.get(nr).getName());
        probka();
        return "Głos " + (nr + 1) + " z " + l.size();
    }

    void probka() {
        cicho();
        mow("Cześć, tu Ciastek! Czy taki głos Ci pasuje?");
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
        if (!u.glos().equals(ustawiony)) wybierzGlos();              // zmieniony w aplikacji
        float tempo = u.tempo() / 100f, wysokosc = u.wysokosc() / 100f;
        if (u.charakter().equals("szalony")) { tempo *= 1.15f; wysokosc *= 1.2f; }
        tts.setSpeechRate(tempo);
        tts.setPitch(wysokosc);
        wKolejce.incrementAndGet();
        if (tts.speak(tekst, TextToSpeech.QUEUE_ADD, glosnosc(), "c" + nr++) != TextToSpeech.SUCCESS) koniecJednego();
    }

    /** Mówi w innym języku, a potem wraca do swojego głosu. */
    void mowJezykiem(String tekst, java.util.Locale jezyk) {
        if (!gotowy || tekst.trim().isEmpty()) return;
        if (tts.setLanguage(jezyk) < TextToSpeech.LANG_AVAILABLE) Dziennik.pisz("Brak głosu dla języka " + jezyk + ", pobierz go w ustawieniach syntezy mowy");
        tts.setSpeechRate(1);
        tts.setPitch(1);
        wKolejce.incrementAndGet();
        if (tts.speak(tekst, TextToSpeech.QUEUE_ADD, glosnosc(), "c" + nr++) != TextToSpeech.SUCCESS) koniecJednego();
        ustawiony = "-";                                             // następne zwykłe zdanie wybierze głos od nowa
    }

    /** Głośność tylko dla jego głosu. Multimediów nie rusza. */
    private Bundle glosnosc() {
        int g = szeptem ? Math.max(5, Math.min(100, u.glosnosc()) / 4) : u.noc() ? Math.max(8, u.glosnosc() * 2 / 5) : u.glosnosc();
        Bundle b = new Bundle();
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, Math.min(1f, g / 100f));
        if (sesja > 0) b.putInt(TextToSpeech.Engine.KEY_PARAM_SESSION_ID, sesja);
        try {
            if (g > 100 && wzmacniacz == null && sesja > 0) wzmacniacz = new LoudnessEnhancer(sesja);
            if (wzmacniacz != null) {
                wzmacniacz.setTargetGain(g > 100 ? (int) Math.round(2000 * Math.log10(g / 100.0)) : 0);
                wzmacniacz.setEnabled(g > 100);
            }
        } catch (RuntimeException e) {
            Dziennik.pisz("Podgłaśnianie nie działa: " + e);
        }
        return b;
    }

    /** Ile zdań czeka albo właśnie leci. */
    int ile() { return wKolejce.get(); }

    boolean mowi() { return wKolejce.get() > 0; }

    void cicho() {
        wKolejce.set(0);
        if (gotowy) tts.stop();
        sluchacz.mowi(false);
    }

    void zamknij() {
        if (tts != null) tts.shutdown();
        if (wzmacniacz != null) wzmacniacz.release();
    }
}
