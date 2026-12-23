package com.reviewremote.helper;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/**
 * Shizuku stops whenever the phone restarts. If key mode (Shizuku) has ever been used, this
 * receiver posts a notification after each restart reminding to start Shizuku again; tapping it
 * opens Shizuku. The notification is removed as soon as Shizuku is running again (see Injector).
 */
public class ShizukuReminder extends BroadcastReceiver {
    private static final String CHANNEL = "shizuku_restart";
    private static final int ID = 1;
    private static final String PREFS = "state";
    private static final String USED = "shizuku_used";

    @Override
    public void onReceive(Context context, Intent intent) {
        String a = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(a) && !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(a)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        if (!wasUsed(context)) return;
        if (Injector.get(context).status() == Injector.READY) return;
        show(context);
    }

    /** Remembers that key mode is in use, so restarts get a reminder. */
    static void markUsed(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(USED, true).apply();
    }

    static boolean wasUsed(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(USED, false);
    }

    static void show(Context context) {
        Context c = context.getApplicationContext();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Shizuku restart reminder",
                NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = c.getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
        if (open == null) open = new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"));
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Start Shizuku for your Pebble remote")
                .setContentText("The phone restarted, so Shizuku stopped. Tap to open it and press Start.")
                .setStyle(new Notification.BigTextStyle().bigText("The phone restarted, so Shizuku "
                        + "stopped. Tap to open Shizuku and press Start (Wireless debugging needs Wi-Fi). "
                        + "Tap mode keeps working without it."))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        try {
            nm.notify(ID, n);
        } catch (SecurityException e) {
            // Notifications not allowed (Android 13+ permission refused): nothing to do.
        }
    }

    static void cancel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID);
    }
}
