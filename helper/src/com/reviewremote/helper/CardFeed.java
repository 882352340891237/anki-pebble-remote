package com.reviewremote.helper;

import android.content.Context;

import com.reviewremote.helper.wording.DeckTree;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Sends the card that is up to the other screens: the watch, and Android Auto. */
final class CardFeed {
    private final Context context;
    /** One after the other, so that the newest card is also the last to arrive. */
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    /** The card and side that each screen has, so that nothing is sent twice. "": nothing yet. */
    private volatile String onWatch = "", inCar = "";

    CardFeed(Context context) {
        this.context = context;
    }

    /** The watch no longer has the card. */
    void forgetWatch() {
        onWatch = "";
    }

    void forgetCar() {
        inCar = "";
    }

    /** Sends a side of a card where it is wanted. null: there are no more cards. */
    synchronized void show(final CardId card, final boolean showsAnswer, boolean isWantedOnWatch) {
        final String key = card + " " + showsAnswer;
        final boolean toWatch = RemoteState.isOpen() && isWantedOnWatch && !key.equals(onWatch);
        final boolean toCar = Settings.carMode(context) != CarDisplay.OFF && !key.equals(inCar);
        if (!toWatch && !toCar) return;
        if (toWatch) onWatch = key;
        if (toCar) inCar = key;
        run(new Runnable() {
            @Override
            public void run() {
                SpokenCards.PlainCard text = card == null ? new SpokenCards.PlainCard("", "No more cards for now.", "")
                        : SpokenCards.plain(context, card);
                if (text == null) return;
                String answer = showsAnswer ? text.answer : "";
                if (toCar) CarDisplay.show(context, DeckTree.shortName(text.deck), text.question, answer);
                if (!toWatch || !key.equals(onWatch)) return;  // the next card is up already
                for (String pebbleApp : WatchLink.pebbleApps(context)) {
                    WatchLink.sendCard(context, pebbleApp, null, text.deck, text.question, answer);
                }
            }
        });
    }

    /** Does something after the cards that are on their way. */
    void run(final Runnable task) {
        sender.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    EventLog.add(context, ReviewSession.LOG_NAME + "couldn't show the card: " + e);
                }
            }
        });
    }
}
