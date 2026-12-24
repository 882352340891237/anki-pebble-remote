package com.reviewremote.tests;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The phone's text-to-speech. It writes down what it would say, and takes a while over it. */
@Implements(TextToSpeech.class)
public class FakeSpeech {
    private static final String[][] VOICES = {
        {"en-gb-x-gba-local", "en", "GB"}, {"en-us-x-sfg-local", "en", "US"}, {"en-us-x-tpf-network", "en", "US"},
        {"es-es-x-eea-local", "es", "ES"}, {"es-us-x-sfb-local", "es", "US"}, {"de-de-x-nfh-local", "de", "DE"},
        {"ja-jp-x-htm-local", "ja", "JP"}, {"fi-fi-x-afi-local", "fi", "FI"}, {"cy-gb-x-cyg-missing", "cy", "GB"},
    };
    static Transcript transcript;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Deque<String[]> queue = new ArrayDeque<>();
    private volatile boolean speaking;
    private volatile UtteranceProgressListener listener;
    private String language = "en";
    private float rate = 1;
    private float pitch = 1;

    @Implementation
    protected void __constructor__(Context context, TextToSpeech.OnInitListener listener) {
        main.postDelayed(() -> listener.onInit(TextToSpeech.SUCCESS), 50);
    }

    /** The other constructor calls this one, which would look for a speech engine. */
    @Implementation
    protected void __constructor__(Context context, TextToSpeech.OnInitListener listener, String engine, String pkg, boolean fallback) {
    }

    @Implementation
    protected int setOnUtteranceProgressListener(UtteranceProgressListener to) {
        listener = to;
        return TextToSpeech.SUCCESS;
    }

    @Implementation
    protected int speak(CharSequence text, int mode, Bundle options, String id) {
        String how = (rate == 1 ? "" : " slower") + (pitch == 1 ? "" : " higher");
        return add(mode, id, language + how + ": " + text, 40 * text.length());
    }

    @Implementation
    protected synchronized int playSilentUtterance(long ms, int mode, String id) {
        // One before anything is said is for a speaker to wake up. It depends on how long ago it last spoke, to the millisecond.
        boolean isFirst = queue.isEmpty() && !speaking;
        return add(mode, id, ms == 1 ? "(cuts off AnkiDroid's voice)" : isFirst ? null : "(" + ms + " ms pause)", ms);
    }

    private synchronized int add(int mode, String id, String what, long ms) {
        if (mode != TextToSpeech.QUEUE_ADD) queue.clear();
        if (what != null) transcript.add("voice", what);
        queue.add(new String[] {id, String.valueOf(ms)});
        if (!speaking) next();
        return TextToSpeech.SUCCESS;
    }

    private void next() {
        String[] now = queue.poll();
        speaking = now != null;
        if (now == null) return;
        main.postDelayed(() -> {
            synchronized (this) {
                if (!speaking) return;
                if (listener != null) listener.onDone(now[0]);
                next();
            }
        }, Long.parseLong(now[1]));
    }

    @Implementation
    protected synchronized int stop() {
        queue.clear();
        speaking = false;
        main.removeCallbacksAndMessages(null);
        return TextToSpeech.SUCCESS;
    }

    @Implementation
    protected void shutdown() {
        stop();
    }

    @Implementation
    protected boolean isSpeaking() {
        return speaking;
    }

    @Implementation
    protected int setLanguage(Locale to) {
        for (Voice v : getVoices()) {
            if (!v.getLocale().getLanguage().equals(to.getLanguage()) || v.getName().endsWith("missing")) continue;
            boolean country = to.getCountry().isEmpty() || v.getLocale().getCountry().equals(to.getCountry());
            language = to.toLanguageTag();
            return country ? TextToSpeech.LANG_COUNTRY_AVAILABLE : TextToSpeech.LANG_AVAILABLE;
        }
        return TextToSpeech.LANG_NOT_SUPPORTED;
    }

    @Implementation
    protected int setVoice(Voice voice) {
        language = voice.getName();
        return TextToSpeech.SUCCESS;
    }

    @Implementation
    protected Set<Voice> getVoices() {
        Set<Voice> out = new LinkedHashSet<>();
        for (String[] v : VOICES) {
            Set<String> features = v[0].endsWith("missing")
                    ? Collections.singleton(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) : Collections.emptySet();
            out.add(new Voice(v[0], new Locale(v[1], v[2]), Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL,
                    v[0].endsWith("network"), features));
        }
        return out;
    }

    @Implementation
    protected int isLanguageAvailable(Locale locale) {
        for (Voice v : getVoices()) if (v.getLocale().getLanguage().equals(locale.getLanguage())) return TextToSpeech.LANG_AVAILABLE;
        return TextToSpeech.LANG_NOT_SUPPORTED;
    }

    @Implementation
    protected int setSpeechRate(float to) {
        rate = to;
        return TextToSpeech.SUCCESS;
    }

    @Implementation
    protected int setPitch(float to) {
        pitch = to;
        return TextToSpeech.SUCCESS;
    }

    @Implementation
    protected int setAudioAttributes(android.media.AudioAttributes attributes) {
        return TextToSpeech.SUCCESS;
    }

    @Implementation
    protected String getDefaultEngine() {
        return "com.google.android.tts";
    }

    @Implementation
    protected List<TextToSpeech.EngineInfo> getEngines() {
        TextToSpeech.EngineInfo engine = new TextToSpeech.EngineInfo();
        engine.name = getDefaultEngine();
        engine.label = "Speech Services by Google";
        return Collections.singletonList(engine);
    }
}
