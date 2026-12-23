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
 * a message with the input number; {@link Remote} turns it into a button tap or key press.
 */
public class ListenerService extends Service {
    /** True while the remote is open on the watch (from the Pebble app's open/close events). */
    static volatile boolean remoteOpen;
    /** The watch asked to be sent every card, until it closes. */
    static volatile boolean keepCard;
    /** The remote was closed on the watch itself, with Back, and AnkiDroid hasn't been left since. */
    static volatile boolean dismissed;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();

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
                    Bundle result = from == null ? new Bundle() : handle(data, from);
                    try {
                        callback.onResult(result);
                    } catch (Exception ignored) {
                        // Pebble app went away
                    }
                }
            });
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }

    private Bundle handle(Bundle data, String pebblePackage) {
        String action = data.getString("ACTION");
        String uuid = data.getString("WATCHAPP_UUID");
        if (uuid == null || !WatchLink.APP_UUID.equalsIgnoreCase(uuid)) {
            Remote.log(this, "Ignored " + action + " for another watchapp (" + uuid + ")");
            return new Bundle();
        }
        String watchId = data.getString("WATCH_ID");
        Remote.heard(this);

        if ("APP_OPENED".equals(action)) {
            Remote.log(this, "Watch opened Review Remote");
            keepCard = false;
            remoteOpen = true;
            TapService.checkAway();
            Remote.clearProblem();
            greet(pebblePackage, watchId);
            return new Bundle();
        }
        if ("APP_CLOSED".equals(action)) {
            Remote.log(this, "Watch closed Review Remote");
            // When this app closes the remote, it sets remoteOpen to false first.
            if (remoteOpen) dismissed = true;
            remoteOpen = false;
            TapService.checkAway();
            keepCard = false;
            return new Bundle();
        }
        if (!"ACTION_RECEIVE_DATA_FROM_WATCH".equals(action)) {
            Remote.log(this, "Unknown request from the Pebble app: " + action);
            return new Bundle();
        }

        Bundle dict = data.getBundle("DATA_DICTIONARY");
        int input = dict == null ? -1 : WatchLink.getInt(dict, WatchLink.KEY_INPUT);
        int line = dict == null ? -1 : WatchLink.getInt(dict, WatchLink.KEY_START_DECK);
        if (line >= 0 || input == Inputs.START || input == Inputs.DECK_LIST) {
            if (!remoteOpen) TapService.checkAway();
            remoteOpen = true;
            start(pebblePackage, watchId, input, line);
            return received(true);
        }
        if (input == Inputs.KEEP_CARD || input == Inputs.DROP_CARD) {
            if (!remoteOpen) TapService.checkAway();
            remoteOpen = true;
            keepCard = input == Inputs.KEEP_CARD;
            if (keepCard) showAgain();
            return received(true);
        }
        boolean ok;
        if (input < 0) {
            // A "hello" without an input: the watch asks for labels and status.
            Remote.log(this, "Watch said hello");
            remoteOpen = true;
            TapService.checkAway();
            Remote.clearProblem();
            greet(pebblePackage, watchId);
            ok = true;
        } else {
            if (!remoteOpen) TapService.checkAway();
            remoteOpen = true;  // a press proves it, even if this app was restarted since it opened
            Inputs.Key key = Inputs.get(this, input);
            if (key.label.equals(Inputs.SHOW_CARD)) {
                showCard(pebblePackage, watchId);
                return received(true);
            }
            ok = Remote.deliver(this, key);
            String name = input < Inputs.COUNT ? Inputs.NAMES[input]
                    : input == Inputs.SCROLL_UP || input == Inputs.SCROLL_DOWN ? "Scroll gesture" : "input " + input;
            Remote.log(this, name + " → " + (key.isNone() ? "nothing" : key.label) + ": "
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

    /** Tells the watch everything it shows. The deck's name comes after, as AnkiDroid may be asleep. */
    private void greet(String pebblePackage, String watchId) {
        WatchLink.send(this, pebblePackage, watchId, WatchLink.statusAndLabels(this));
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Start.refreshName(ListenerService.this);
                    Start.countAgain(ListenerService.this);
                    Pocket.showAgain();
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't get the deck's name: " + e);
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
    private void start(final String pebblePackage, final String watchId, final int input, final int line) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                Bundle answer;
                try {
                    answer = line >= 0 ? Start.start(ListenerService.this, line)
                            : input == Inputs.START ? Start.start(ListenerService.this) : Start.list(ListenerService.this);
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't start from the watch: " + e);
                    answer = new Bundle();
                    WatchLink.putInt(answer, WatchLink.KEY_STATUS, Start.NO_DECK);
                }
                WatchLink.send(ListenerService.this, pebblePackage, watchId, answer);
            }
        });
    }

    /** Sends the card to the watch, once the press itself has been answered. */
    private void showCard(final String pebblePackage, final String watchId) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                Bundle card = null;
                try {
                    card = WatchLink.card(ListenerService.this);
                } catch (RuntimeException e) {
                    Remote.log(ListenerService.this, "Couldn't get the card for the watch: " + e);
                }
                Remote.log(ListenerService.this, "Show card: " + (card == null ? "no card found" : "sent"));
                if (card == null) {
                    card = new Bundle();
                    WatchLink.putInt(card, WatchLink.KEY_STATUS, TapService.NOT_FOUND);
                }
                WatchLink.send(ListenerService.this, pebblePackage, watchId, card);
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
