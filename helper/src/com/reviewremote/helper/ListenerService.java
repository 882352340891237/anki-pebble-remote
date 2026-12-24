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
 * Where messages from the watch arrive. The Pebble phone app binds to this service while the watchapp is open (intent
 * action io.rebble.pebblekit2.RECEIVE_DATA_FROM_WATCH, see the manifest). {@link WatchPresses} does the presses.
 *
 * Every message gets an answer that says whether it was done, and the watch waits for that before it sends the next
 * press. So anything slow that isn't the press itself comes after the answer.
 */
public class ListenerService extends Service {
    /**
     * Does everything the watch asks for, in order. Shared by all bindings: when the Pebble app connects again, Android
     * makes a new service while the last one may still have a press to finish.
     */
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** The watch was open before this app knew: it needs everything again. Only for the worker. */
    private static boolean mustGreet;

    private final UniversalRequestResponse.Stub binder = new UniversalRequestResponse.Stub() {
        @Override
        public void request(final Bundle request, final SendDataCallback callback) {
            final String pebbleApp = callingPebbleApp();
            worker.execute(new Runnable() {
                @Override
                public void run() {
                    answer(request, pebbleApp, callback);
                }
            });
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    /**
     * The package of the Pebble app that is calling, or null if some other app is: that must not grade cards. There is
     * more than one Pebble app, so any app that offers Pebble's service counts as one.
     */
    private String callingPebbleApp() {
        String[] packages = getPackageManager().getPackagesForUid(Binder.getCallingUid());
        if (packages != null) for (String name : packages) if (WatchLink.pebbleApps(this).contains(name)) return name;
        EventLog.add(this, "Refused a message from an app that is not the Pebble app: " + (packages == null ? "unknown" : packages[0]));
        return null;
    }

    private void answer(Bundle request, String pebbleApp, SendDataCallback callback) {
        Bundle answer = new Bundle();
        try {
            if (pebbleApp != null) answer = handle(request, pebbleApp);
        } catch (RuntimeException e) {
            EventLog.add(this, "Couldn't do what the watch asked: " + e);
            answer = received(false);
        }
        try {
            callback.onResult(answer);
        } catch (Exception ignored) {
            // the Pebble app went away
        }
        if (mustGreet) greet(pebbleApp, request.getString("WATCH_ID"));
        mustGreet = false;
    }

    /** The answer to a message from the watch: whether what it asked for was done. */
    private static Bundle received(boolean isDone) {
        Bundle result = new Bundle();
        result.putString("TYPE", isDone ? "ACK" : "NACK");
        Bundle answer = new Bundle();
        answer.putBundle("TRANSMISSION_RESULTS", result);
        return answer;
    }

    private Bundle handle(Bundle request, String pebbleApp) {
        String action = String.valueOf(request.getString("ACTION")), watchapp = request.getString("WATCHAPP_UUID");
        if (!WatchLink.APP_UUID.equalsIgnoreCase(watchapp)) {
            EventLog.add(this, "Ignored " + action + " for another watchapp (" + watchapp + ")");
            return new Bundle();
        }
        String watchId = request.getString("WATCH_ID");
        WatchInfo.heardNow(this);
        ReviewSession.attach(this);  // also without tap mode: then reviews go through AnkiDroid's API only

        switch (action) {
            case "APP_OPENED":
                EventLog.add(this, "Watch opened Hands-free Review");
                RemoteState.opened();
                remoteIsOpen();
                WatchPresses.forgetProblem();
                greet(pebbleApp, watchId);
                return new Bundle();
            case "APP_CLOSED":
                EventLog.add(this, "Watch closed Hands-free Review");
                RemoteState.closed();
                TapService.watchForLeaving();
                // Nobody can press Undo now, and Android may end this app before the review ends by itself.
                afterAnswer("Couldn't send the last grade", new Runnable() {
                    @Override
                    public void run() {
                        ReviewSession.sendHeldGradeNow();
                    }
                });
                return new Bundle();
            case "ACTION_RECEIVE_DATA_FROM_WATCH":
                Bundle message = request.getBundle("DATA_DICTIONARY");
                return received(handleMessage(message == null ? new Bundle() : message, pebbleApp, watchId));
            default:
                EventLog.add(this, "Unknown request from the Pebble app: " + action);
                return new Bundle();
        }
    }

    /** A message from the watchapp itself. Returns whether what it asks for was done. */
    private boolean handleMessage(Bundle message, String pebbleApp, String watchId) {
        int input = WatchLink.getInt(message, WatchLink.KEY_INPUT), deckLine = WatchLink.getInt(message, WatchLink.KEY_START_DECK);
        if (input < 0 && deckLine < 0) {
            sayHello(message, pebbleApp, watchId);
            return true;
        }
        IdleCloser.used();
        if (!RemoteState.isOpen()) {  // this app was restarted since the remote opened
            RemoteState.heardFrom();
            remoteIsOpen();
            mustGreet = true;
        }
        if (deckLine >= 0) {
            mustGreet = false;  // the answer says it all
            startDeck(deckLine, WatchLink.getText(message, WatchLink.KEY_DECKS), pebbleApp, watchId);
            return true;
        }
        switch (input) {
            case WatchInputs.DECK_LIST:
                sendDecks(pebbleApp, watchId);
                return true;
            case WatchInputs.VOICE_SWITCH:
                switchVoice();
                return true;
            case WatchInputs.KEEP_CARD:
                RemoteState.setKeepsCard(true);
                sendCard();
                return true;
            case WatchInputs.DROP_CARD:
                RemoteState.setKeepsCard(false);
                return true;
            default:
                return press(input, pebbleApp, watchId);
        }
    }

    private boolean press(int input, String pebbleApp, String watchId) {
        String action = WatchInputs.action(this, input);
        if (action.equals(Actions.VOICE)) {
            switchVoice();
            return true;
        }
        if (action.equals(Actions.SHOW_CARD)) {
            showCard(pebbleApp, watchId);
            return true;
        }
        boolean isDone = WatchPresses.deliver(this, action);
        int status = Status.now(this);
        String result = isDone ? "done" : "failed, " + Status.describe(status);
        AnkiScreen screen = TapService.screen();
        if (!isDone && status == Status.BUTTON_NOT_FOUND && screen != null) result += "\n   top bar: " + screen.topBar();
        EventLog.add(this, WatchInputs.name(input) + " \u2192 " + (action.equals(Actions.NONE) ? "nothing" : action) + ": " + result);
        if (!isDone) WatchLink.sendStatus(this, pebbleApp, watchId, status);  // so that the watch can say why
        return isDone;
    }

    /** The watch asks for its labels and settings, and says how much room it has for a card. */
    private void sayHello(Bundle message, String pebbleApp, String watchId) {
        EventLog.add(this, "Watch said hello");
        WatchInfo.setCardRoom(this, WatchLink.getInt(message, WatchLink.KEY_STATUS));
        RemoteState.heardFrom();
        remoteIsOpen();
        WatchPresses.forgetProblem();
        greet(pebbleApp, watchId);
    }

    private void remoteIsOpen() {
        TapService.watchForLeaving();
        IdleCloser.opened(this);
    }

    /** The watch hears back through its screen settings. */
    private void switchVoice() {
        boolean isMuted = !Settings.isMuted(this);
        EventLog.add(this, "Watch turned reading aloud " + (isMuted ? "off" : "on"));
        VoiceSwitch.setMuted(this, isMuted);
    }

    // ------------------------------------------------------------------ after the answer

    /** Does something once the watch has its answer. problem: what the log says if it fails. */
    private void afterAnswer(final String problem, final Runnable task) {
        worker.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    EventLog.add(ListenerService.this, problem + ": " + e);
                }
            }
        });
    }

    /** Tells the watch everything it shows. The card comes last, as AnkiDroid may be asleep. */
    private void greet(String pebbleApp, String watchId) {
        WatchLink.send(this, pebbleApp, watchId, WatchLink.greeting(this));
        afterAnswer("Couldn't get the card or the cards left", new Runnable() {
            @Override
            public void run() {
                WatchUpdates.sendCountsAgain(ListenerService.this);
                ReviewSession.showOnWatchAgain();
            }
        });
    }

    /** Sends the card that is up, if the watch is to show cards. */
    private void sendCard() {
        afterAnswer("Couldn't show the card", new Runnable() {
            @Override
            public void run() {
                ReviewSession.showOnWatchAgain();
            }
        });
    }

    private void sendDecks(final String pebbleApp, final String watchId) {
        afterAnswer("Couldn't start from the watch", new Runnable() {
            @Override
            public void run() {
                try {
                    WatchLink.send(ListenerService.this, pebbleApp, watchId, DeckStarter.deckList(ListenerService.this));
                } catch (RuntimeException e) {
                    WatchLink.sendStatus(ListenerService.this, pebbleApp, watchId, Status.NO_DECK);
                    throw e;
                }
            }
        });
    }

    private void startDeck(final int line, final String name, final String pebbleApp, final String watchId) {
        afterAnswer("Couldn't start from the watch", new Runnable() {
            @Override
            public void run() {
                try {
                    WatchLink.send(ListenerService.this, pebbleApp, watchId, DeckStarter.start(ListenerService.this, line, name));
                } catch (RuntimeException e) {
                    WatchLink.sendStatus(ListenerService.this, pebbleApp, watchId, Status.NO_DECK);
                    throw e;
                }
                // By ear, the first card went out before this answer, and the watch drops cards from before it.
                if (ReviewSession.isRunning()) sendCard();
            }
        });
    }

    /** Sends the card that is up for a glance, whatever the settings. */
    private void showCard(final String pebbleApp, final String watchId) {
        afterAnswer("Couldn't show the card", new Runnable() {
            @Override
            public void run() {
                SpokenCards.PlainCard card = null;
                try {
                    card = ReviewSession.glance();
                } catch (RuntimeException e) {
                    EventLog.add(ListenerService.this, "Couldn't get the card for the watch: " + e);
                }
                EventLog.add(ListenerService.this, "Show card: " + (card == null ? "no card found" : "sent"));
                if (card == null) WatchLink.sendStatus(ListenerService.this, pebbleApp, watchId, Status.BUTTON_NOT_FOUND);
                else WatchLink.sendCard(ListenerService.this, pebbleApp, watchId, card.deck, card.question, card.answer);
            }
        });
    }
}
