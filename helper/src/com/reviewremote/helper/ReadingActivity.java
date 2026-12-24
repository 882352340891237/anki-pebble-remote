package com.reviewremote.helper;

import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.reviewremote.helper.wording.CardSample;
import com.reviewremote.helper.wording.DeckTree;
import com.reviewremote.helper.wording.Languages;
import com.reviewremote.helper.wording.Wording;

import java.io.IOException;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The screens about reading cards aloud. Which one it is comes with the intent. */
public class ReadingActivity extends Page {
    static final String ALOUD = "aloud", DECKS = "decks", WORDING = "wording", WATCH_DECKS = "watch_decks", VOICES = "voices",
            VOICE = "voice", CARDS = "cards";
    /** Which language the voice page is for. */
    private static final String LANGUAGE = "language";

    private static final String SCREEN_OFF = "While the screen is off";

    /** Decks switched on since the last look through their cards (see checkDecks). */
    private static final Set<String> unchecked = new LinkedHashSet<>();

    private String page;
    private Group top;
    private Row access, decks, playing, home, the;
    private TextView deckNote, voiceText;
    private TextToSpeech testVoice;
    /** Decks that still play recordings of their own, for the explanation. */
    private List<String> loud = new ArrayList<>();

    private DeckTree tree;
    /** The decks page for the watch (reviewed there with the phone locked), not for reading aloud. */
    private boolean forWatch;
    /** Of a sample of each deck's cards, the share that needs its picture, in percent; -1 = none sampled. */
    private final Map<String, Integer> pictures = new HashMap<>();
    private final Set<String> open = new HashSet<>();
    private final Map<String, Row> deckRows = new LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = String.valueOf(getIntent().getStringExtra(PAGE));
        forWatch = page.equals(WATCH_DECKS);
        frame(page.equals(DECKS) ? "Decks to read aloud" : forWatch ? "Decks for the watch" : page.equals(WORDING) ? "Wording"
                : page.equals(VOICES) ? "Voices" : page.equals(VOICE) ? languageName(getIntent().getStringExtra(LANGUAGE))
                : page.equals(CARDS) ? "Cards as text" : "Reading aloud", true);
    }

    @Override
    void build() {
        if (page.equals(DECKS) || forWatch) decks();
        else if (page.equals(WORDING)) wording();
        else if (page.equals(VOICES)) voices();
        else if (page.equals(VOICE)) voice();
        else if (page.equals(CARDS)) cards();
        else aloud();
    }

    @Override
    void refresh() {
        if (!page.equals(ALOUD)) return;
        boolean allowed = AnkiApi.isAllowed(this);
        access.setVisibility(allowed ? View.GONE : View.VISIBLE);
        StringBuilder b = new StringBuilder();
        for (String d : DeckChoices.ticked(this, DeckChoices.Use.ALOUD)) b.append(b.length() == 0 ? "" : ", ").append(DeckTree.shortName(d));
        int except = DeckChoices.leftOut(this, DeckChoices.Use.ALOUD).size();
        decks.below(b.length() == 0 ? "None yet" : except == 0 ? b : b + ", with " + except + " left out");
        top.shape();
        checkAudio();
        checkDecks();
    }

    // ------------------------------------------------------------------ reading aloud

    private void aloud() {
        top = group(null);
        access = row("Access needed", "Tap to let this app use AnkiDroid's cards.").tap(new Runnable() {
            @Override
            public void run() {
                requestPermissions(new String[] {AnkiApi.PERMISSION}, 1);
            }
        });
        access.icon(R.drawable.ic_problem, R.color.on_bad).back.color(getColor(R.color.bad));
        access.title.setTextColor(getColor(R.color.on_bad));
        access.sub.setTextColor(getColor(R.color.on_bad));
        decks = link("Decks", null, ReadingActivity.class, DECKS);
        link("Wording", "Your language, and the signs on your cards", ReadingActivity.class, WORDING);
        deckNote = note("");
        deckNote.setVisibility(View.GONE);

        group("Read cards aloud");
        toggle("While the screen is on", null, Settings.readsOnScreen(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setReadsOnScreen(ReadingActivity.this, on);
            }
        });
        toggle(SCREEN_OFF, "Turn the screen off during a review and carry on with the watch.", Settings.carriesOnLocked(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setCarriesOnLocked(ReadingActivity.this, on);
            }
        });
        toggle("Say what each press did", "Such as \"Good\" or \"Undone\"", Settings.saysActions(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setSaysActions(ReadingActivity.this, on);
            }
        });

        final Group sound = group("Sound");
        toggle("Replace AnkiDroid's voice", "Off: AnkiDroid plays its own audio first, and this app reads the rest.",
                Settings.usesOwnVoice(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                Settings.setUsesOwnVoice(ReadingActivity.this, on);
                checkAudio();
            }
        });
        playing = row("", "Tap to see how to stop that.").icon(R.drawable.ic_info, R.color.primary).tap(new Runnable() {
            @Override
            public void run() {
                explainAudio();
            }
        });
        playing.setVisibility(View.GONE);
        link("Voices", "Pick a voice for each language, or get more", ReadingActivity.class, VOICES);
        row("Test the voice and setup", null).tap(new Runnable() {
            @Override
            public void run() {
                testVoice();
            }
        });
        sound.shape();

        buttons("Quiet moment before the first words", new String[] {"None", "\u00bc s", "\u00bd s", "1 s", "2 s"}, Settings.leadTime(this), new Picked() {
            @Override
            public void picked(int index) {
                Settings.setLeadTime(ReadingActivity.this, index);
            }
        });
        note("Stops a car or Bluetooth speaker from cutting them off. Only used after 30 seconds without speech.");
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        super.onRequestPermissionsResult(request, names, results);
        if (results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED && !shouldShowRequestPermissionRationale(AnkiApi.PERMISSION)) {
            // Android doesn't ask a third time, so that leaves the phone's settings.
            toast("Choose Permissions and allow it there.");
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
        refresh();
    }

    /** Says for how many decks AnkiDroid still plays recordings by itself, which only AnkiDroid can stop. */
    private void checkAudio() {
        if (!Settings.usesOwnVoice(this) || !AnkiApi.isAllowed(this)) {
            showPlaying(new ArrayList<String>());
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> found = new ArrayList<>();
                try {
                    found = DeckNames.readAloudWithAutoplay(ReadingActivity.this);
                } catch (RuntimeException e) {
                    EventLog.add(ReadingActivity.this, "Couldn't get the deck options: " + e);
                }
                final List<String> now = found;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (Settings.usesOwnVoice(ReadingActivity.this)) showPlaying(now);
                    }
                });
            }
        }).start();
    }

    private void showPlaying(List<String> now) {
        loud = now;
        playing.title.setText(now.size() == 1 ? "1 deck may still play its own recordings"
                : now.size() + " decks may still play their own recordings");
        playing.setVisibility(now.isEmpty() ? View.GONE : View.VISIBLE);
        ((Group) playing.getParent()).shape();
    }

    private void explainAudio() {
        StringBuilder b = new StringBuilder("Recordings on cards can only be stopped in AnkiDroid. Long-press the deck there, "
                + "open its options and turn on \"Don't play audio automatically\".\n\nNot turned on yet for:");
        for (int i = 0; i < loud.size() && i < 8; i++) b.append("\n\u2022 ").append(arrows(loud.get(i)));
        if (loud.size() > 8) b.append("\nand ").append(loud.size() - 8).append(" more");
        ask("Recordings on cards", b.toString(), null, null, "OK", false, nothing());
    }

    private static Runnable nothing() {
        return new Runnable() {
            @Override
            public void run() {
            }
        };
    }

    /** Looks through some cards of each newly chosen deck and says whether it can be read aloud. */
    private void checkDecks() {
        final List<String> added = new ArrayList<>(unchecked);
        unchecked.clear();
        if (added.isEmpty()) return;
        say("Checking " + (added.size() == 1 ? "the deck" : added.size() + " decks") + "\u2026");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final StringBuilder b = new StringBuilder();
                int done = 0, ready = 0;
                for (String deck : added) {
                    String line;
                    try {
                        line = pictureProblem(deck);
                    } catch (RuntimeException e) {
                        line = "\u2717 " + deck + ": couldn't be checked (" + e + ").";
                    }
                    if (line == null) ready++;
                    else b.append(arrows(line)).append("\n");
                    final String soFar = b + (++done < added.size() ? "Checked " + done + " of " + added.size() + "\u2026"
                            : ready == 0 ? "" : "\u2713 " + ready + (ready == 1 ? " new deck is" : " new decks are") + " ready.");
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            say(soFar.trim());
                        }
                    });
                }
            }
        }).start();
    }

    /** What is wrong with a deck for reading aloud, going by a sample of its cards, or null. */
    private String pictureProblem(String deck) {
        DeckCards.Sample sample = DeckCards.sample(this, deck);
        return sample.needPicture == 0 ? null : "\u2717 " + deck + ": " + sample.percentNeedingPicture()
                + "% of the cards can't be read without their picture. Better left off.";
    }

    private void say(String s) {
        deckNote.setText(s);
        deckNote.setVisibility(View.VISIBLE);
    }

    // ------------------------------------------------------------------ voices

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
        for (final String code : deckLanguages()) {
            Row r = row(languageName(code), "Checking\u2026").arrow();
            r.tap(new Runnable() {
                @Override
                public void run() {
                    startActivity(new Intent(ReadingActivity.this, ReadingActivity.class).putExtra(PAGE, VOICE).putExtra(LANGUAGE, code));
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
                        if (page.equals(VOICES)) showVoices(status);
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

    private static String languageName(String code) {
        return new Locale(code).getDisplayLanguage(Locale.ENGLISH);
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
        final String code = getIntent().getStringExtra(LANGUAGE);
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
                Voices.pick(ReadingActivity.this, code, v == null ? null : v.getName());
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

    private boolean tryOpen(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Also after coming back from downloading a voice.
        if (page.equals(VOICES) || page.equals(VOICE)) lookForVoices();
    }

    // ------------------------------------------------------------------ the voice test

    /** Lists what reading aloud needs, and says a line in each language of the decks. */
    private void testVoice() {
        StringBuilder b = new StringBuilder();
        b.append(TapService.isOn() ? "\u2713 Tap mode is on.\n" : "\u2717 Tap mode is off (see Setup and help).\n");
        b.append(Settings.carriesOnLocked(this) ? "" : "\u2717 \"" + SCREEN_OFF + "\" is off.\n");
        b.append(RemoteState.isOpen() ? "\u2713 The remote is open on the watch.\n"
                : "\u2717 The remote isn't open on the watch. Open it before you turn the screen off.\n");
        String deck = AnkiApi.isAllowed(this) ? ReviewSession.deckProblem(this)
                : "this app isn't allowed to use AnkiDroid's cards yet";
        b.append(deck == null ? "\u2713 The deck open in AnkiDroid can be read aloud.\n" : "\u2717 Problem: " + deck + ".\n");
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        b.append(am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0 ? "\u2713 Media volume is up.\n"
                : "\u2717 Media volume is at zero. Turn it up.\n");
        final String checks = b.toString();
        voiceText = new TextView(this);
        voiceText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        voiceText.setTextColor(getColor(R.color.quiet));
        voiceText.setLineSpacing(0, 1.3f);
        voiceText.setPadding(dp(24), 0, dp(24), dp(8));
        voiceText.setText(checks + "Starting the voice\u2026");
        ask("Voice and setup", null, voiceText, null, "Close", false, nothing());
        if (testVoice != null) testVoice.shutdown();
        testVoice = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(final int status) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        voiceText.setText(checks + sayTest(status));
                    }
                });
            }
        });
    }

    private String sayTest(int status) {
        if (testVoice == null) return "";
        if (status != TextToSpeech.SUCCESS) {
            return "\u2717 This phone's text-to-speech didn't start. Look for Text-to-speech in the phone's settings.";
        }
        StringBuilder out = new StringBuilder();
        for (String code : deckLanguages()) {
            Locale l = new Locale(code);
            String name = languageName(code);
            if (!Voices.use(this, testVoice, code)) {
                out.append("\u2717 No ").append(name).append(" voice. Get one under Voices.\n");
                continue;
            }
            // Each voice says the name of its own language.
            testVoice.speak(l.getDisplayLanguage(l), TextToSpeech.QUEUE_ADD, null, code);
            boolean gone = Settings.voices(this).containsKey(code) && Voices.picked(this, testVoice, code) == null;
            out.append(gone ? "\u2717 The " + name + " voice you picked is gone, so another one is used.\n"
                    : "\u2713 " + name + " voice found.\n");
        }
        return out.append("Other languages are tested once a deck named after them is on.").toString();
    }

    /** The user's own language, and those of the decks that are read aloud, going by their names. */
    private Set<String> deckLanguages() {
        List<String> names = new ArrayList<>(DeckChoices.ticked(this, DeckChoices.Use.ALOUD));
        try {
            if (AnkiApi.isAllowed(this)) for (String d : DeckNames.all(this)) if (DeckChoices.includes(this, DeckChoices.Use.ALOUD, d)) names.add(d);
        } catch (RuntimeException e) {
            EventLog.add(this, "Couldn't get the deck names: " + e);
        }
        Set<String> out = new LinkedHashSet<>();
        out.add(Settings.homeLanguage(this));
        for (String d : names) {
            String code = SpokenCards.languageOfDeck(this, d);
            if (code != null) out.add(code);
        }
        return out;
    }

    @Override
    protected void onDestroy() {
        if (testVoice != null) testVoice.shutdown();
        testVoice = null;
        super.onDestroy();
    }

    // ------------------------------------------------------------------ decks

    private void cards() {
        note("Text of your cards to give to a chatbot, with the prompt from My rules. The file has one card per line, and no "
                + "pictures, sound or review history. The app sends it nowhere: you choose where it goes.");
        choices("Which cards", new String[] {"The ones that help\nA few of each kind of sign, bracket and short form, and some plain ones",
                "All cards\nToo much for many chatbots"}, 0, new Picked() {
            @Override
            public void picked(int index) {
                allCards = index == 1;
            }
        });
        button("Save as a text file", true, new Runnable() {
            @Override
            public void run() {
                collectCards();
            }
        });
        decks();
    }

    private boolean allCards;
    /** The file's text, while the phone asks where to save it. */
    private String cardText;
    private static final int SAVE = 2;

    private void collectCards() {
        if (tree == null || tree.on.isEmpty()) {
            toast("Tick a deck first.");
            return;
        }
        toast("Getting the cards\u2026");
        final DeckTree from = tree;
        final boolean all = allCards;
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> lines = new ArrayList<>();
                try {
                    for (List<String> note : DeckCards.notes(ReadingActivity.this, from)) {
                        String line = CardSample.line(note);
                        if (!line.isEmpty()) lines.add(line);
                    }
                } catch (RuntimeException e) {
                    EventLog.add(ReadingActivity.this, "Couldn't get the cards: " + e);
                }
                final int count = lines.size();
                final List<String> kept = all ? lines : CardSample.pick(lines);
                final StringBuilder b = new StringBuilder();
                for (String l : kept) b.append(l).append('\n');
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        offerCards(b.toString(), kept.size(), count);
                    }
                });
            }
        }).start();
    }

    private void offerCards(String text, int kept, int count) {
        if (isFinishing()) return;
        if (kept == 0) {
            toast("There are no cards in there.");
            return;
        }
        cardText = text;
        ask(String.format(Locale.ENGLISH, "%,d cards", kept), String.format(Locale.ENGLISH, "Out of %,d in the decks you ticked. The file is about "
                + "%,d kB. Look through it before you send it, if some cards are private.", count, Math.max(1, text.length() / 1000)),
                null, "Cancel", "Save", false, new Runnable() {
            @Override
            public void run() {
                try {
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("text/plain").putExtra(Intent.EXTRA_TITLE, "my-cards.txt"), SAVE);
                } catch (RuntimeException e) {
                    toast("This phone has no screen for saving files.");
                }
            }
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != SAVE || result != RESULT_OK || data == null || data.getData() == null || cardText == null) return;
        final Uri file = data.getData();
        try {
            OutputStream out = getContentResolver().openOutputStream(file, "wt");
            try {
                out.write(cardText.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (IOException | RuntimeException e) {
            toast("The file couldn't be saved.");
            return;
        }
        ask("Saved", "Give the file to a chatbot together with the prompt.", null, "Close", "Share the file", false, new Runnable() {
            @Override
            public void run() {
                Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, file)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newRawUri(null, file));
                if (!tryOpen(Intent.createChooser(send, null))) toast("No app can take the file.");
            }
        });
    }

    private void decks() {
        final TextView note = note(AnkiApi.isAllowed(this) ? "Getting your decks\u2026"
                : "First go back and allow access to AnkiDroid's cards.");
        final Group list = group(null);
        if (!AnkiApi.isAllowed(this)) return;
        new Thread(new Runnable() {
            @Override
            public void run() {
                List<String> found = null;
                try {
                    found = DeckNames.all(ReadingActivity.this);
                } catch (RuntimeException e) {
                    EventLog.add(ReadingActivity.this, "Couldn't get the deck names: " + e);
                }
                final List<String> all = found;
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (all == null || all.isEmpty()) {
                            note.setText("AnkiDroid didn't give its decks. Open AnkiDroid once, then try again.");
                            return;
                        }
                        note.setText(page.equals(CARDS) ? "Tick the decks to take cards from. A deck covers all the decks inside it." : forWatch
                                ? "With the phone locked, you can go through these decks on the watch: start them there, or turn "
                                + "the screen off during a review. They are silent unless they are also read aloud. Leave out "
                                + "decks whose cards need their picture. A deck covers all the decks inside it."
                                : "Your phone's own voices read the cards, in your language or the one the deck is named "
                                + "after, such as French. A deck covers all the decks inside it. Nothing changes on your cards.");
                        tree = forWatch ? new DeckTree(all, DeckChoices.ticked(ReadingActivity.this, DeckChoices.Use.WATCH), DeckChoices.leftOut(ReadingActivity.this, DeckChoices.Use.WATCH))
                                : new DeckTree(all, DeckChoices.ticked(ReadingActivity.this, DeckChoices.Use.ALOUD), DeckChoices.leftOut(ReadingActivity.this, DeckChoices.Use.ALOUD));
                        for (String d : all) {
                            int some = tree.count(d, true);
                            if (some > 0 && some < tree.count(d, false)) open.add(d);
                        }
                        listDecks(list);
                        if (forWatch) countPictures(all);
                    }
                });
            }
        }).start();
    }

    /** Looks at a sample of each deck's cards, to say how many need their picture. A guide: the ticks are the user's. */
    private void countPictures(final List<String> all) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                for (String d : all) {
                    if (isFinishing()) return;
                    int share = -1;
                    try {
                        DeckCards.Sample sample = DeckCards.sample(ReadingActivity.this, d);
                        if (sample.cards > 0) share = sample.percentNeedingPicture();
                    } catch (RuntimeException e) {
                        EventLog.add(ReadingActivity.this, "Couldn't look at a deck's cards: " + e);
                    }
                    final String deck = d;
                    final int got = share;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            pictures.put(deck, got);
                            showDecks();
                        }
                    });
                }
            }
        }).start();
    }

    private void listDecks(Group list) {
        list.removeAllViews();
        deckRows.clear();
        listDecks(list, null, 0);
        showDecks();
    }

    private void listDecks(final Group list, String above, int depth) {
        for (final String deck : tree.below(above)) {
            final Row r = new Row(this, DeckTree.shortName(deck), null);
            r.setPaddingRelative(dp(16 + 24 * depth), dp(4), dp(4), dp(4));
            r.tap(new Runnable() {
                @Override
                public void run() {
                    setDeck(deck, !tree.isOn(deck));
                }
            });
            deckRows.put(deck, r);
            list.add(r);
            if (tree.count(deck, false) == 0) continue;
            final boolean isOpen = open.contains(deck);
            r.expander(isOpen, DeckTree.shortName(deck), new Runnable() {
                @Override
                public void run() {
                    if (isOpen) open.remove(deck);
                    else open.add(deck);
                    listDecks(list);
                }
            });
            if (isOpen) listDecks(list, deck, depth + 1);
        }
    }

    private void setDeck(String deck, boolean on) {
        Set<String> before = new HashSet<>();
        for (String d : allDecks()) if (tree.isOn(d)) before.add(d);
        tree.set(deck, on);
        if (page.equals(CARDS)) {
            showDecks();
            return;
        }
        if (forWatch) DeckChoices.save(this, DeckChoices.Use.WATCH, tree);
        else DeckChoices.save(this, DeckChoices.Use.ALOUD, tree);
        for (String d : allDecks()) {
            if (!tree.isOn(d)) unchecked.remove(d);
            else if (!before.contains(d) && tree.count(d, false) == 0) unchecked.add(d);
        }
        showDecks();
    }

    private List<String> allDecks() {
        List<String> out = new ArrayList<>();
        addBelow(out, null);
        return out;
    }

    private void addBelow(List<String> out, String above) {
        for (String d : tree.below(above)) {
            out.add(d);
            addBelow(out, d);
        }
    }

    /** Puts the ticks and counts on the decks that are listed. */
    private void showDecks() {
        for (Map.Entry<String, Row> e : deckRows.entrySet()) {
            int all = tree.count(e.getKey(), false), some = tree.count(e.getKey(), true);
            boolean on = tree.isOn(e.getKey());
            e.getValue().box(on, on ? some < all : some > 0);
            String inside = all == 0 ? null : on && some == 0 ? (all == 1 ? "Without the deck inside" : "Without the decks inside") : some == 0 ? all + (all == 1 ? " deck inside" : " decks inside")
                    : some == all ? (all == 1 ? "With the deck inside" : "With all " + all + " decks inside")
                    : some + " of " + all + " decks inside";
            Integer p = forWatch ? pictures.get(e.getKey()) : null;
            String pics = p == null || p < 0 ? null : p == 0 ? "No pictures needed" : "About " + Math.max(p, 1) + "% need their picture";
            e.getValue().below(pics == null ? inside : inside == null ? pics : inside + ". " + pics);
        }
    }

    // ------------------------------------------------------------------ wording

    /** How the text of a card is put in words. */
    private void wording() {
        group("Languages");
        home = row("My language", null).tap(new Runnable() {
            @Override
            public void run() {
                pickHome();
            }
        });
        note("My language is the one your decks explain things in. The language a deck teaches comes from its name, such as "
                + "\"Swedish\".");
        the = toggle("Add \"the\" and \"to\"", "\"window\" is read \"the window\" if the answer is \"la ventana\", and "
                + "\"walk\" is read \"to walk\" if it's \"caminar (v)\".", Settings.addsArticles(this), new Ticked() {
            @Override
            public void ticked(boolean on) {
                SpokenCards.setAddsArticles(ReadingActivity.this, on);
            }
        });
        group("Signs and short forms");
        link("My rules", "What the signs on your own cards mean", RulesActivity.class, RulesActivity.RULES);
        note("Word kinds and spelling notes, such as (noun) or (no D), need no rule: they are read after the question. "
                + "A meaning in bold or underlined among others that aren't is always stressed.");
        showHome();
    }

    private void showHome() {
        String code = Settings.homeLanguage(this);
        home.below(new Locale(code).getDisplayLanguage(Locale.ENGLISH));
        the.setVisibility(code.equals("en") ? View.VISIBLE : View.GONE);  // the words are English
        ((Group) the.getParent()).shape();
    }

    private void pickHome() {
        final List<String> codes = new ArrayList<>(Languages.HOMES);
        Collections.sort(codes, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return new Locale(a).getDisplayLanguage(Locale.ENGLISH).compareTo(new Locale(b).getDisplayLanguage(Locale.ENGLISH));
            }
        });
        String[] items = new String[codes.size()];
        for (int i = 0; i < items.length; i++) {
            Locale l = new Locale(codes.get(i));
            items[i] = l.getDisplayLanguage(Locale.ENGLISH) + (codes.get(i).equals("en") ? "" : " (" + l.getDisplayLanguage(l) + ")");
        }
        pick("My language", items, codes.indexOf(Settings.homeLanguage(this)), new Picked() {
            @Override
            public void picked(int which) {
                SpokenCards.setHomeLanguage(ReadingActivity.this, codes.get(which));
                showHome();
            }
        });
    }
}
