package com.reviewremote.helper;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.IBinder;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.rebble.pebblekit2.common.SendDataCallback;
import io.rebble.pebblekit2.common.UniversalRequestResponse;

/**
 * Talks to the watchapp through the Pebble phone app, using the PebbleKit Android 2 protocol (bundles over the
 * UniversalRequestResponse binder). Written by hand to keep the app small and free of Kotlin; the bundle layout matches
 * io.rebble.pebblekit2 1.3.2.
 */
final class WatchLink {
    private WatchLink() {}

    /** Watchapp UUID, same as watchapp/package.json. */
    static final String APP_UUID = "ecb6aecc-cfc9-40e4-b5a6-d8c991f3bce1";
    private static final String SEND_DATA = "io.rebble.pebblekit2.SEND_DATA_TO_WATCH";

    // Message keys, same numbers as "messageKeys" in watchapp/package.json. 2 and 27 are no longer used.
    static final int KEY_INPUT = 0, KEY_STATUS = 1;
    private static final int KEY_BUZZES = 3, KEY_BUZZ_STRENGTH = 4, KEY_DISPLAY = 5, KEY_SCROLL_MODE = 6;
    /** A card: a heading, the question, and the answer ("" while it isn't shown). */
    private static final int KEY_CARD_HEADING = 7, KEY_CARD_QUESTION = 8, KEY_CARD_ANSWER = 9;
    /** What the first input does. The other inputs follow. */
    private static final int KEY_FIRST_LABEL = 10;
    /** Starting a review from the watch (see {@link DeckStarter}). */
    static final int KEY_REVIEW_OPEN = 28, KEY_START_DECK = 29, KEY_DECKS = 30;
    /** Cards left in the open deck, "new,learning,review", or "" if not known. */
    static final int KEY_COUNTS = 31;
    /** The card as a picture, in parts (see {@link WatchCardText}). */
    private static final int KEY_CARD_PICTURE = 32;

    /** How much of a picture goes in one message, in bytes. */
    private static final int PICTURE_PART = 850;
    /** What the watch has room for, in bytes: the heading above a card, and each side of the card. */
    private static final int HEADING_BYTES = 90, SIDE_BYTES = 1000;
    private static final int PICTURE_PART_SECONDS = 5;

    /** Counts the cards sent, so that the parts of a picture stop when there is a newer card. */
    private static final AtomicInteger cardsSent = new AtomicInteger();

    /** Packages of the installed Pebble phone apps (the official app, microPebble...). */
    static List<String> pebbleApps(Context c) {
        List<String> packages = new ArrayList<>();
        for (ResolveInfo service : c.getPackageManager().queryIntentServices(new Intent(SEND_DATA), 0)) {
            String name = service.serviceInfo.packageName;
            if (!packages.contains(name)) packages.add(name);
        }
        return packages;
    }

    // ------------------------------------------------------------------ messages (PebbleKit 2 calls them dictionaries)

    static void putInt(Bundle message, int key, int value) {
        message.putString(key + "_TYPE", "Int32");
        message.putLong(key + "_VALUE", value);
    }

    static void putText(Bundle message, int key, String value) {
        message.putString(key + "_TYPE", "String");
        message.putString(key + "_VALUE", value);
    }

    private static void putBytes(Bundle message, int key, byte[] value) {
        message.putString(key + "_TYPE", "ByteArray");
        message.putByteArray(key + "_VALUE", value);
    }

    /** -1 if the message has no such number. */
    static int getInt(Bundle message, int key) {
        String type = message.getString(key + "_TYPE");
        if (type == null || type.equals("String") || type.equals("ByteArray")) return -1;
        return (int) message.getLong(key + "_VALUE", -1);
    }

    /** "" if the message has no such text. */
    static String getText(Bundle message, int key) {
        String text = "String".equals(message.getString(key + "_TYPE")) ? message.getString(key + "_VALUE") : null;
        return text == null ? "" : text;
    }

    /** Cuts a text to this many bytes, with "\u2026" at the end, without cutting a character in two. */
    static String fit(String text, int mostBytes) {
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            int letter = text.codePointAt(i), size = letter < 0x80 ? 1 : letter < 0x800 ? 2 : letter < 0x10000 ? 3 : 4;
            if (bytes + size > mostBytes - 3) {
                // Room for "\u2026" is only needed if the rest doesn't fit.
                int all = bytes + text.substring(i).getBytes(StandardCharsets.UTF_8).length;
                return all <= mostBytes ? text : text.substring(0, i).trim() + "\u2026";
            }
            bytes += size;
            i += Character.charCount(letter);
        }
        return text;
    }

    // ------------------------------------------------------------------ what the watch is told

    /** Sends a card: as text, or as a picture if the watch has no letters for it. Not for the main thread. */
    static void sendCard(Context c, String pebbleApp, String watchId, String heading, String question, String answer) {
        int number = cardsSent.incrementAndGet();
        Bundle message = new Bundle();
        putText(message, KEY_CARD_HEADING, fit(WatchCardText.name(heading), HEADING_BYTES));
        String plainQuestion = WatchCardText.plain(question), plainAnswer = WatchCardText.plain(answer);
        if (!WatchInfo.showsPictures(c) || !WatchCardText.needsPicture(plainQuestion + plainAnswer)) {
            putText(message, KEY_CARD_QUESTION, fit(plainQuestion, SIDE_BYTES));
            putText(message, KEY_CARD_ANSWER, fit(plainAnswer, SIDE_BYTES));
            send(c, pebbleApp, watchId, message);
            return;
        }
        WatchCardText picture = WatchCardText.draw(question, answer, WatchInfo.cardWidth(c), WatchInfo.cardHeight(c),
                SpokenCards.languageOfDeck(c, heading));
        // The texts only say which sides there are.
        putText(message, KEY_CARD_QUESTION, "?");
        putText(message, KEY_CARD_ANSWER, answer.isEmpty() ? "" : "!");
        for (int start = 0; start < picture.size() && number == cardsSent.get(); start += PICTURE_PART) {
            putBytes(message, KEY_CARD_PICTURE, picture.part(number & 255, start, PICTURE_PART));
            if (!sendAndWait(c, pebbleApp, watchId, message)) return;
            message = new Bundle();
        }
    }

    /** Everything a remote that has just opened shows, apart from the card: status, settings, the review, and what each input does. */
    static Bundle greeting(Context c) {
        Bundle message = new Bundle();
        putInt(message, KEY_STATUS, Status.now(c));
        putInt(message, KEY_BUZZES, Settings.buzzes(c));
        putInt(message, KEY_BUZZ_STRENGTH, Settings.buzzStrength(c));
        putInt(message, KEY_DISPLAY, Settings.displayForWatch(c));
        putInt(message, KEY_SCROLL_MODE, Settings.scrollMode(c));
        WatchUpdates.putReviewOpen(message, TapService.isReviewOpen());
        for (int input = 0; input < WatchInputs.COUNT; input++) {
            String action = WatchInputs.action(c, input);
            putText(message, KEY_FIRST_LABEL + input, action.equals(Actions.VOICE) ? "Voice" : action);  // short enough for the watch
        }
        return message;
    }

    /** Sends the watch its screen settings again, if the remote is open: reading aloud went off or on. */
    static void sendDisplay(Context c) {
        if (!RemoteState.isOpen()) return;
        Bundle message = new Bundle();
        putInt(message, KEY_DISPLAY, Settings.displayForWatch(c));
        sendToAll(c, message);
    }

    static void sendStatus(Context c, String pebbleApp, String watchId, int status) {
        Bundle message = new Bundle();
        putInt(message, KEY_STATUS, status);
        send(c, pebbleApp, watchId, message);
    }

    // ------------------------------------------------------------------ sending

    /** Sends a message to every watch, through every Pebble app. Doesn't wait, and doesn't tell if it fails. */
    static void sendToAll(Context c, Bundle message) {
        for (String pebbleApp : pebbleApps(c)) send(c, pebbleApp, null, message);
    }

    /** The same for one watch, or all of them if watchId is null. */
    static void send(Context c, String pebbleApp, String watchId, Bundle message) {
        send(c, pebbleApp, watchId, message, null);
    }

    private static void send(Context c, String pebbleApp, String watchId, Bundle message, CountDownLatch done) {
        Bundle request = request("SEND_DATA_TO_WATCH");
        request.putBundle("DATA_DICTIONARY", message);
        if (watchId != null) request.putStringArray("WATCHES_ID", new String[] {watchId});
        request(c, pebbleApp, request, done);
    }

    /** Waits until the watch has the message: parts of a picture must arrive in order. */
    private static boolean sendAndWait(Context c, String pebbleApp, String watchId, Bundle message) {
        CountDownLatch done = new CountDownLatch(1);
        send(c, pebbleApp, watchId, message, done);
        try {
            return done.await(PICTURE_PART_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            return false;
        }
    }

    /** Opens the remote on the watch. Does nothing if it is already open. */
    static void openRemote(Context c) {
        RemoteState.askedToOpen();
        startOrStop(c, "START_APP");
    }

    /** Closes the remote, so that the watch goes back to its watchface. */
    static void closeRemote(Context c) {
        RemoteState.closing();
        startOrStop(c, "STOP_APP");
    }

    private static void startOrStop(Context c, String action) {
        List<String> pebbleApps = pebbleApps(c);
        if (!pebbleApps.isEmpty()) request(c, pebbleApps.get(0), request(action), null);  // the first Pebble app is enough
    }

    private static Bundle request(String action) {
        Bundle request = new Bundle();
        request.putString("ACTION", action);
        request.putString("WATCHAPP_UUID", APP_UUID);
        return request;
    }

    private static void request(Context context, String pebblePackage, final Bundle request, final CountDownLatch done) {
        final Context c = context.getApplicationContext();

        Intent intent = new Intent(SEND_DATA).setPackage(pebblePackage);
        ServiceConnection conn = new ServiceConnection() {
            @Override
            public void onServiceConnected(ComponentName name, IBinder binder) {
                final ServiceConnection self = this;
                try {
                    UniversalRequestResponse.Stub.asInterface(binder).request(request,
                            new SendDataCallback.Stub() {
                                @Override
                                public void onResult(Bundle bundle) {
                                    if (done != null) done.countDown();
                                    unbind(c, self);
                                }
                            });
                } catch (Exception e) {
                    unbind(c, self);
                }
            }

            @Override
            public void onServiceDisconnected(ComponentName name) {
            }
        };
        try {
            if (!c.bindService(intent, conn, Context.BIND_AUTO_CREATE)) unbind(c, conn);
        } catch (SecurityException e) {
            unbind(c, conn);  // the Pebble app refused; Android still wants the connection released
        }
    }

    private static void unbind(Context c, ServiceConnection conn) {
        try {
            c.unbindService(conn);
        } catch (IllegalArgumentException ignored) {
            // already unbound
        }
    }
}
