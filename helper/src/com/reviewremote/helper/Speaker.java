package com.reviewremote.helper;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings.Secure;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.Locale;

/**
 * Says texts with the phone's text-to-speech, around everything else that makes a sound: music, calls, AnkiDroid's own
 * voice, and speakers that take a moment to wake up.
 *
 * Works under its owner's lock: call it only while holding that. Android calls back on threads of its own, so those
 * callbacks take the lock first.
 */
final class Speaker {
    /** What the owner wants to know. Called without the lock. */
    interface Listener {
        /** A text that was said to be the last one is over. */
        void onLastSaid();

        /** The phone has no voice that works. */
        void onNoVoice();

        /** A call has come in, and stopped the reading. */
        void onCall();
    }

    /** A speaker is kept awake this long after speech. */
    private static final long KEEP_AWAKE_MS = 30 * 1000;
    /** Spoke this recently: the speaker is still awake. */
    private static final long STILL_AWAKE_MS = 3 * 1000;
    private static final int SAMPLE_RATE = 44100;
    /**
     * TextToSpeech.QUEUE_DESTROY, which isn't in Android's documentation: like QUEUE_FLUSH, but also drops what other
     * apps have asked the speech engine to say. If a phone doesn't know it, AnkiDroid's voice is heard as well. It
     * doesn't stop recordings.
     */
    private static final int QUEUE_DESTROY = 2;
    /** AnkiDroid goes on to its next text within this time after one is cut off. */
    private static final long CUT_AGAIN_MS = 400;
    /** Names for what the engine is given to say. The last one of a text also has the text's number behind it. */
    private static final String PART = "part", LAST_PART = "last#", LAST_PART_OF_ALL = "last-stop#";

    private final Context context;
    private final Object lock;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());

    private TextToSpeech engine;
    private boolean isReady;
    /** The latest text, whether nothing comes after it, and how many there were: tells its end from that of one it replaced. */
    private String text;
    private boolean isLastText;
    private int textNumber;
    /** The text was asked for before the engine was ready. */
    private boolean isWaiting;
    private boolean isRestarted, isStressed;

    /** AnkiDroid is reading this side too, and this voice replaces that. */
    private boolean replacesAnkiDroid;

    private AudioFocusRequest focus;
    private volatile boolean isFocusLost;
    private boolean isOverMusic;
    /** Plays while a speaker is kept awake. */
    private AudioTrack silence;
    private long awakeAt, spokeAt;

    Speaker(Context context, Object lock, Listener listener) {
        this.context = context;
        this.lock = lock;
        this.listener = listener;
    }

    /** Gets the voice ready, which takes a moment. Does nothing if it is. */
    void start() {
        if (engine != null) return;
        isReady = false;
        isStressed = false;
        engine = new TextToSpeech(context, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                started(status == TextToSpeech.SUCCESS);
            }
        });
        engine.setAudioAttributes(speechAttributes());
        engine.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
            }

            @Override
            public void onDone(String id) {
                partEnded(id);
            }

            @Override
            public void onError(String id) {
                partEnded(id);
            }

            @Override
            public void onError(String id, int error) {
                if (error == TextToSpeech.ERROR_NETWORK || error == TextToSpeech.ERROR_NETWORK_TIMEOUT) sayAgainOffline();
                else partEnded(id);
            }
        });
    }

    private void started(boolean worked) {
        if (!worked) {
            listener.onNoVoice();
            return;
        }
        synchronized (lock) {
            if (engine == null) return;
            isReady = true;
            if (isWaiting) say(text, isLastText);
        }
    }

    /** Lets go of the voice, and of the sound. */
    void release() {
        if (engine != null) {
            engine.stop();
            engine.shutdown();
        }
        engine = null;
        isReady = false;
        isWaiting = false;
        main.removeCallbacks(cutOffAgain);
        letSleep();
    }

    /** Stops what is being said, and gives the sound back to other apps. */
    void hush() {
        isWaiting = false;
        if (engine != null) engine.stop();
        letSleep();
    }

    boolean isSpeaking() {
        TextToSpeech now = engine;  // also asked without the lock
        return now != null && now.isSpeaking();
    }

    void setReplacesAnkiDroid(boolean replaces) {
        replacesAnkiDroid = replaces;
    }

    /** Something else was just played, so the speaker is awake. */
    void heardOther() {
        spokeAt = SystemClock.elapsedRealtime();
    }

    // ---- speaking

    /**
     * Speaks "en:Hello|es+:Hola|p:300": parts in a language (its code; "+" is stressed), and pauses in milliseconds.
     * Replaces whatever is being said. isLast: nothing comes after it, see {@link Listener#onLastSaid}.
     */
    void say(String text, boolean isLast) {
        main.removeCallbacks(cutOffAgain);
        textNumber++;
        this.text = text;
        isLastText = isLast;
        isWaiting = false;
        if (isReady) engine.stop();
        if (Settings.isMuted(context)) return;  // not a sound, and the music is left alone
        if (!takeFocus()) {
            log("quiet during a call");  // Replay reads the card afterwards
            return;
        }
        wakeSpeaker();
        CarDisplay.reading(context, true);
        if (!isReady) {
            isWaiting = true;
            return;
        }
        if (replacesAnkiDroid) cutOffAnkiDroid();
        long lead = awakeAt - SystemClock.elapsedRealtime();
        if (lead > 0) engine.playSilentUtterance(lead, TextToSpeech.QUEUE_ADD, PART);
        String[] parts = text.split("\\|");
        for (int i = 0; i < parts.length; i++) {
            String id = i < parts.length - 1 ? PART : (isLast ? LAST_PART_OF_ALL : LAST_PART) + textNumber;
            if (!sayPart(parts[i], id) && !isRestarted) {
                // Android sometimes stops the speech engine in a long session: start it again, once.
                log("the voice had stopped, starting it again");
                isRestarted = true;
                engine.shutdown();
                engine = null;
                start();
                isWaiting = true;
                return;
            }
        }
        isRestarted = false;
    }

    /** Returns false if the engine didn't take it. */
    private boolean sayPart(String part, String id) {
        int colon = part.indexOf(':');
        String language = part.substring(0, colon), words = part.substring(colon + 1);
        if (language.equals("p")) {
            engine.playSilentUtterance(Long.parseLong(words), TextToSpeech.QUEUE_ADD, id);
            return true;
        }
        boolean isStressed = language.endsWith("+");
        if (isStressed) language = language.substring(0, language.length() - 1);
        setStressed(isStressed);
        // Android refuses longer texts altogether.
        words = words.substring(0, Math.min(words.length(), TextToSpeech.getMaxSpeechInputLength()));
        if (language.equals("mi") && !Voices.use(context, engine, language)) {
            // No voice for it: a Spanish one has nearly the same vowels.
            language = "es";
            words = spelledForSpanish(words);
        }
        if (!Voices.use(context, engine, language)) {
            log("no " + new Locale(language).getDisplayLanguage(Locale.ENGLISH) + " voice on this phone, so the one for your own language is used");
            if (!Voices.use(context, engine, Settings.homeLanguage(context))) Voices.use(context, engine, "en");
        }
        return engine.speak(words, TextToSpeech.QUEUE_ADD, new Bundle(), id) != TextToSpeech.ERROR;
    }

    /** Text in "mi" spelled so that a Spanish voice says it about right. */
    static String spelledForSpanish(String text) {
        return text.toLowerCase(Locale.ROOT).replace("wh", "f").replace("h", "j").replace("w", "u")
                .replace('ā', 'a').replace('ē', 'e').replace('ī', 'i').replace('ō', 'o').replace('ū', 'u');
    }

    /** A stressed word is a little slower and higher. This works with every speech engine. */
    private void setStressed(boolean stressed) {
        if (stressed == isStressed) return;
        isStressed = stressed;
        // There is no way back to "the phone's own settings", so look those up.
        engine.setSpeechRate(phoneSetting(Secure.TTS_DEFAULT_RATE) * (stressed ? 0.8f : 1));
        engine.setPitch(phoneSetting(Secure.TTS_DEFAULT_PITCH) * (stressed ? 1.25f : 1));
    }

    private float phoneSetting(String name) {
        return Secure.getInt(context.getContentResolver(), name, 100) / 100f;
    }

    private void partEnded(final String id) {
        if (id.equals(PART) || !id.startsWith(LAST_PART) && !id.startsWith(LAST_PART_OF_ALL)) return;
        // Not on the engine's thread: the lock can be held for a while, by a call to AnkiDroid.
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean isNewest;
                synchronized (lock) {
                    isNewest = id.endsWith("#" + textNumber);
                    if (engine != null && isNewest) textEnded();
                }
                // Not if something newer is to be said, such as the card again after an Undo.
                if (isNewest && id.startsWith(LAST_PART_OF_ALL)) listener.onLastSaid();
            }
        }).start();
    }

    private void textEnded() {
        spokeAt = SystemClock.elapsedRealtime();
        if (replacesAnkiDroid) {
            cutOffAnkiDroid();
            main.removeCallbacks(cutOffAgain);
            main.postDelayed(cutOffAgain, CUT_AGAIN_MS);
        }
        // Music comes straight back. Otherwise the speaker stays awake for the next side.
        main.removeCallbacks(sleep);
        if (isOverMusic) letSleep();
        else main.postDelayed(sleep, KEEP_AWAKE_MS);
    }

    /** The picked voice needs the internet and there is none: says it all again with another voice. */
    private void sayAgainOffline() {
        final int failed = textNumber;
        new Thread(new Runnable() {
            @Override
            public void run() {
                synchronized (lock) {
                    if (engine == null || failed != textNumber || text == null) return;
                    if (!Voices.goOffline()) {
                        partEnded(LAST_PART + textNumber);
                        return;
                    }
                    log("the voice you picked needs the internet, so another one is used");
                    say(text, isLastText);
                }
            }
        }).start();
    }

    // ---- AnkiDroid's own text-to-speech

    private void cutOffAnkiDroid() {
        if (engine != null && isReady) engine.playSilentUtterance(1, QUEUE_DESTROY, "cut");
    }

    /** AnkiDroid goes on to the next text-to-speech on the card when one is cut. */
    private final Runnable cutOffAgain = new Runnable() {
        @Override
        public void run() {
            synchronized (lock) {
                if (replacesAnkiDroid) cutOffAnkiDroid();
            }
        }
    };

    // ---- cars and Bluetooth speakers

    /**
     * Android Auto and Bluetooth speakers need a moment to wake up, and would swallow the first word. So near-silence is
     * played before speech, and on for a while so that the next side can start at once. (Pauses made by the speech engine
     * don't count: it plays nothing during those.)
     */
    private void wakeSpeaker() {
        main.removeCallbacks(sleep);
        int lead = Settings.LEAD_TIMES[Settings.leadTime(context)];
        if (silence != null || lead == 0) return;
        long now = SystemClock.elapsedRealtime();
        awakeAt = now - spokeAt < STILL_AWAKE_MS ? now : now + lead;
        try {
            short[] samples = new short[SAMPLE_RATE];  // one second, repeated
            // Not quite silent, as some speakers switch off when they get nothing at all.
            for (int i = 0; i < samples.length; i++) samples[i] = (short) (i / 50 % 2);
            silence = new AudioTrack.Builder().setAudioAttributes(speechAttributes())
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(samples.length * 2).build();
            silence.write(samples, 0, samples.length);
            silence.setLoopPoints(0, samples.length, -1);
            silence.play();
        } catch (RuntimeException e) {
            log("couldn't play silence before the voice: " + e);
        }
    }

    /** Ends the silence and gives the sound back to other apps. */
    private void letSleep() {
        main.removeCallbacks(sleep);
        if (silence != null) {
            try {
                silence.release();
            } catch (RuntimeException ignored) {
                // nothing to do
            }
        }
        silence = null;
        dropFocus();
    }

    private final Runnable sleep = new Runnable() {
        @Override
        public void run() {
            synchronized (lock) {
                letSleep();
            }
        }
    };

    private static AudioAttributes speechAttributes() {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
    }

    // ---- music and calls

    private AudioManager audioManager() {
        return (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }

    /** Turns music down while a card is read. Returns false during a call. */
    private boolean takeFocus() {
        if (focus != null && !isFocusLost) return true;
        isOverMusic = silence == null && audioManager().isMusicActive();
        isFocusLost = false;
        // Asking for quieter music when there is none can leave Android Auto silent, so ask for all of it.
        focus = new AudioFocusRequest.Builder(isOverMusic ? AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                : AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(speechAttributes())
                .setOnAudioFocusChangeListener(new AudioManager.OnAudioFocusChangeListener() {
                    @Override
                    public void onAudioFocusChange(int change) {
                        // Another app started playing for good, so ask again next time.
                        if (change == AudioManager.AUDIOFOCUS_LOSS) isFocusLost = true;
                        if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) main.postDelayed(hushForCall, 300);
                    }
                }).build();
        if (audioManager().requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_FAILED) return true;
        focus = null;
        return false;
    }

    private void dropFocus() {
        if (focus != null) audioManager().abandonAudioFocusRequest(focus);
        focus = null;
    }

    /** The phone rings while a card is read: stops. Other short sounds don't stop it. */
    private final Runnable hushForCall = new Runnable() {
        @Override
        public void run() {
            if (audioManager().getMode() == AudioManager.MODE_NORMAL) return;
            synchronized (lock) {
                log("quiet during a call");
                hush();
            }
            listener.onCall();
        }
    };

    private void log(String line) {
        EventLog.add(context, ReviewSession.LOG_NAME + line);
    }
}
