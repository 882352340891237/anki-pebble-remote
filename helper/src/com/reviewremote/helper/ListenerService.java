package com.reviewremote.helper;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.rebble.pebblekit2.common.SendDataCallback;
import io.rebble.pebblekit2.common.UniversalRequestResponse;

/**
 * The Pebble phone app binds to this service while the watchapp is open (intent action
 * io.rebble.pebblekit2.RECEIVE_DATA_FROM_WATCH, see the manifest). Each watch input arrives here as
 * a message with the input number; {@link Remote} does what it asks for.
 */
public class ListenerService extends Service {
    /** True while the remote is open on the watch (from the Pebble app's open/close events). */
    static volatile boolean remoteOpen;
    /** The watch asked to be sent every card, until it closes. */
    static volatile boolean keepCard;
    /** The remote was closed on the watch itself, with Back, and AnkiDroid hasn't been left since. */
    static volatile boolean dismissed;
    /** When this app last asked the watch to open the remote, and whether the remote now open came from that. */
    static volatile long phoneOpening;
    static volatile boolean openedByPhone;
    private static final long PHONE_OPENING_MS = 15 * 1000;

    /**
     * Does everything the watch asks for, in order. Shared by all bindings: when the Pebble app connects
     * again, Android makes a new service while the last one may still have a press to finish.
     */
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** The watch was open before this app knew: it needs everything again. Only for the worker. */
    private static boolean greetAgain;

    private final UniversalRequestResponse.Stub binder = new UniversalRequestResponse.Stub() {
        @Override
        public void request(final Bundle data, final SendDataCallback callback) {
            // Only accept messages from an installed Pebble phone app.
            String[] pkgs = getPackageManager().getPackagesForUid(Binder.getCallingUid());
            String caller = null;
            if (pkgs != null) {
                for (String p : pkgs) {
                    if (WatchLink.pebbleApps(ListenerService.this).contains(p)) caller = p;
                }
            }
            final String from = caller;
            if (from == null) {
                Remote.log(ListenerService.this, "Refused a message from an app that is not the Pebble app: "
                        + (pkgs == null ? "unknown" : pkgs[0]));
            }
            worker.execute(new Runnable() {
                @Override
                public void run() {
                    Bundle result = new Bundle();
                    try {
                        if (from != null) result = handle(data, from);
                    } catch (RuntimeException e) {
                        Remote.log(ListenerService.this, "Couldn't do what the watch asked: " + e);
                        result = received(false);
                    }
                    try {
                        callback.onResult(result);
                    } catch (Exception ignored) {
                        // Pebble app went away
                    }
                    if (greetAgain) greet(from, data.getString("WATCH_ID"));
                    greetAgain = false;
                }
            });
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    private Bundle handle(Bundle data, String pebblePackage) {
        String request = data.getString("ACTION");
        String uuid = data.getString("WATCHAPP_UUID");
        if (uuid == null || !WatchLink.APP_UUID.equalsIgnoreCase(uuid)) {
            Remote.log(this, "Ignored " + request + " for another watchapp (" + uuid + ")");
            return new Bundle();
        }
        String watchId = data.getString("WATCH_ID");
        Remote.heard(this);
        Pocket.attach(this);  // also without tap mode: then reviews go through AnkiDroid's API only

        if ("APP_OPENED".equals(request)) {
            Remote.log(this, "Watch opened Hands-free Review");
            keepCard = false;
            openedByPhone = phoneOpening != 0 && android.os.SystemClock.elapsedRealtime() - phoneOpening < PHONE_OPENING_MS;
            phoneOpening = 0;
            remoteOpen = true;
            TapService.checkAway();
            Idle.opened(this);
            Remote.clearProblem();
            greet(pebblePackage, watchId);
            return new Bundle();
        }
        if ("APP_CLOSED".equals(request)) {
            Remote.log(this, "Watch closed Hands-free Review");
            // When this app closes the remote, it sets remoteOpen to false first.
            if (remoteOpen) dismissed = true;
            remoteOpen = false;
            openedByPhone = false;
            TapService.checkAway();
            keepCard = false;
            return new Bundle();
        }
        if (!"ACTION_RECEIVE_DATA_FROM_WATCH".equals(request)) {
            Remote.log(this, "Unknown request from the Pebble app: " + request);
            return new Bundle();
        }

        Bundle dict = data.getBundle("DATA_DICTIONARY");
        int input = dict == null ? -1 : WatchLink.getInt(dict, WatchLink.KEY_INPUT);
        int line = dict == null ? -1 : WatchLink.getInt(dict, WatchLink.KEY_START_DECK);
        if (input >= 0 || line >= 0) Idle.used();  // any press, tap, scroll or deck pick
        if (line >= 0 || input == Inputs.DECK_LIST) {
            inUse();
            if (line >= 0) greetAgain = false;  // the answer says it all
            start(pebblePackage, watchId, line, line < 0 ? "" : WatchLink.getText(dict, WatchLink.KEY_DECKS));
            return received(true);
        }
        if (input == Inputs.VOICE_SWITCH) {
            inUse();
            switchVoice();
            return received(true);
        }
        if (input == Inputs.KEEP_CARD || input == Inputs.DROP_CARD) {
            inUse();
            keepCard = input == Inputs.KEEP_CARD;
            if (keepCard) showAgain();
            return received(true);
        }
        boolean ok;
        if (input < 0) {
            // A "hello" without an input: the watch asks for labels and status.
            Remote.log(this, "Watch said hello");
            Remote.setCardRoom(this, dict == null ? 0 : WatchLink.getInt(dict, WatchLink.KEY_STATUS));
            remoteOpen = true;
            TapService.checkAway();
            Idle.opened(this);
            Remote.clearProblem();
            greet(pebblePackage, watchId);
            ok = true;
        } else {
            inUse();
            String action = Inputs.get(this, input);
            if (action.equals(Inputs.VOICE)) {
                switchVoice();
                return received(true);
            }
            if (action.equals(Inputs.SHOW_CARD)) {
                showCard(pebblePackage, watchId);
                return received(true);
            }
            ok = Remote.deliver(this, action);
            String name = input < Inputs.COUNT ? Inputs.NAMES[input]
                    : input == Inputs.SCROLL_UP || input == Inputs.SCROLL_DOWN ? "Scroll gesture" : "input " + input;
            Remote.log(this, name + " → " + (action.equals(Inputs.NONE) ? "nothing" : action) + ": "
                    + (ok ? "done" : "failed, " + Remote.describe(Remote.status(this))
                    + (Remote.status(this) == TapService.NOT_FOUND ? "\n   top bar: " + TapService.lastMiss : "")));
            if (!ok) {
                // Tell the watch why, so it can show "Open AnkiDroid reviews" and so on.
                Bundle status = new Bundle();
                WatchLink.putInt(status, WatchLink.KEY_STATUS, Remote.status(this));
                WatchLink.send(this, pebblePackage, watchId, status);
            }
        }
        return received(ok);
    }

    /** Reading aloud off or on, from the watch. The watch hears back through its screen settings. */
    private void switchVoice() {
        boolean off = !Inputs.muted(this);
        Remote.log(this, "Watch turned reading aloud " + (off ? "off" : "on"));
        Inputs.setMuted(this, off);
    }

    /** A message proves that the remote is open, even if this app was restarted since it opened. */
    private static void inUse() {
        if (remoteOpen) return;
        remoteOpen = true;
        TapService.checkAway();
        greetAgain = true;
        Idle.opened(null);
    }

    /** Tells the watch everything it shows. The cards come after, as AnkiDroid may be asleep. */
    private void greet(String pebblePackage, String watchId) {
        WatchLink.send(this, pebblePackage, watchId, WatchLink.statusAndLabels(this));
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Start.countAgain(ListenerService.this);
                    Pocket.showAgain();
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't get the card or the cards left: " + e);
                }
            }
        });
    }

    /** Sends the card that is up, once the press itself has been answered. */
    private void showAgain() {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Pocket.showAgain();
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't show the card: " + e);
                }
            }
        });
    }

    /** Starts a deck or sends the deck list, once the press itself has been answered. */
    private void start(final String pebblePackage, final String watchId, final int line, final String name) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                Bundle answer;
                try {
                    answer = line >= 0 ? Start.start(ListenerService.this, line, name) : Start.list(ListenerService.this);
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't start from the watch: " + e);
                    answer = new Bundle();
                    WatchLink.putInt(answer, WatchLink.KEY_STATUS, Start.NO_DECK);
                }
                WatchLink.send(ListenerService.this, pebblePackage, watchId, answer);
                // By ear, the first card went out before this answer, and the watch drops cards from before it.
                if (line >= 0 && Pocket.running()) showAgain();
            }
        });
    }

    /** Sends the card to the watch, once the press itself has been answered. */
    private void showCard(final String pebblePackage, final String watchId) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                String[] card = null;
                try {
                    card = Pocket.glance(ListenerService.this);
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't get the card for the watch: " + e);
                }
                Remote.log(ListenerService.this, "Show card: " + (card == null ? "no card found" : "sent"));
                if (card != null) {
                    WatchLink.sendCard(ListenerService.this, pebblePackage, watchId, card[0], card[1], card[2]);
                    return;
                }
                Bundle none = new Bundle();
                WatchLink.putInt(none, WatchLink.KEY_STATUS, TapService.NOT_FOUND);
                WatchLink.send(ListenerService.this, pebblePackage, watchId, none);
            }
        });
    }

    private static Bundle received(boolean ok) {
        Bundle receiveResult = new Bundle();
        receiveResult.putString("TYPE", ok ? "ACK" : "NACK");
        Bundle out = new Bundle();
        out.putBundle("TRANSMISSION_RESULTS", receiveResult);
        return out;
    }
}
