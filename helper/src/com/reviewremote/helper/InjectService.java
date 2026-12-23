package com.reviewremote.helper;

import android.os.Binder;
import android.os.Parcel;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import java.lang.reflect.Method;

/**
 * Runs in a separate process that Shizuku starts with shell (adb) rights, so it may inject key
 * events into whatever app is in front, the same way a USB or Bluetooth keyboard does. This is a
 * Shizuku "user service": Shizuku creates it with the no-argument constructor and hands its binder
 * back to {@link Injector}.
 *
 * Calls are plain binder transactions (no AIDL), so the app can be built without the AIDL tool:
 * TX_KEY carries (keyCode, metaState) and answers with 1 on success.
 */
public class InjectService extends Binder {
    public static final String DESCRIPTOR = "com.reviewremote.helper.InjectService";
    public static final int TX_KEY = FIRST_CALL_TRANSACTION + 1;
    /** Shizuku sends this code when the service should stop. */
    private static final int TX_DESTROY = 16777115;

    private Object inputManager;
    private Method inject;

    public InjectService() {
    }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
        if (code == TX_DESTROY) {
            System.exit(0);
            return true;
        }
        if (code == TX_KEY) {
            data.enforceInterface(DESCRIPTOR);
            int keyCode = data.readInt();
            int meta = data.readInt();
            boolean ok = sendKey(keyCode, meta);
            if (reply != null) {
                reply.writeNoException();
                reply.writeInt(ok ? 1 : 0);
            }
            return true;
        }
        try {
            return super.onTransact(code, data, reply, flags);
        } catch (android.os.RemoteException e) {
            return false;
        }
    }

    private boolean sendKey(int keyCode, int meta) {
        int source = KeyEvent.isGamepadButton(keyCode)
                ? InputDevice.SOURCE_GAMEPAD : InputDevice.SOURCE_KEYBOARD;
        long now = SystemClock.uptimeMillis();
        KeyEvent down = new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta,
                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_FROM_SYSTEM, source);
        KeyEvent up = KeyEvent.changeAction(down, KeyEvent.ACTION_UP);
        return injectEvent(down) && injectEvent(up);
    }

    /**
     * InputManagerGlobal (Android 14+) or InputManager (older) is a hidden API. Hidden API checks do
     * not apply in this shell process, so reflection is enough.
     */
    private boolean injectEvent(InputEvent event) {
        try {
            if (inject == null) {
                Class<?> cls;
                try {
                    cls = Class.forName("android.hardware.input.InputManagerGlobal");
                } catch (ClassNotFoundException e) {
                    cls = Class.forName("android.hardware.input.InputManager");
                }
                inputManager = cls.getMethod("getInstance").invoke(null);
                inject = cls.getMethod("injectInputEvent", InputEvent.class, int.class);
            }
            // 0 = INJECT_INPUT_EVENT_MODE_ASYNC: return at once, like a real keyboard.
            Object ok = inject.invoke(inputManager, event, 0);
            return Boolean.TRUE.equals(ok);
        } catch (Throwable t) {
            return false;
        }
    }
}
