package com.reviewremote.helper;

import android.content.Context;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Set;

/** Which of the phone's voices reads which language: the one the user picked, or else a sensible one. */
final class Voices {
    /** After a voice that needs the internet failed, how long to do without those. */
    private static final long OFFLINE_MS = 5 * 60 * 1000;

    private static Map<String, String> picked;
    /** The engine that found is for, and the picked voices it has; null for one it doesn't have. */
    private static TextToSpeech engine;
    private static final Map<String, Voice> found = new HashMap<>();
    private static long offlineUntil;

    private Voices() {}

    /** The user may have picked other voices. */
    static synchronized void forget() {
        picked = null;
        found.clear();
    }

    /** Picks a voice for a language, or null to leave it to the app. */
    static void pick(Context c, String language, String voice) {
        Settings.saveVoice(c, language, voice);
        forget();
    }

    /** A voice that needs the internet couldn't speak. Returns whether another one can be tried. */
    static synchronized boolean goOffline() {
        boolean before = SystemClock.elapsedRealtime() < offlineUntil;
        offlineUntil = SystemClock.elapsedRealtime() + OFFLINE_MS;
        return !before;
    }

    /** Sets the voice for a language code. Returns false if the phone has none for it. */
    static synchronized boolean use(Context c, TextToSpeech tts, String language) {
        Voice v = picked(c, tts, language);
        if (v != null && (!v.isNetworkConnectionRequired() || SystemClock.elapsedRealtime() >= offlineUntil)
                && tts.setVoice(v) == TextToSpeech.SUCCESS) return true;
        return automatic(tts, language);
    }

    /** The voice the user picked for a language, or null if there is none or the phone no longer has it. */
    static synchronized Voice picked(Context c, TextToSpeech tts, String language) {
        if (picked == null) picked = Settings.voices(c);
        String name = picked.get(language);
        if (name == null) return null;
        if (tts != engine) found.clear();
        engine = tts;
        if (!found.containsKey(language)) {
            Voice is = null;
            for (Voice v : of(tts, language)) if (v.getName().equals(name) && installed(v)) is = v;
            found.put(language, is);
        }
        return found.get(language);
    }

    /**
     * The voice for a language when none is picked. English is the phone's own if it is set to
     * English. Spanish has a few more countries to try, as phones often have it from only one.
     */
    static boolean automatic(TextToSpeech tts, String language) {
        if (language.equals("es")) {
            if (tts.setLanguage(new Locale("es", "ES")) >= TextToSpeech.LANG_COUNTRY_AVAILABLE) return true;
            for (Voice v : of(tts, language)) {
                if (installed(v) && v.getLocale().getCountry().equals("ES") && tts.setVoice(v) == TextToSpeech.SUCCESS) return true;
            }
        }
        List<Locale> tries = new ArrayList<>();
        Locale own = Locale.getDefault();  // Austrian German before German, on an Austrian phone
        if (own.getLanguage().equals(new Locale(language).getLanguage()) && !language.equals("es")) tries.add(own);
        if (language.equals("en")) {
            tries.add(Locale.UK);
            tries.add(Locale.US);
        }
        tries.add(new Locale(language));
        for (Locale l : tries) if (tts.setLanguage(l) >= TextToSpeech.LANG_AVAILABLE) return true;
        return false;
    }

    /** All voices for a language, by country and then by name. Some speech engines have no list. */
    static List<Voice> of(TextToSpeech tts, String language) {
        List<Voice> out = new ArrayList<>();
        try {
            Set<Voice> all = tts.getVoices();
            if (all != null) for (Voice v : all) if (v != null && is(v.getLocale(), language)) out.add(v);
        } catch (RuntimeException e) {
            out.clear();
        }
        Collections.sort(out, new Comparator<Voice>() {
            @Override
            public int compare(Voice a, Voice b) {
                int by = country(a).compareTo(country(b));
                return by != 0 ? by : a.getName().compareTo(b.getName());
            }
        });
        return out;
    }

    private static boolean is(Locale l, String language) {
        if (l == null) return false;
        if (l.getLanguage().equals(new Locale(language).getLanguage())) return true;
        try {
            return l.getISO3Language().equals(new Locale(language).getISO3Language());
        } catch (MissingResourceException e) {
            return false;
        }
    }

    static boolean installed(Voice v) {
        return v.getFeatures() == null || !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
    }

    /** The voice's country in English, or "" if it has none. */
    static String country(Voice v) {
        return v.getLocale().getDisplayCountry(Locale.ENGLISH);
    }

    /**
     * What to call each voice of a language, by its own name. Engines mostly have codes for names,
     * such as "es-es-x-eea-local", so those are numbered within their country.
     */
    static Map<String, String> titles(List<Voice> all) {
        return titles(names(all), countries(all));
    }

    static Map<String, String> titles(List<String> names, List<String> countries) {
        Map<String, String> out = new HashMap<>();
        Map<String, Integer> last = new HashMap<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i), country = countries.get(i);
            if (name.matches("\\p{Lu}[\\p{L}' ]+")) {
                out.put(name, name);
            } else if (name.matches("(?i).*-language")) {
                out.put(name, "Usual voice");
            } else {
                int n = last.containsKey(country) ? last.get(country) + 1 : 1;
                last.put(country, n);
                out.put(name, "Voice " + n);
            }
        }
        return out;
    }

    private static List<String> names(List<Voice> all) {
        List<String> out = new ArrayList<>();
        for (Voice v : all) out.add(v.getName());
        return out;
    }

    private static List<String> countries(List<Voice> all) {
        List<String> out = new ArrayList<>();
        for (Voice v : all) out.add(country(v));
        return out;
    }

    // ---- languages

    static String languageName(String code) {
        return new Locale(code).getDisplayLanguage(Locale.ENGLISH);
    }

    /** The user's own language, and those of the decks that are read aloud, going by their names. */
    static Set<String> deckLanguages(Context c) {
        List<String> names = new ArrayList<>(DeckChoices.ticked(c, DeckChoices.Use.ALOUD));
        try {
            if (AnkiApi.isAllowed(c)) for (String d : DeckNames.all(c)) if (DeckChoices.includes(c, DeckChoices.Use.ALOUD, d)) names.add(d);
        } catch (RuntimeException e) {
            EventLog.add(c, "Couldn't get the deck names: " + e);
        }
        Set<String> out = new LinkedHashSet<>();
        out.add(Settings.homeLanguage(c));
        for (String d : names) {
            String code = SpokenCards.languageOfDeck(c, d);
            if (code != null) out.add(code);
        }
        return out;
    }
}
