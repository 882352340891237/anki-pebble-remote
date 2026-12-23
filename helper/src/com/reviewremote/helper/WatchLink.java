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
    public static final int KEY_LABEL0 = 10;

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

    /** Reads an int from a received dictionary bundle, or -1. */
    static int getInt(Bundle dict, int key) {
        String type = dict.getString(key + "_TYPE");
        if (type == null || type.equals("String") || type.equals("ByteArray")) return -1;
        return (int) dict.getLong(key + "_VALUE", -1);
    }

    /** Builds the message that tells the watch the helper status and every input's label. */
    static Bundle statusAndLabels(Context c) {
        Bundle dict = new Bundle();
        putInt(dict, KEY_STATUS, Remote.status(c));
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
        final Context c = context.getApplicationContext();
        final Bundle request = new Bundle();
        request.putString("ACTION", "SEND_DATA_TO_WATCH");
        request.putString("WATCHAPP_UUID", APP_UUID);
        request.putBundle("DATA_DICTIONARY", dict);
        if (watchId != null) request.putStringArray("WATCHES_ID", new String[] {watchId});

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
            // Pebble app refused the binding; nothing more to do.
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
