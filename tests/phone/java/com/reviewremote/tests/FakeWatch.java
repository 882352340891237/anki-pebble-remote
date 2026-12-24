package com.reviewremote.tests;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.os.Bundle;
import android.os.RemoteException;

import com.reviewremote.helper.ListenerService;

import org.json.JSONException;
import org.json.JSONObject;
import org.robolectric.Robolectric;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowApplication;
import org.robolectric.shadows.ShadowBinder;
import org.robolectric.shadows.ShadowPackageManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.rebble.pebblekit2.common.SendDataCallback;
import io.rebble.pebblekit2.common.UniversalRequestResponse;

/** The watch and the Pebble phone app between it and this app: bundles over two binders, as in PebbleKit Android 2. */
final class FakeWatch {
    static final String PEBBLE_APP = "coredevices.coreapp";
    private static final String WATCHAPP = "ecb6aecc-cfc9-40e4-b5a6-d8c991f3bce1";
    private static final int PEBBLE_UID = 10123;

    private final Transcript transcript;
    private final Map<Integer, String> keyNames = new TreeMap<>();
    private final UniversalRequestResponse listener;
    private final Queue<Runnable> waiting = new ConcurrentLinkedQueue<>();

    FakeWatch(Application app, Transcript transcript) {
        this.transcript = transcript;
        readKeyNames();
        install(app);
        ShadowApplication shadow = Shadows.shadowOf(app);
        shadow.setComponentNameAndServiceForBindService(new ComponentName(PEBBLE_APP, "Bridge"), new UniversalRequestResponse.Stub() {
            @Override
            public void request(Bundle request, SendDataCallback callback) throws RemoteException {
                fromPhone(request);
                callback.onResult(new Bundle());
            }
        });
        listener = UniversalRequestResponse.Stub.asInterface(Robolectric.buildService(ListenerService.class).create().get().onBind(new Intent()));
    }

    /** The Pebble app, as far as Android's list of installed apps goes. */
    static void install(Application app) {
        ShadowPackageManager packages = Shadows.shadowOf(app.getPackageManager());
        PackageInfo pebble = new PackageInfo();
        pebble.packageName = PEBBLE_APP;
        pebble.applicationInfo = new ApplicationInfo();
        pebble.applicationInfo.packageName = PEBBLE_APP;
        packages.installPackage(pebble);
        packages.setPackagesForUid(PEBBLE_UID, PEBBLE_APP);
        ResolveInfo bridge = new ResolveInfo();
        bridge.serviceInfo = new ServiceInfo();
        bridge.serviceInfo.packageName = PEBBLE_APP;
        bridge.serviceInfo.name = "Bridge";
        bridge.serviceInfo.applicationInfo = pebble.applicationInfo;
        packages.addResolveInfoForIntent(new Intent("io.rebble.pebblekit2.SEND_DATA_TO_WATCH"), bridge);
    }

    private void readKeyNames() {
        try {
            JSONObject keys = new JSONObject(new String(Files.readAllBytes(Paths.get(System.getProperty("package.json"))), StandardCharsets.UTF_8))
                    .getJSONObject("pebble").getJSONObject("messageKeys");
            for (Iterator<String> i = keys.keys(); i.hasNext(); ) {
                String name = i.next();
                keyNames.put(keys.getInt(name), name);
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- From the watch

    void open() {
        send("APP_OPENED", new Bundle());
    }

    void close() {
        send("APP_CLOSED", new Bundle());
    }

    /** The watch app asks for everything, and says how much room it has for a card. */
    void hello(int room) {
        Bundle dict = new Bundle();
        put(dict, 1, room);
        send("ACTION_RECEIVE_DATA_FROM_WATCH", dict);
    }

    /** Presses made at once. Like the watch app, sends one when the one before it was done, and drops the rest if one fails. */
    void fast(int... numbers) {
        for (int number : numbers) waiting.add(() -> input(number));
        sendNext();
    }

    private void sendNext() {
        Runnable next = waiting.poll();
        if (next != null) next.run();
    }

    void input(int number) {
        Bundle dict = new Bundle();
        put(dict, 0, number);
        send("ACTION_RECEIVE_DATA_FROM_WATCH", dict);
    }

    void startDeck(int line, String name) {
        Bundle dict = new Bundle();
        put(dict, 29, line);
        dict.putString("30_TYPE", "String");
        dict.putString("30_VALUE", name);
        send("ACTION_RECEIVE_DATA_FROM_WATCH", dict);
    }

    private static void put(Bundle dict, int key, int value) {
        dict.putString(key + "_TYPE", "Int32");
        dict.putLong(key + "_VALUE", value);
    }

    private void send(String action, Bundle dict) {
        send(action, dict, WATCHAPP, PEBBLE_UID);
    }

    void send(String action, Bundle dict, String watchapp, int uid) {
        Bundle request = new Bundle();
        request.putString("ACTION", action);
        request.putString("WATCHAPP_UUID", watchapp);
        request.putString("WATCH_ID", "watch-1");
        request.putBundle("DATA_DICTIONARY", dict);
        ShadowBinder.setCallingUid(uid);
        try {
            listener.request(request, new SendDataCallback.Stub() {
                @Override
                public void onResult(Bundle result) {
                    Bundle outcome = result.getBundle("TRANSMISSION_RESULTS");
                    String answer = outcome == null ? "none" : outcome.getString("TYPE");
                    transcript.add("answer", answer);
                    if (answer.equals("ACK")) sendNext();
                    if (answer.equals("NACK")) waiting.clear();
                }
            });
        } catch (RemoteException e) {
            throw new IllegalStateException(e);
        } finally {
            ShadowBinder.reset();
        }
    }

    // ---- To the watch

    private void fromPhone(Bundle request) {
        String action = request.getString("ACTION");
        Bundle dict = request.getBundle("DATA_DICTIONARY");
        if (dict == null) {
            transcript.add("watch", action);
            return;
        }
        StringBuilder all = new StringBuilder();
        StringBuilder labels = new StringBuilder();
        for (Map.Entry<Integer, String> key : keyNames.entrySet()) {
            String type = dict.getString(key.getKey() + "_TYPE");
            if (type == null) continue;
            String value = value(dict.get(key.getKey() + "_VALUE"));
            if (key.getValue().startsWith("LABEL")) {
                labels.append(labels.length() == 0 ? "" : ", ").append(value.isEmpty() ? "-" : value);
                continue;
            }
            all.append(' ').append(key.getValue()).append('=').append(value);
        }
        if (labels.length() > 0) all.append(" labels=").append(labels);
        // Cards, counts and whether a review is open are sent from different threads: their order isn't certain.
        String message = all.toString().trim();
        if (message.startsWith("REVIEW_OPEN")) {
            String[] parts = message.split(" ");
            transcript.state("watch review", parts[0]);
            if (parts.length > 1 && !parts[1].equals("COUNTS=")) transcript.state("watch counts", parts[1]);
        } else if (message.startsWith("COUNTS")) {
            transcript.state("watch counts", message);
        } else {
            transcript.add(message.startsWith("CARD") ? "watch card" : "watch", message);
            if (message.contains("REVIEW_OPEN=")) transcript.known("watch review", message.replaceAll(".*(REVIEW_OPEN=\\d).*", "$1"));
        }
    }

    private static String value(Object value) {
        if (value instanceof byte[]) {
            byte[] bytes = (byte[]) value;
            int ink = 0;
            for (byte b : bytes) ink += Integer.bitCount(b & 255);
            return bytes.length + " bytes" + (ink > 0 ? "" : " (blank)");
        }
        return String.valueOf(value).replace("\n", "|").replace("\t", "~");
    }
}
