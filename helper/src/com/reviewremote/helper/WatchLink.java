package com.reviewremote.helper;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.IBinder;

import java.util.ArrayList;
import java.util.List;

import io.rebble.pebblekit2.common.SendDataCallback;
import io.rebble.pebblekit2.common.UniversalRequestResponse;

/**
 * Talks to the watchapp through the Pebble phone app, using the PebbleKit Android 2 protocol
 * (bundles over the UniversalRequestResponse binder). Written by hand to keep the helper small and
 * free of Kotlin; the bundle layout matches io.rebble.pebblekit2 1.3.2.
 */
public final class WatchLink {
    private WatchLink() {}

    /** Watchapp UUID, same as watchapp/package.json. */
    public static final String APP_UUID = "ecb6aecc-cfc9-40e4-b5a6-d8c991f3bce1";

    static final String SEND_DATA = "io.rebble.pebblekit2.SEND_DATA_TO_WATCH";

    // Message keys, same numbers as watchapp/package.json "messageKeys".
    public static final int KEY_INPUT = 0;
    public static final int KEY_STATUS = 1;
    public static final int KEY_VIBES = 3;
    public static final int KEY_VIBE_LEVEL = 4;
    public static final int KEY_DISPLAY = 5;
    public static final int KEY_SCROLL = 6;
    /** The card for a glance: a heading, the question, and the answer ("" while it isn't shown). */
    public static final int KEY_CARD_TAG = 7;
    public static final int KEY_CARD_Q = 8;
    public static final int KEY_CARD_A = 9;
    public static final int KEY_LABEL0 = 10;
    /** Starting a review from the watch (see Start). */
    public static final int KEY_DECK_NAME = 27;
    public static final int KEY_REVIEW_OPEN = 28;
    public static final int KEY_START_DECK = 29;
    public static final int KEY_DECKS = 30;
    /** Cards left in the open deck, "new,learning,review", or "" if not known. */
    public static final int KEY_COUNTS = 31;
    /** Room on the watch for the deck's name above a card, in bytes. */
    private static final int TAG_TEXT = 90;
    /** The watch keeps this much of each text, in bytes. */
    private static final int CARD_TEXT = 239;

    /** Packages of the installed Pebble phone apps (the official app, microPebble...). */
    public static List<String> pebbleApps(Context c) {
        List<String> out = new ArrayList<>();
        for (ResolveInfo ri : c.getPackageManager().queryIntentServices(new Intent(SEND_DATA), 0)) {
            String p = ri.serviceInfo.packageName;
            if (!out.contains(p)) out.add(p);
        }
        return out;
    }

    /** Puts an int into a PebbleKit 2 dictionary bundle. */
    static void putInt(Bundle dict, int key, int value) {
        dict.putString(key + "_TYPE", "Int32");
        dict.putLong(key + "_VALUE", value);
    }

    static void putText(Bundle dict, int key, String value) {
        dict.putString(key + "_TYPE", "String");
        dict.putString(key + "_VALUE", value);
    }

    /** Cuts a text to what the watch has room for, without cutting a character in two. */
    static String fit(String s) {
        return fit(s, CARD_TEXT);
    }

    static String fit(String s, int max) {
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i), n = cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
            if (bytes + n > max - 3) {
                // Room for "…" is only needed if the rest doesn't fit.
                int all = bytes + s.substring(i).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                return all <= max ? s : s.substring(0, i).trim() + "\u2026";
            }
            bytes += n;
            i += Character.charCount(cp);
        }
        return s;
    }

    /** The message for a glance at the card, or null if no card can be found. */
    static Bundle card(Context c) {
        String[] text = Pocket.glance(c);
        return text == null ? null : card(text[0], text[1], text[2]);
    }

    static Bundle card(String tag, String question, String answer) {
        Bundle dict = new Bundle();
        putText(dict, KEY_CARD_TAG, fit(tag, TAG_TEXT));
        putText(dict, KEY_CARD_Q, fit(question));
        putText(dict, KEY_CARD_A, fit(answer));
        return dict;
    }

    /** Reads an int from a received dictionary bundle, or -1. */
    static int getInt(Bundle dict, int key) {
        String type = dict.getString(key + "_TYPE");
        if (type == null || type.equals("String") || type.equals("ByteArray")) return -1;
        return (int) dict.getLong(key + "_VALUE", -1);
    }

    /** Builds the message that tells the watch the helper status, settings and every input's label. */
    static Bundle statusAndLabels(Context c) {
        Bundle dict = new Bundle();
        putInt(dict, KEY_STATUS, Remote.status(c));
        putInt(dict, KEY_VIBES, Inputs.vibes(c));
        putInt(dict, KEY_VIBE_LEVEL, Inputs.vibeLevel(c));
        putInt(dict, KEY_DISPLAY, Inputs.display(c));
        putInt(dict, KEY_SCROLL, Inputs.scrollMode(c));
        Start.describe(c, dict);
        for (int i = 0; i < Inputs.COUNT; i++) {
            Inputs.Key k = Inputs.get(c, i);
            putText(dict, KEY_LABEL0 + i, k.isNone() ? "" : k.label);
        }
        return dict;
    }

    /**
     * Sends a dictionary to the watchapp on one watch (or all watches if watchId is null).
     * Fire and forget: the result only matters for logging.
     */
    public static void send(Context context, String pebblePackage, String watchId, Bundle dict) {
        Bundle request = new Bundle();
        request.putString("ACTION", "SEND_DATA_TO_WATCH");
        request.putString("WATCHAPP_UUID", APP_UUID);
        request.putBundle("DATA_DICTIONARY", dict);
        if (watchId != null) request.putStringArray("WATCHES_ID", new String[] {watchId});
        request(context, pebblePackage, request);
    }

    /** Asks the Pebble app to open the remote on the watch (does nothing if it is already open). */
    public static void startApp(Context context) {
        ask(context, "START_APP");
    }

    /** Asks the Pebble app to close the remote, so the watch goes back to its watchface. */
    public static void stopApp(Context context) {
        ask(context, "STOP_APP");
    }

    private static void ask(Context context, String action) {
        List<String> apps = pebbleApps(context);
        if (apps.isEmpty()) return;
        Bundle request = new Bundle();
        request.putString("ACTION", action);
        request.putString("WATCHAPP_UUID", APP_UUID);
        request(context, apps.get(0), request);  // the first Pebble app is enough
    }

    private static void request(Context context, String pebblePackage, final Bundle request) {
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
