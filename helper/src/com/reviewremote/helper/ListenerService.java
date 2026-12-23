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
        Injector.get(this).connect();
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

        if ("APP_OPENED".equals(action)) {
            Remote.log(this, "Watch opened Review Remote");
            Remote.clearProblem();
            Injector.get(this).connect();
            WatchLink.send(this, pebblePackage, watchId, WatchLink.statusAndLabels(this));
            return new Bundle();
        }
        if ("APP_CLOSED".equals(action)) {
            Remote.log(this, "Watch closed Review Remote");
            return new Bundle();
        }
        if (!"ACTION_RECEIVE_DATA_FROM_WATCH".equals(action)) {
            Remote.log(this, "Unknown request from the Pebble app: " + action);
            return new Bundle();
        }

        Bundle dict = data.getBundle("DATA_DICTIONARY");
        int input = dict == null ? -1 : WatchLink.getInt(dict, WatchLink.KEY_INPUT);
        boolean ok;
        if (input < 0) {
            // A "hello" without an input: the watch asks for labels and status.
            Remote.log(this, "Watch said hello");
            Remote.clearProblem();
            WatchLink.send(this, pebblePackage, watchId, WatchLink.statusAndLabels(this));
            ok = true;
        } else {
            Inputs.Key key = Inputs.get(this, input);
            ok = Remote.deliver(this, key);
            String name = input < Inputs.COUNT ? Inputs.NAMES[input] : "input " + input;
            Remote.log(this, name + " → " + (key.isNone() ? "nothing" : key.label) + ": "
                    + (ok ? "done" : "failed, " + Remote.describe(Remote.status(this))
                    + (Remote.status(this) == TapService.NOT_FOUND ? "\n   top bar: " + TapService.lastMiss : "")));
            if (!ok) {
                // Tell the watch why, so it can show "start Shizuku" and so on.
                Bundle status = new Bundle();
                WatchLink.putInt(status, WatchLink.KEY_STATUS, Remote.status(this));
                WatchLink.send(this, pebblePackage, watchId, status);
            }
        }
        Bundle receiveResult = new Bundle();
        receiveResult.putString("TYPE", ok ? "ACK" : "NACK");
        Bundle out = new Bundle();
        out.putBundle("TRANSMISSION_RESULTS", receiveResult);
        return out;
    }
}
