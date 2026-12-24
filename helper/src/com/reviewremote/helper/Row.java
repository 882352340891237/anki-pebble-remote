package com.reviewremote.helper;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.Switch;
import android.widget.TextView;

/** One line of a settings list: an icon, a title, a line below it, and a switch, arrow or mark. */
final class Row extends LinearLayout {
    final Segment back;
    final TextView title, sub;
    private final LinearLayout words;
    private ImageView icon;
    private Toggle toggle;
    /** The one of a list of choices that is picked. */
    boolean chosen;
    /** What TalkBack should call this row, or null for a plain button. */
    private Class<?> kind;
    private boolean on;

    Row(Context c, String name, String below) {
        super(c);
        back = new Segment(c.getColor(R.color.row));
        setBackground(back);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(56));
        setPadding(dp(16), dp(10), dp(16), dp(10));
        words = new LinearLayout(c);
        words.setOrientation(VERTICAL);
        title = new TextView(c);
        title.setText(name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        title.setTextColor(c.getColor(R.color.text));
        words.addView(title);
        sub = new TextView(c);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        sub.setTextColor(c.getColor(R.color.quiet));
        words.addView(sub);
        below(below);
        addView(words, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                if (kind == null) return;
                info.setClassName(kind.getName());
                info.setCheckable(true);
                info.setChecked(on);
            }
        });
    }

    /** The smaller line below the title. Nothing hides it. */
    Row below(CharSequence s) {
        sub.setText(s);
        sub.setVisibility(s == null || s.length() == 0 ? GONE : VISIBLE);
        return this;
    }

    Row tap(final Runnable run) {
        if (!(getBackground() instanceof RippleDrawable)) {
            int color = getContext().getColor(R.color.text) & 0xffffff | 0x1a000000;
            setBackground(new RippleDrawable(ColorStateList.valueOf(color), back, null));
        }
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                run.run();
            }
        });
        return this;
    }

    /** An icon in a coloured circle, as on the first screen. */
    Row badge(int drawable, int circle, int ink) {
        icon(drawable, ink);
        GradientDrawable round = new GradientDrawable();
        round.setShape(GradientDrawable.OVAL);
        round.setColor(getContext().getColor(circle));
        icon.setBackground(round);
        int p = dp(9);
        icon.setPadding(p, p, p, p);
        icon.setLayoutParams(iconSize(40));
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return this;
    }

    /** A plain icon before the text. Calling it again changes the icon. */
    Row icon(int drawable, int ink) {
        if (icon == null) {
            icon = picture();
            addView(icon, 0, iconSize(24));
        }
        icon.setImageResource(drawable);
        icon.setImageTintList(ColorStateList.valueOf(getContext().getColor(ink)));
        return this;
    }

    private LayoutParams iconSize(int size) {
        LayoutParams p = new LayoutParams(dp(size), dp(size));
        p.setMarginEnd(dp(16));
        return p;
    }

    /** The arrow of a row that opens another screen. */
    Row arrow() {
        ImageView v = picture();
        v.setImageResource(R.drawable.ic_next);
        v.setImageTintList(ColorStateList.valueOf(getContext().getColor(R.color.quiet)));
        LayoutParams p = new LayoutParams(dp(24), dp(24));
        p.setMarginStart(dp(12));
        addView(v, p);
        return this;
    }

    /** The arrow of a row that shows or hides the rows inside it. */
    Row expander(boolean open, String name, Runnable run) {
        return action(open ? R.drawable.ic_up : R.drawable.ic_down, (open ? "Hide the decks in " : "Show the decks in ") + name, run);
    }

    /** A picture at the end of the row with a tap of its own. */
    Row action(int drawable, String description, final Runnable run) {
        ImageView v = new ImageView(getContext());
        v.setImageResource(drawable);
        v.setImageTintList(ColorStateList.valueOf(getContext().getColor(R.color.quiet)));
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(description);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(getContext().getColor(R.color.text) & 0xffffff | 0x1a000000), null, null));
        v.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View x) {
                run.run();
            }
        });
        addView(v, new LayoutParams(dp(48), dp(48)));
        return this;
    }

    Row toggle(boolean now) {
        kind = Switch.class;
        on = now;
        toggle = new Toggle(getContext(), now);
        LayoutParams p = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        p.setMarginStart(dp(16));
        addView(toggle, p);
        return this;
    }

    /** A switch with a tap of its own, on a row that does something else. */
    Row ownSwitch(boolean now, String description, final Page.Ticked ticked) {
        toggle(now);
        kind = null;
        toggle.setContentDescription(description);
        toggle.setMinimumHeight(dp(48));
        toggle.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                set(!on);
                ticked.ticked(on);
            }
        });
        toggle.setAccessibilityDelegate(new AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Switch.class.getName());
                info.setCheckable(true);
                info.setChecked(on);
            }
        });
        return this;
    }

    boolean isOn() {
        return on;
    }

    void set(boolean now) {
        on = now;
        if (toggle != null) toggle.set(now);
    }

    /** Marks this as one of several choices, picked or not. */
    Row choice(boolean now) {
        kind = RadioButton.class;
        on = chosen = now;
        icon(now ? R.drawable.ic_radio_on : R.drawable.ic_radio_off, now ? R.color.primary : R.color.quiet);
        back.color(getContext().getColor(now ? R.color.soft : R.color.row));
        title.setTextColor(getContext().getColor(now ? R.color.on_soft : R.color.text));
        sub.setTextColor(getContext().getColor(now ? R.color.on_soft : R.color.quiet));
        // The colour is in a drawable inside the ripple: with hardware drawing the row kept its old
        // look until the page was opened again, so redraw the background and the row outright.
        if (getBackground() != null) getBackground().invalidateSelf();
        invalidate();
        return this;
    }

    /** A tick box, for a deck: some is for a deck that is off with decks below it that are on. */
    Row box(boolean now, boolean some) {
        kind = CheckBox.class;
        on = now;
        return icon(now ? some ? R.drawable.ic_box_some : R.drawable.ic_box_on : some ? R.drawable.ic_box_some
                : R.drawable.ic_box_off, now || some ? R.color.primary : R.color.quiet);
    }

    private ImageView picture() {
        ImageView v = new ImageView(getContext());
        v.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
