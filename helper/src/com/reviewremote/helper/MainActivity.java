package com.reviewremote.helper;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import rikka.shizuku.Shizuku;

/**
 * The helper's only screen: setup status (Pebble app, Shizuku), the key each watch input sends,
 * and a test button. Built in code (no layout XML) so the app needs almost no resources.
 */
public class MainActivity extends Activity {
    private static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";
    private static final int SHIZUKU_REQUEST = 7;

    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView statusText;
    private Button statusButton;
    private TextView tapText;
    private TextView logText;
    private Button tapButton;
    private final Button[] mapButtons = new Button[Inputs.COUNT];

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
            new Shizuku.OnRequestPermissionResultListener() {
                @Override
                public void onRequestPermissionResult(int requestCode, int grantResult) {
                    Injector.get(MainActivity.this).connect();
                    main.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            refresh();
                        }
                    }, 500);
                }
            };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Shizuku.addRequestPermissionResultListener(permissionListener);

        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        setContentView(scroll);

        heading("Review Remote helper");
        text("Lets your Pebble drive AnkiDroid reviews, like a Bluetooth game controller. Turn on "
                + "one of the two ways below. Tap mode is simplest.");

        heading("Tap mode (recommended)");
        text("Presses AnkiDroid's own Show answer, Again, Hard, Good, Easy and Undo buttons. "
                + "Nothing else to install. AnkiDroid needs to be in English.");
        tapText = text("");
        tapButton = new Button(this);
        tapButton.setText("Open Accessibility settings");
        tapButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
                } catch (RuntimeException e) {
                    toast("Open Settings > Accessibility.");
                }
            }
        });
        root.addView(tapButton);

        heading("Key mode (optional, needs Shizuku)");
        text("Sends real key presses, exactly like a keyboard or your 8BitDo, so you can copy a "
                + "controller button below. Used for any watch input whose name is not an "
                + "AnkiDroid button, or when tap mode is off.");
        statusText = text("");
        statusButton = new Button(this);
        root.addView(statusButton);

        heading("What each watch input does");
        text("Tap a row to change it. In tap mode the name (Again, Good...) picks the AnkiDroid "
                + "button. \"Copy from a controller\" (key mode) records a button on your 8BitDo or "
                + "keyboard, so the watch sends exactly what that button sends.");
        for (int i = 0; i < Inputs.COUNT; i++) {
            final int input = i;
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pickKey(input);
                }
            });
            mapButtons[i] = b;
            root.addView(b);
        }
        Button reset = new Button(this);
        reset.setText("Reset all to defaults");
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Inputs.resetAll(MainActivity.this);
                refresh();
                pushToWatch();
            }
        });
        root.addView(reset);

        heading("Test");
        text("Press the button, then switch to AnkiDroid's review screen within 5 seconds. The "
                + "watch's Up button action is done once.");
        Button test = new Button(this);
        test.setText("Do the Up action in 5 seconds");
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                testKey();
            }
        });
        root.addView(test);

        heading("Recent messages from the watch");
        text("If the watch says something isn't working, this shows whether its presses arrive "
                + "here and what happened to them (newest first).");
        logText = text("");
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        Button reload = new Button(this);
        reload.setText("Refresh");
        reload.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
            }
        });
        root.addView(reload);

        heading("Tips for hands-free reviews");
        text("- Turn on AnkiDroid > Settings > Reviewing > Keep screen on.\n"
                + "- If Android says Accessibility for this app is restricted: Settings > Apps > "
                + "Review Remote > ⋮ > Allow restricted settings, then try again.\n"
                + "- Shizuku (key mode only) stops when the phone restarts. Once key mode has worked, "
                + "this app reminds you with a notification after each restart.\n"
                + "- Wrist flick is off by default, because running sets it off.\n"
                + "- Holding Back on the watch exits the remote.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        Injector.get(this).connect();
        refresh();
        askForNotifications();
    }

    /** Android 13+: the Shizuku restart reminder needs notification permission (key mode only). */
    private void askForNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && ShizukuReminder.wasUsed(this)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 8);
        }
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener);
        super.onDestroy();
    }

    private void refresh() {
        List<String> pebbles = WatchLink.pebbleApps(this);
        boolean tap = TapService.isOn();
        tapText.setText((pebbles.isEmpty() ? "✗ Pebble app not found. Install the Pebble app first.\n"
                : "✓ Pebble app found.\n")
                + (tap ? "✓ Tap mode is on." : "✗ Tap mode is off. Open Accessibility settings, "
                + "choose Review Remote taps (sometimes under Installed apps) and turn it on."));
        tapButton.setVisibility(tap ? View.GONE : View.VISIBLE);
        int st = Injector.get(this).status();
        StringBuilder s = new StringBuilder();
        statusButton.setVisibility(View.VISIBLE);
        switch (st) {
            case Injector.READY:
                s.append("✓ Shizuku is running and allowed. Key presses are ready.");
                statusButton.setVisibility(View.GONE);
                break;
            case Injector.CONNECTING:
                s.append("… Shizuku is allowed; starting the key service.");
                statusButton.setText("Check again");
                statusButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        refresh();
                    }
                });
                break;
            case Injector.NO_PERMISSION:
                s.append("✗ Shizuku is running but this app is not allowed yet.");
                statusButton.setText("Allow in Shizuku");
                statusButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (Shizuku.isPreV11()) {
                            toast("Please update Shizuku.");
                        } else {
                            Shizuku.requestPermission(SHIZUKU_REQUEST);
                        }
                    }
                });
                break;
            default:
                s.append("Shizuku is not running. It's a free app that lets this helper send key "
                        + "presses without root. Install it, then start it with Wireless debugging "
                        + "(Shizuku shows the steps).");
                statusButton.setText(isInstalled(SHIZUKU_PKG) ? "Open Shizuku" : "Get Shizuku");
                statusButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        openShizuku();
                    }
                });
                break;
        }
        statusText.setText(s);
        logText.setText(Remote.readLog(this));
        for (int i = 0; i < Inputs.COUNT; i++) {
            Inputs.Key k = Inputs.get(this, i);
            mapButtons[i].setText(Inputs.NAMES[i] + ":  "
                    + (k.isNone() ? "nothing" : k.label + "  (" + k.keyName() + ")"));
        }
    }

    private void pickKey(final int input) {
        final int n = Inputs.PRESETS.length;
        String[] items = new String[n + 2];
        for (int i = 0; i < n; i++) {
            items[i] = Inputs.PRESETS[i].label + "  (" + Inputs.PRESETS[i].keyName() + ")";
        }
        items[n] = "Copy from a controller or keyboard…";
        items[n + 1] = "Nothing";
        new AlertDialog.Builder(this)
                .setTitle(Inputs.NAMES[input])
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which < n) {
                            save(input, Inputs.PRESETS[which]);
                        } else if (which == n) {
                            learnKey(input);
                        } else {
                            save(input, Inputs.NONE);
                        }
                    }
                })
                .show();
    }

    /** Waits for one key from a real controller or keyboard, then asks for its watch label. */
    private void learnKey(final int input) {
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Press a button")
                .setMessage("Press the button on your controller or keyboard that "
                        + Inputs.NAMES[input].toLowerCase() + " should copy.")
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnKeyListener(new DialogInterface.OnKeyListener() {
            @Override
            public boolean onKey(DialogInterface d, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_UP) return true;
                if (KeyEvent.isModifierKey(keyCode)) return true;
                int meta = event.getMetaState() & (KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON
                        | KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON
                        | KeyEvent.META_ALT_ON | KeyEvent.META_ALT_LEFT_ON);
                dialog.dismiss();
                Inputs.Key raw = new Inputs.Key(keyCode, meta, "");
                askLabel(input, keyCode, meta, raw.keyName());
                return true;
            }
        });
        dialog.show();
    }

    private void askLabel(final int input, final int code, final int meta, String keyName) {
        final EditText edit = new EditText(this);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setHint("e.g. Good");
        new AlertDialog.Builder(this)
                .setTitle("Got " + keyName)
                .setMessage("What does it do in AnkiDroid? This short name is shown on the watch.")
                .setView(edit)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String label = edit.getText().toString().trim();
                        if (label.isEmpty()) label = new Inputs.Key(code, meta, "").keyName();
                        if (label.length() > 12) label = label.substring(0, 12);
                        save(input, new Inputs.Key(code, meta, label));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void save(int input, Inputs.Key key) {
        Inputs.set(this, input, key);
        refresh();
        pushToWatch();
    }

    /** Sends the new labels to the watch, in case the remote is open on it right now. */
    private void pushToWatch() {
        for (String p : WatchLink.pebbleApps(this)) {
            WatchLink.send(this, p, null, WatchLink.statusAndLabels(this));
        }
    }

    private void testKey() {
        toast("Switch to AnkiDroid now…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    return;
                }
                final boolean ok = Remote.deliver(MainActivity.this,
                        Inputs.get(MainActivity.this, 0));
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        toast(ok ? "Done." : "Didn't work: is AnkiDroid's review screen open, and tap mode or Shizuku on?");
                    }
                });
            }
        }).start();
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void openShizuku() {
        Intent launch = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
        if (launch == null) {
            launch = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://shizuku.rikka.app/download/"));
        }
        try {
            startActivity(launch);
        } catch (RuntimeException e) {
            toast("Could not open Shizuku.");
        }
    }

    private void heading(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(16), 0, dp(6));
        root.addView(t);
    }

    private TextView text(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setLineSpacing(0, 1.15f);
        root.addView(t);
        return t;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
