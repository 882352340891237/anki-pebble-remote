package com.reviewremote.helper;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;


import java.text.DateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which voices the decks need and whether the phone has them, and a page for each language to pick one. This app has no
 * internet permission, so it can't download a voice itself: it opens the phone's own screens for that.
 */
public class VoicesActivity extends Page {
    /** The page for one language comes with its code. The page without it lists the languages. */
    private static final String LANGUAGE = "language";

    /** The language of the page, or null. */
    private String language;
    private TextToSpeech testVoice;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        language = getIntent().getStringExtra(LANGUAGE);
        frame(language == null ? "Voices" : Voices.languageName(language), true);
    }

    @Override
    void build() {
        if (language == null) voices();
        else voice();
    }

    // ------------------------------------------------------------------ all languages

    /** Rows of the voices page, one per language, filled in once the phone's speech engine answers. */
    private final Map<String, Row> voiceRows = new LinkedHashMap<>();
    private Row engineRow;

    /**
     * Which voices the decks need and whether the phone has them. This app has no internet permission,
     * so it can't download a voice itself: it opens the phone's own screens for that.
     */
    private void voices() {
        group("Speech engine");
        engineRow = row("Checking\u2026", "Tap to open the phone's Text-to-speech settings").tap(new Runnable() {
            @Override
            public void run() {
                ttsSettings();
            }
        });
        group("Your languages");
        for (final String code : Voices.deckLanguages(this)) {
            Row r = row(Voices.languageName(code), "Checking\u2026").arrow();
            r.tap(new Runnable() {
                @Override
                public void run() {
                    startActivity(new Intent(VoicesActivity.this, VoicesActivity.class).putExtra(LANGUAGE, code));
                }
            });
            voiceRows.put(code, r);
        }
        note("Your own language, and the languages of the decks you read aloud, going by their names. Tap one to hear its voices "
                + "and pick one.");
        button("Download voices", true, new Runnable() {
            @Override
            public void run() {
                getVoice();
            }
        });
        button("Text-to-speech settings", false, new Runnable() {
            @Override
            public void run() {
                ttsSettings();
            }
        });
        card("How to get a voice", "1. Tap Download voices. It opens the speech engine's own list of voices. If nothing "
                + "opens, tap Text-to-speech settings, then the gear beside the engine, then Install voice data.\n"
                + "2. Tap the language, and the download arrow beside the voice you want. Some list several voices per "
                + "language or country, such as Spanish (Spain) and Spanish (United States).\n"
                + "3. Wait for it to finish, on Wi-Fi if you like. Come back here, tap the language and pick it.\n\n"
                + "On most phones Text-to-speech is under Settings > Accessibility, or Settings > System > Languages. "
                + "Samsung phones have Samsung's engine first: Google's can be picked as the preferred engine there.");
        card("Other speech engines", "Any engine that works with Android will do. Install it, pick it as the preferred "
                + "engine in Text-to-speech settings, and download its voices in its own app.\n\n"
                + "\u2022 Speech Services by Google: on most phones already. Good voices for many languages, offline once downloaded.\n"
                + "\u2022 RHVoice: free and open source, offline. Fewer languages.\n\n"
                + "An engine that needs an API key takes it in its own app. Online engines may send the card's text to their maker.");
        button("Speech Services by Google", false, new Runnable() {
            @Override
            public void run() {
                store("com.google.android.tts");
            }
        });
        button("RHVoice", false, new Runnable() {
            @Override
            public void run() {
                store("com.github.olga_yakovleva.rhvoice.android");
            }
        });
    }

    /** Starts the speech engine, and fills in the page once it answers. */
    private void lookForVoices() {
        if (testVoice != null) testVoice.shutdown();
        testVoice = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(final int status) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (testVoice == null) return;
                        if (language == null) showVoices(status);
                        else listVoices(status);
                    }
                });
            }
        });
    }

    private void showVoices(int status) {
        if (status != TextToSpeech.SUCCESS) {
            engineRow.title.setText("Text-to-speech didn't start");
            for (Row r : voiceRows.values()) r.below("Unknown");
            return;
        }
        String engine = testVoice.getDefaultEngine();
        String name = engine;
        try {
            name = String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(engine, 0)));
        } catch (Exception e) {
            // keep the package name
        }
        engineRow.title.setText(name == null ? "None set" : name);
        for (Map.Entry<String, Row> e : voiceRows.entrySet()) e.getValue().below(voiceState(e.getKey()));
    }

    /** The voice picked for a language, or whether there is one at all. */
    private String voiceState(String code) {
        List<Voice> all = Voices.of(testVoice, code);
        String name = Settings.voices(this).get(code);
        Voice picked = Voices.picked(this, testVoice, code);
        if (picked != null) return title(picked, all);
        String gone = name == null ? "" : "\u2717 The voice you picked isn't on this phone. ";
        if (Voices.automatic(testVoice, code)) {
            Voice v = now();
            return gone + "Automatic" + (v == null || Voices.country(v).isEmpty() ? "" : ": " + Voices.country(v));
        }
        if (!all.isEmpty()) return gone + "Can be downloaded. Tap to see the voices.";
        if (code.equals("mi")) return "No voice of its own: a Spanish one reads it, with the spelling adjusted.";
        return "\u2717 Not installed. Download one, or try another speech engine.";
    }

    /** The voice the engine is set to, or null if it doesn't say. */
    private Voice now() {
        try {
            return testVoice.getVoice();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String title(Voice v, List<Voice> all) {
        String country = Voices.country(v);
        return Voices.titles(all).get(v.getName()) + (country.isEmpty() ? "" : ", " + country)
                + (v.isNetworkConnectionRequired() ? ", needs the internet" : "");
    }

    // ------------------------------------------------------------------ the voices of one language

    private TextView voiceNote;
    private LinearLayout voiceList;

    private void voice() {
        voiceNote = note("Getting the voices\u2026");
        voiceList = new LinearLayout(this);
        voiceList.setOrientation(LinearLayout.VERTICAL);
        add(voiceList, 16);
        button("Download voices", false, new Runnable() {
            @Override
            public void run() {
                getVoice();
            }
        });
    }

    private void listVoices(int status) {
        final String code = language;
        voiceList.removeAllViews();
        if (status != TextToSpeech.SUCCESS) {
            voiceNote.setText("This phone's text-to-speech didn't start.");
            return;
        }
        List<Voice> all = Voices.of(testVoice, code);
        Map<String, String> titles = Voices.titles(all);
        String wanted = Settings.voices(this).get(code);
        Voice picked = Voices.picked(this, testVoice, code);
        voiceNote.setText(wanted != null && picked == null
                ? "The voice you picked isn't on this phone any more, so the automatic one is used."
                : all.isEmpty() ? "This speech engine gives no list of voices." : "Tap a voice to use it, or the speaker to hear it.");
        Group g = voiceGroup(null);
        boolean any = Voices.automatic(testVoice, code);
        Voice own = any ? now() : null;
        voiceRow(g, code, null, "Automatic", !any ? "No voice on this phone yet" : own == null || Voices.country(own).isEmpty()
                ? "The app picks one" : "Now " + Voices.country(own), picked == null);
        String country = null;
        for (Voice v : all) {
            if (!Voices.country(v).equals(country)) {
                country = Voices.country(v);
                g = voiceGroup(country.isEmpty() ? "Other" : country);
            }
            voiceRow(g, code, v, titles.get(v.getName()), !Voices.installed(v) ? "Not downloaded yet"
                    : v.isNetworkConnectionRequired() ? "Needs the internet" : "Works offline",
                    picked != null && picked.getName().equals(v.getName()));
        }
    }

    private Group voiceGroup(String label) {
        if (label != null) {
            TextView t = new TextView(this);
            t.setText(label);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setTextColor(getColor(R.color.primary));
            t.setTypeface(medium());
            t.setPadding(dp(16), dp(24), dp(16), dp(8));
            voiceList.addView(t);
        }
        Group g = new Group(this);
        voiceList.addView(g);
        return g;
    }

    /** One voice to pick or hear; v is null for the automatic one. */
    private void voiceRow(Group g, final String code, final Voice v, String name, String below, boolean picked) {
        final boolean here = v == null || Voices.installed(v);
        Row r = new Row(this, name, below).choice(picked);
        r.tap(new Runnable() {
            @Override
            public void run() {
                if (!here) {
                    getVoice();
                    return;
                }
                Voices.pick(VoicesActivity.this, code, v == null ? null : v.getName());
                listVoices(TextToSpeech.SUCCESS);
                hear(code, v);
            }
        });
        if (here) {
            r.action(R.drawable.ic_voice, "Hear " + name, new Runnable() {
                @Override
                public void run() {
                    hear(code, v);
                }
            });
        }
        g.add(r);
    }

    /** The voice says the name of its language and today's date, which works in any language. */
    private void hear(String code, Voice v) {
        if (testVoice == null) return;
        testVoice.stop();
        if (v == null ? !Voices.automatic(testVoice, code) : testVoice.setVoice(v) != TextToSpeech.SUCCESS) {
            toast("This voice didn't start.");
            return;
        }
        Locale l = new Locale(code);
        testVoice.speak(l.getDisplayLanguage(l) + ". " + DateFormat.getDateInstance(DateFormat.FULL, l).format(new Date()),
                TextToSpeech.QUEUE_FLUSH, null, code);
    }

    /** The speech engine's own screen for downloading voices, else Text-to-speech settings. */
    private void getVoice() {
        Intent i = new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA);
        if (testVoice != null && testVoice.getDefaultEngine() != null) i.setPackage(testVoice.getDefaultEngine());
        if (!tryOpen(i)) ttsSettings();
    }

    private void ttsSettings() {
        if (!tryOpen(new Intent("com.android.settings.TTS_SETTINGS"))) tryOpen(new Intent(android.provider.Settings.ACTION_SETTINGS));
    }

    /** An app's page in the phone's app store, or on the web if there is none. */
    private void store(String pkg) {
        if (!tryOpen(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg)))) {
            tryOpen(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg)));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Also after coming back from downloading a voice.
        lookForVoices();
    }

    @Override
    protected void onDestroy() {
        if (testVoice != null) testVoice.shutdown();
        testVoice = null;
        super.onDestroy();
    }
}
