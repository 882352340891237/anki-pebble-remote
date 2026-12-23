package com.reviewremote.helper;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.Parcel;

import rikka.shizuku.Shizuku;

/**
 * App-side half of the key sender. It keeps a connection to {@link InjectService}, which Shizuku
 * runs with shell rights, and forwards key presses to it.
 *
 * Status codes (also sent to the watch, see watchapp main.c STATUS_*):
 * 0 ready, 1 Shizuku is not running, 2 Shizuku permission not granted yet, 3 still connecting.
 */
public final class Injector {
    public static final int READY = 0;
    public static final int NO_SHIZUKU = 1;
    public static final int NO_PERMISSION = 2;
    public static final int CONNECTING = 3;

    private static Injector instance;

    private final Context context;
    private final Shizuku.UserServiceArgs args;
    private volatile IBinder service;
    private boolean binding;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (binder != null && binder.pingBinder()) service = binder;
            binding = false;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            service = null;
            binding = false;
        }
    };

    private Injector(Context context) {
        this.context = context.getApplicationContext();
        args = new Shizuku.UserServiceArgs(new ComponentName(this.context, InjectService.class))
                .daemon(false)
                .processNameSuffix("keys")
                .debuggable(false)
                .version(1);
        Shizuku.addBinderReceivedListenerSticky(new Shizuku.OnBinderReceivedListener() {
            @Override
            public void onBinderReceived() {
                connect();
            }
        });
        Shizuku.addBinderDeadListener(new Shizuku.OnBinderDeadListener() {
            @Override
            public void onBinderDead() {
                service = null;
                binding = false;
            }
        });
    }

    public static synchronized Injector get(Context context) {
        if (instance == null) instance = new Injector(context);
        return instance;
    }

    public int status() {
        if (!Shizuku.pingBinder()) return NO_SHIZUKU;
        if (Shizuku.isPreV11() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            return NO_PERMISSION;
        }
        if (service == null || !service.pingBinder()) {
            connect();
            return CONNECTING;
        }
        // Key mode works: remember it (for the restart reminder) and clear any reminder.
        ShizukuReminder.markUsed(context);
        ShizukuReminder.cancel(context);
        return READY;
    }

    /** Starts the key service if Shizuku is running and allowed. Safe to call often. */
    public synchronized void connect() {
        if (binding || (service != null && service.pingBinder())) return;
        try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()
                    || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return;
            binding = true;
            Shizuku.bindUserService(args, connection);
        } catch (RuntimeException e) {
            binding = false;
        }
    }

    /**
     * Sends one key press (down and up). Waits up to about a second for the key service to start
     * if it is not running yet. Call from a background thread.
     */
    public boolean sendKey(Inputs.Key key) {
        if (key.isNone()) return true;
        for (int i = 0; i < 20 && service == null; i++) {
            connect();
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                return false;
            }
        }
        IBinder s = service;
        if (s == null) return false;
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(InjectService.DESCRIPTOR);
            data.writeInt(key.code);
            data.writeInt(key.meta);
            s.transact(InjectService.TX_KEY, data, reply, 0);
            reply.readException();
            return reply.readInt() == 1;
        } catch (Exception e) {
            service = null;
            return false;
        } finally {
            data.recycle();
            reply.recycle();
        }
    }
}
