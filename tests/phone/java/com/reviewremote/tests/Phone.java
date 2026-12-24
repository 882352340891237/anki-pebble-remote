package com.reviewremote.tests;

import android.app.Application;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Looper;
import android.os.PowerManager;

import org.robolectric.Robolectric;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;

/** A phone with AnkiDroid, the Pebble app and a watch, on which the app was just installed. */
final class Phone {
    static final String CARD_ACCESS = "com.ichi2.anki.permission.READ_WRITE_DATABASE";
    /** The clock of the phone runs this much faster than real time, except where threads wait for each other. */
    private static final int SPEED = 4;
    /** A step is over after this long without anything new. The cards left come up to half a second later. */
    private static final int QUIET_MS = 700;
    /** After opening a deck they come a second and a half later. */
    private static final int QUIET_AFTER_DECK_MS = 1900;

    final Application app = RuntimeEnvironment.getApplication();
    final Transcript transcript = new Transcript();
    FakeWatch watch;
    FakeAnkiScreen anki;

    Phone(FakeAnkiDroid.Deck... decks) {
        FakeSpeech.transcript = transcript;
        FakeAnkiScreen.transcript = transcript;
        FakeAnkiDroid.install(transcript, decks);
        PackageInfo info = new PackageInfo();
        info.packageName = "com.ichi2.anki";
        info.applicationInfo = new ApplicationInfo();
        info.applicationInfo.packageName = info.packageName;
        Shadows.shadowOf(app.getPackageManager()).installPackage(info);
        Shadows.shadowOf(app).grantPermissions(CARD_ACCESS);
        Robolectric.setupContentProvider(FakeAnkiDroid.class, "com.ichi2.anki.flashcards");
        lock(false);
    }

    /** Connects the watch, and switches on the accessibility service if asked for. */
    Phone start(boolean accessibility) {
        watch = new FakeWatch(app, transcript);
        if (accessibility) anki = FakeAnkiScreen.connect(app);
        return this;
    }

    SharedPreferences.Editor settings() {
        return app.getSharedPreferences("mapping", Context.MODE_PRIVATE).edit();
    }

    void aloud(String... decks) {
        app.getSharedPreferences("decks", Context.MODE_PRIVATE).edit().putStringSet("decks", new HashSet<>(Arrays.asList(decks))).commit();
    }

    private void lock(boolean on) {
        Shadows.shadowOf(app.getSystemService(KeyguardManager.class)).setKeyguardLocked(on);
        Shadows.shadowOf(app.getSystemService(PowerManager.class)).setIsInteractive(!on);
    }

    void lock() {
        lock(true);
        app.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
    }

    void unlock() {
        lock(false);
        app.sendBroadcast(new Intent(Intent.ACTION_SCREEN_ON));
        app.sendBroadcast(new Intent(Intent.ACTION_USER_PRESENT));
    }

    /** Ends the test. The app's own log goes next to the result, to find out what went on. */
    void compareWith(String file) {
        String log = app.getSharedPreferences("log", Context.MODE_PRIVATE).getString("log", "");
        Transcript.write(System.getProperty("actual"), file.replace(".txt", ".log"), log);
        transcript.compareWith(file);
    }

    /** Does something, and waits until everything that follows from it has happened. */
    void step(String title, Runnable what) {
        step(title, what, QUIET_MS);
    }

    void startDeck(String title, int line, String name) {
        slowStep(title, () -> watch.startDeck(line, name));
    }

    /** For something that is followed up once more after a while, such as the cards left after a slow grade. */
    void slowStep(String title, Runnable what) {
        step(title, what, QUIET_AFTER_DECK_MS);
    }

    private void step(String title, Runnable what, int quietMs) {
        transcript.begin(title);
        what.run();
        do {
            tick(5 * SPEED, 5);
        } while (transcript.quietFor() < quietMs);
    }

    /** Lets this much of the phone's time pass. */
    void pass(long ms) {
        for (long at = 0; at < ms; at += 100) tick(100, 2);
    }

    private static void tick(long phoneMs, long realMs) {
        try {
            Thread.sleep(realMs);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(phoneMs));
    }
}
