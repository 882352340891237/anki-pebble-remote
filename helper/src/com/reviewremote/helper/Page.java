package com.reviewremote.helper;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * What every screen of the helper has: the title, the scrolling, and the building blocks in the
 * Material 3 Expressive style (sizes from Google's design tokens). It's all plain Android views, as
 * Google's own library would make the app many times larger.
 */
abstract class Page extends Activity {
    /** Wider than this, the content stays in the middle (tablets, a phone on its side). */
    private static final int WIDEST = 640;

    final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private Group group;
    /** The dialog that is open, closed with the screen. */
    private Dialog dialog;

    interface Ticked {
        void ticked(boolean on);
    }

    interface Picked {
        void picked(int index);
    }

    /** Fills the screen, from top to bottom. */
    abstract void build();

    /** Shows what may have changed since the screen was built. Called each time it comes to the front. */
    void refresh() {
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ the screen

    /** Sets up the screen. One that is opened from another gets a back arrow. */
    void frame(String name, boolean back) {
        final LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        final TextView small = words(name, 20, R.color.text);
        if (back) {
            LinearLayout bar = new LinearLayout(this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(dp(4), 0, dp(16), 0);
            ImageView arrow = new ImageView(this);
            arrow.setImageResource(R.drawable.ic_back);
            arrow.setImageTintList(ColorStateList.valueOf(getColor(R.color.text)));
            arrow.setScaleType(ImageView.ScaleType.CENTER);
            arrow.setContentDescription("Back");
            arrow.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple()), null, null));
            arrow.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            bar.addView(arrow, new LinearLayout.LayoutParams(dp(48), dp(48)));
            small.setPadding(dp(4), 0, 0, 0);
            small.setMaxLines(1);
            small.setAlpha(0);
            small.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            bar.addView(small);
            screen.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        }

        root = new LinearLayout(this) {
            @Override
            protected void onMeasure(int w, int h) {
                int side = Math.max(dp(16), (View.MeasureSpec.getSize(w) - dp(WIDEST)) / 2);
                if (side != getPaddingLeft()) setPadding(side, 0, side, dp(24));
                super.onMeasure(w, h);
            }
        };
        root.setOrientation(LinearLayout.VERTICAL);
        final TextView big = words(name, 36, R.color.text);
        big.setPadding(dp(4), back ? dp(4) : dp(40), dp(4), dp(20));
        heading(big);
        root.addView(big);

        final ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.addView(root);
        // The title moves up into the bar once the large one has scrolled away.
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int x, int y, int oldX, int oldY) {
                float gone = (y - big.getHeight() / 2f) / Math.max(1, big.getHeight() / 3f);
                small.setAlpha(Math.max(0, Math.min(1, gone)));
            }
        });
        screen.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(screen);

        if (Build.VERSION.SDK_INT >= 30) {  // draw behind the system bars, as current apps do
            getWindow().setDecorFitsSystemWindows(false);
            screen.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    screen.setPadding(i.left, i.top, i.right, 0);
                    scroll.setPadding(0, 0, 0, i.bottom);
                    return WindowInsets.CONSUMED;
                }
            });
        }
        build();
    }

    // ------------------------------------------------------------------ building blocks

    /** Starts a group of rows, with a label above it unless that is null. */
    Group group(String label) {
        if (label != null) {
            TextView t = words(label, 14, R.color.primary);
            t.setTypeface(medium());
            t.setPadding(dp(16), 0, dp(16), dp(8));
            heading(t);
            add(t, root.getChildCount() == 1 ? 0 : 24);
        }
        group = new Group(this);
        add(group, label != null || root.getChildCount() == 1 ? 0 : 16);
        return group;
    }

    Row row(String title, String below) {
        Row r = new Row(this, title, below);
        group.add(r);
        return r;
    }

    /** A row with a switch. */
    Row toggle(String title, String below, boolean on, final Ticked ticked) {
        final Row r = row(title, below).toggle(on);
        return r.tap(new Runnable() {
            @Override
            public void run() {
                r.set(!r.isOn());
                ticked.ticked(r.isOn());
            }
        });
    }

    /** A group of rows of which one is picked. Titles can have a second line after a line break. */
    void choices(String label, String[] names, int selected, final Picked picked) {
        final Group g = group(label);
        final List<Row> rows = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            final Row r = choice(names[i]).choice(i == selected);
            rows.add(r);
            g.add(r);
            r.tap(new Runnable() {
                @Override
                public void run() {
                    if (r.isOn()) return;
                    for (Row other : rows) other.choice(other == r);
                    g.shape();
                    picked.picked(index);
                }
            });
        }
    }

    private Row choice(String name) {
        int cut = name.indexOf('\n');
        return cut < 0 ? new Row(this, name, null) : new Row(this, name.substring(0, cut), name.substring(cut + 1));
    }

    /** A few short choices side by side (Material's connected button group). */
    void buttons(String label, final String[] names, final int selected, final Picked picked) {
        group(label);
        LinearLayout line = new LinearLayout(this);
        final TextView[] all = new TextView[names.length];
        final int[] now = {selected};
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            final TextView b = words(names[i], 14, R.color.on_soft);
            b.setTypeface(medium());
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(4), dp(8), dp(4), dp(8));
            b.setMinHeight(dp(48));
            b.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple()), new Segment(getColor(R.color.soft)), null));
            b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    info.setClassName(android.widget.RadioButton.class.getName());
                    info.setCheckable(true);
                    info.setChecked(now[0] == index);
                }
            });
            all[i] = b;
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (now[0] == index) return;
                    now[0] = index;
                    showButtons(all, index);
                    picked.picked(index);
                }
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1);
            if (i > 0) p.setMarginStart(dp(2));
            line.addView(b, p);
        }
        showButtons(all, selected);
        add(line, 0);
    }

    private void showButtons(TextView[] all, int selected) {
        for (int i = 0; i < all.length; i++) {
            boolean on = i == selected;
            Segment s = (Segment) ((RippleDrawable) all[i].getBackground()).getDrawable(0);
            float left = on || i == 0 ? Segment.FULL : dp(8), right = on || i == all.length - 1 ? Segment.FULL : dp(8);
            s.color(getColor(on ? R.color.primary : R.color.soft));
            s.corners(left, right, right, left, dp(4));
            all[i].setTextColor(getColor(on ? R.color.on_primary : R.color.on_soft));
        }
    }

    /** Smaller text between or below groups. */
    TextView note(String s) {
        TextView t = words(s, 14, R.color.quiet);
        t.setPadding(dp(16), 0, dp(16), 0);
        t.setLineSpacing(0, 1.1f);
        add(t, 12);
        return t;
    }

    /** Text on a card of its own, to read or copy. */
    TextView card(String label, String s) {
        group(label);
        TextView t = words(s, 14, R.color.text);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        Segment back = new Segment(getColor(R.color.row));
        back.corners(dp(16), dp(16), dp(16), dp(16), dp(16));
        t.setBackground(back);
        add(t, 0);
        return t;
    }

    /** A button that stands out (filled) or not (tonal). */
    void button(String name, boolean filled, final Runnable pressed) {
        add(makeButton(name, filled ? R.color.primary : R.color.soft, filled ? R.color.on_primary : R.color.on_soft, pressed), 16);
    }

    private TextView makeButton(String name, int color, int ink, final Runnable pressed) {
        TextView b = words(name, 14, ink);
        b.setTypeface(medium());
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(48));
        b.setPadding(dp(24), dp(8), dp(24), dp(8));
        Segment back = new Segment(color == 0 ? 0 : getColor(color));
        back.corners(Segment.FULL, Segment.FULL, Segment.FULL, Segment.FULL, dp(12));
        Segment mask = new Segment(0xffffffff);
        mask.corners(Segment.FULL, Segment.FULL, Segment.FULL, Segment.FULL, dp(12));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple()), back, color == 0 ? mask : null));
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pressed.run();
            }
        });
        return b;
    }

    /** Adds a view with this much space above it. */
    void add(View v, int above) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(above);
        root.addView(v, p);
    }

    private TextView words(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(getColor(color));
        return t;
    }

    private static void heading(TextView t) {
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    private int ripple() {
        return getColor(R.color.text) & 0xffffff | 0x1a000000;
    }

    // ------------------------------------------------------------------ dialogs

    /**
     * Shows a Material dialog. The yes button is left out if its name is null, and doesn't close the
     * dialog by itself if keep is set.
     */
    Dialog ask(String title, String message, View content, String no, String yes, final boolean keep, final Runnable agreed) {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this) {
            @Override
            protected void onMeasure(int w, int h) {
                int widest = Math.min(getResources().getDisplayMetrics().widthPixels - dp(48), dp(560));
                int tallest = getResources().getDisplayMetrics().heightPixels * 4 / 5;
                if (View.MeasureSpec.getMode(h) != View.MeasureSpec.UNSPECIFIED) tallest = Math.min(tallest, View.MeasureSpec.getSize(h));
                super.onMeasure(View.MeasureSpec.makeMeasureSpec(widest, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(tallest, View.MeasureSpec.AT_MOST));
            }
        };
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, dp(24), 0, dp(16));
        GradientDrawable back = new GradientDrawable();
        back.setColor(getColor(R.color.dialog));
        back.setCornerRadius(dp(28));
        box.setBackground(back);
        TextView t = words(title, 24, R.color.text);
        t.setPadding(dp(24), 0, dp(24), dp(16));
        heading(t);
        box.addView(t);
        if (message != null) {
            TextView m = words(message, 14, R.color.quiet);
            m.setPadding(dp(24), 0, dp(24), dp(16));
            m.setLineSpacing(0, 1.1f);
            if (content == null) content = m;
            else box.addView(m);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.END);
        bar.setPadding(dp(16), dp(8), dp(16), 0);
        final Runnable close = new Runnable() {
            @Override
            public void run() {
                d.dismiss();
            }
        };
        if (no != null) bar.addView(makeButton(no, 0, R.color.primary, close));
        if (yes != null) {
            bar.addView(makeButton(yes, 0, R.color.primary, new Runnable() {
                @Override
                public void run() {
                    if (!keep) d.dismiss();
                    agreed.run();
                }
            }));
        }
        box.addView(bar);
        FrameLayout middle = new FrameLayout(this);
        middle.addView(box);
        d.setContentView(middle);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        d.getWindow().setLayout(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog = d;
        d.show();
        return d;
    }

    /** A dialog to pick one of a list. */
    void pick(String title, String[] names, int selected, final Picked picked) {
        Group list = new Group(this);
        list.setPadding(dp(16), 0, dp(16), 0);
        final Dialog[] d = new Dialog[1];
        Row at = null;
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            Row r = choice(names[i]).choice(i == selected);
            if (i == selected) at = r;
            r.tap(new Runnable() {
                @Override
                public void run() {
                    d[0].dismiss();
                    picked.picked(index);
                }
            });
            list.add(r);
        }
        d[0] = ask(title, null, list, "Cancel", null, false, null);
        final Row show = at;
        if (show != null) {
            final View scroll = (View) list.getParent();
            scroll.post(new Runnable() {
                @Override
                public void run() {
                    scroll.scrollTo(0, Math.max(0, show.getTop() - scroll.getHeight() / 3));
                }
            });
        }
    }

    // ------------------------------------------------------------------ small things

    /** Which screen of SettingsActivity or ReadingActivity to show. */
    static final String PAGE = "page";

    void open(Class<? extends Page> screens, String page) {
        startActivity(new Intent(this, screens).putExtra(PAGE, page));
    }

    /** A row that opens another screen. */
    Row link(String title, String below, final Class<? extends Page> screens, final String page) {
        return row(title, below).arrow().tap(new Runnable() {
            @Override
            public void run() {
                open(screens, page);
            }
        });
    }

    /** Sends the new settings to the watch, in case the remote is open on it right now. */
    void pushToWatch() {
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                WatchLink.sendToAll(app, WatchLink.greeting(app));
            }
        }).start();
    }

    /** For a dialog with nothing to agree to. */
    static final Runnable NOTHING = new Runnable() {
        @Override
        public void run() {
        }
    };

    /** A deck's full name the way it's shown here: "Languages > French". */
    static String arrows(String deck) {
        return deck.replace("::", " > ");
    }

    /** Opens a screen of another app. Returns whether the phone has it. */
    boolean tryOpen(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
