package com.reviewremote.helper;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.service.media.MediaBrowserService;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows the card under review in Android Auto, in the panel beside the map where a music app shows
 * its song. To Android Auto this is a music app: the card is the song, and play and pause go on with
 * and stop the reading. Grading stays on the watch.
 *
 * The service is switched off in the manifest, so the app isn't in Android Auto at all until the
 * setting switches it on. The session only exists while the phone is connected to a car, so that it
 * can't get in the way of headphone buttons or music elsewhere.
 */
public class CarDisplay extends MediaBrowserService {
    /**
     * The setting: off, the card's text as a picture (with "Question" or "Answer" and the deck under it),
     * as a song's title, both of those, or the picture alone with no lines under it (the default since
     * 0.26.0). Stored values never change.
     */
    static final int OFF = 0, PICTURE = 1, TITLE = 2, BOTH = 3, BIG_ONLY = 4;
    /** Android Auto cuts a longer title off at the card's edge. */
    private static final int SHORT_TITLE = 22;

    /** Where Android Auto says whether it is connected (what androidx.car.app's CarConnection reads). */
    private static final Uri CONNECTION = Uri.parse("content://androidx.car.app.connection");
    private static final String CONNECTION_STATE = "CarConnectionState";
    private static final String CONNECTION_CHANGED = "androidx.car.app.connection.action.CAR_CONNECTION_UPDATED";

    private static final String ANDROID_AUTO = "com.google.android.projection.gearhead";
    private static final String ROOT = "root", REVIEWS = "reviews", REVIEW = "review";
    private static final int TITLE_LENGTH = 120;

    // All of this is only used on the "work" thread, except for the session's token.
    private static final ExecutorService work = Executors.newSingleThreadExecutor();
    private static MediaSession session;
    private static BroadcastReceiver watcher;
    /** What is on the display. */
    private static String deck = "", question = "", answer = "";
    private static boolean reading;

    private static boolean serving;

    // ------------------------------------------------------------------ setting

    static int mode(Context c) {
        return Inputs.car(c);
    }

    static void setWide(Context c, boolean wide) {
        Inputs.setCarWide(c, wide);
        apply(c);
    }

    static void setMode(Context c, int mode) {
        Inputs.setCar(c, mode);
        apply(c);
        if (mode != OFF) Pocket.showInCar();
    }

    /** Makes the app appear in or disappear from Android Auto, as set. */
    static void apply(Context c) {
        final Context app = c.getApplicationContext();
        final boolean on = mode(app) != OFF;
        app.getPackageManager().setComponentEnabledSetting(new ComponentName(app, CarDisplay.class),
                on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                PackageManager.DONT_KILL_APP);
        run(app, new Runnable() {
            @Override
            public void run() {
                if (on) refresh(app);
                else close(app);
            }
        });
    }

    // ------------------------------------------------------------------ called by Pocket

    /** A side of a card is up. The answer is "" until it shows. */
    static void show(Context c, final String deckName, final String q, final String a) {
        final Context app = c.getApplicationContext();
        run(app, new Runnable() {
            @Override
            public void run() {
                deck = deckName;
                question = q;
                answer = a;
                reading = true;
                refresh(app);
            }
        });
    }

    /** The reading goes on (after a pause, or for another time) or has stopped. */
    static void reading(Context c, final boolean on) {
        if (mode(c) == OFF) return;
        run(c, new Runnable() {
            @Override
            public void run() {
                if (reading == on) return;
                reading = on;
                if (session != null) session.setPlaybackState(state());
            }
        });
    }

    // ------------------------------------------------------------------ the session

    private static void run(final Context c, final Runnable r) {
        work.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    r.run();
                } catch (RuntimeException e) {
                    Remote.log(c, "Android Auto: " + e);
                }
            }
        });
    }

    /** Opens or closes the session as needed, and puts the latest card on it. */
    private static void refresh(Context app) {
        if (mode(app) == OFF || !serving && !connected(app)) {
            close(app);
            return;
        }
        if (session == null) open(app);
        session.setMetadata(card(app));
        session.setPlaybackState(state());
    }

    private static boolean connected(Context app) {
        Cursor q = null;
        try {
            q = app.getContentResolver().query(CONNECTION, new String[] {CONNECTION_STATE}, null, null, null);
            return q != null && q.moveToNext() && q.getInt(0) != 0;
        } catch (RuntimeException e) {
            return false;  // no Android Auto on this phone
        } finally {
            if (q != null) q.close();
        }
    }

    private static void open(final Context app) {
        session = new MediaSession(app, "Hands-free Review");
        session.setCallback(new Buttons(app), new Handler(Looper.getMainLooper()));
        session.setActive(true);
        watcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                CarDisplay.run(app, new Runnable() {
                    @Override
                    public void run() {
                        if (!serving && !connected(app)) close(app);
                    }
                });
            }
        };
        IntentFilter f = new IntentFilter(CONNECTION_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(watcher, f, Context.RECEIVER_EXPORTED);
        else app.registerReceiver(watcher, f);
        Remote.log(app, "Android Auto: showing the cards");
    }

    private static void close(Context app) {
        if (session == null) return;
        session.release();
        session = null;
        app.unregisterReceiver(watcher);
        watcher = null;
        Remote.log(app, "Android Auto: stopped showing the cards");
    }

    private static PlaybackState state() {
        int now = question.isEmpty() ? PlaybackState.STATE_STOPPED
                : reading ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED;
        // Only what Android Auto asks of every music app, so that there are no other buttons.
        return new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_STOP | PlaybackState.ACTION_PLAY_FROM_MEDIA_ID
                        | PlaybackState.ACTION_PLAY_FROM_SEARCH)
                .setState(now, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1)
                .build();
    }

    private static MediaMetadata card(Context app) {
        String title, below;
        MediaMetadata.Builder m = new MediaMetadata.Builder();
        if (question.isEmpty()) {
            title = "No card yet";
            below = "Start a review in AnkiDroid";
        } else if (mode(app) == BIG_ONLY) {
            title = "";
            below = "";
            m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, CardPicture.draw(question, answer, true, Inputs.carWide(app)));
        } else if (mode(app) == PICTURE) {
            title = deck.isEmpty() ? "All done" : answer.isEmpty() ? "Question" : "Answer";
            below = deck;
            m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, CardPicture.draw(question, answer, false, Inputs.carWide(app)));
        } else if (mode(app) == BOTH) {
            // The picture has it all: the title only needs to be short and clear.
            title = shortTitle(answer.isEmpty() ? question : answer);
            below = answer.isEmpty() ? deck : shortTitle(question);
            m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, CardPicture.draw(question, answer, false, Inputs.carWide(app)));
        } else {
            title = oneLine(answer.isEmpty() ? question : answer);
            below = answer.isEmpty() ? deck : oneLine(question);
        }
        return m.putString(MediaMetadata.METADATA_KEY_MEDIA_ID, REVIEW)
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, below)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, below)
                .build();
    }

    /**
     * A title short enough to show whole: notes in brackets go first, as long as something is left,
     * then words from the end.
     */
    static String shortTitle(String s) {
        s = oneLine(s);
        String bare = s.replaceAll("\\s*[(\\[][^)\\]]*[)\\]]\\s*", " ").trim();
        if (!bare.isEmpty()) s = bare;
        if (s.length() <= SHORT_TITLE) return s;
        int cut = s.lastIndexOf(' ', SHORT_TITLE - 1);
        if (cut < SHORT_TITLE / 2) cut = SHORT_TITLE - 1;
        return s.substring(0, cut).replaceAll("[\\s,;:]+$", "") + "\u2026";
    }

    static String oneLine(String s) {
        s = s.trim().replaceAll("\\s*\n\\s*", ", ");
        return s.length() <= TITLE_LENGTH ? s : s.substring(0, TITLE_LENGTH - 1).trim() + "\u2026";
    }

    /** Play and pause, from the car's screen, the steering wheel or the Assistant. */
    private static final class Buttons extends MediaSession.Callback {
        private final Context app;

        Buttons(Context app) {
            this.app = app;
        }

        @Override
        public void onPlay() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean on = false;
                    try {
                        on = Pocket.carryOn();
                    } catch (RuntimeException e) {
                        Remote.log(app, "Android Auto: couldn't carry on: " + e);
                    }
                    if (!on) reading(app, false);
                }
            }).start();
        }

        @Override
        public void onPlayFromMediaId(String id, Bundle extras) {
            onPlay();
        }

        @Override
        public void onPlayFromSearch(String words, Bundle extras) {
            onPlay();
        }

        @Override
        public void onPause() {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    Pocket.hush();
                    reading(app, false);
                }
            }).start();
        }

        @Override
        public void onStop() {
            onPause();
        }
    }

    // ------------------------------------------------------------------ the service

    @Override
    public void onCreate() {
        super.onCreate();
        final Context app = getApplicationContext();
        run(app, new Runnable() {
            @Override
            public void run() {
                serving = true;
                refresh(app);
                final MediaSession now = session;
                if (now == null) return;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        if (getSessionToken() == null) setSessionToken(now.getSessionToken());
                    }
                });
            }
        });
        Pocket.showInCar();
    }

    @Override
    public void onDestroy() {
        final Context app = getApplicationContext();
        run(app, new Runnable() {
            @Override
            public void run() {
                serving = false;
                if (!connected(app)) close(app);
            }
        });
        super.onDestroy();
    }

    /** Only for the car: the cards are nobody else's business. */
    @Override
    public BrowserRoot onGetRoot(String caller, int uid, Bundle hints) {
        boolean known = uid == Process.myUid() || uid == Process.SYSTEM_UID || caller.equals(ANDROID_AUTO);
        return known ? new BrowserRoot(ROOT, null) : null;
    }

    /** The app's page in Android Auto: one tab with one thing to play. */
    @Override
    public void onLoadChildren(String parent, Result<List<MediaBrowser.MediaItem>> result) {
        List<MediaBrowser.MediaItem> items = new ArrayList<>();
        if (parent.equals(ROOT)) {
            items.add(new MediaBrowser.MediaItem(new MediaDescription.Builder().setMediaId(REVIEWS)
                    .setTitle("Reviews").build(), MediaBrowser.MediaItem.FLAG_BROWSABLE));
        } else if (parent.equals(REVIEWS)) {
            items.add(new MediaBrowser.MediaItem(new MediaDescription.Builder().setMediaId(REVIEW)
                    .setTitle("Carry on reviewing").setSubtitle("The deck that is open in AnkiDroid").build(),
                    MediaBrowser.MediaItem.FLAG_PLAYABLE));
        }
        result.sendResult(items);
    }
}
