package com.reviewremote.helper;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import com.reviewremote.helper.wording.DeckTree;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The screen about reading cards aloud. */
public class ReadingActivity extends Page {
    private static final String SCREEN_OFF = "While the screen is off";

    private Group top;
    private Row access, decks, playing;
    private TextView deckNote, testResult;
    private TextToSpeech testVoice;
    /** Decks that still play recordings of their own, for the explanation. */
    private List<String> loud = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        frame("Reading aloud", true);
    }

    @Override
    void refresh() {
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

    @Override
    void build() {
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
        decks = link("Decks", null, DecksActivity.class, DecksActivity.ALOUD);
        link("Wording", "Your language, and the signs on your cards", WordingActivity.class, null);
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
        link("Voices", "Pick a voice for each language, or get more", VoicesActivity.class, null);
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
        ask("Recordings on cards", b.toString(), null, null, "OK", false, NOTHING);
    }

    /** Looks through some cards of each newly chosen deck and says whether it can be read aloud. */
    private void checkDecks() {
        final List<String> added = DecksActivity.takeUnchecked();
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
        testResult = new TextView(this);
        testResult.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        testResult.setTextColor(getColor(R.color.quiet));
        testResult.setLineSpacing(0, 1.3f);
        testResult.setPadding(dp(24), 0, dp(24), dp(8));
        testResult.setText(checks + "Starting the voice\u2026");
        ask("Voice and setup", null, testResult, null, "Close", false, NOTHING);
        if (testVoice != null) testVoice.shutdown();
        testVoice = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(final int status) {
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        testResult.setText(checks + sayTest(status));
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
        for (String code : Voices.deckLanguages(this)) {
            Locale l = new Locale(code);
            String name = Voices.languageName(code);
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

    @Override
    protected void onDestroy() {
        if (testVoice != null) testVoice.shutdown();
        testVoice = null;
        super.onDestroy();
    }
}
