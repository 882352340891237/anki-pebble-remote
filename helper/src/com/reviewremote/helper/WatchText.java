package com.reviewremote.helper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.util.Locale;

/**
 * Draws a card for the watch, whose own fonts only have Latin letters: Japanese, Russian or Arabic
 * would show as empty boxes there. The phone has all letters, so it sends the text as a black and
 * white picture. Cards in Latin letters are sent as text.
 */
final class WatchText {
    private WatchText() {}

    private static final int BIGGEST = 36, SMALLEST = 18, STEP = 2;
    /** Between question and answer, where the watch draws its line. Same as in picture.c. */
    static final int GAP = 7;
    /** The watch joins the parts again: which picture, its size, where the answer starts, and what part this is. */
    static final int HEADER = 8;

    int width, height;
    /** The first row of the answer, or the height if it isn't showing. */
    int split;
    /** One bit per dot, rows filled up to whole bytes, leftmost dot in the highest bit. */
    byte[] dots;

    /** Whether the text has letters that the watch can't show. */
    static boolean needed(String text) {
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            int cp = text.codePointAt(i);
            if (cp > 0x17f && Character.isLetter(cp) && cp != 0x218 && cp != 0x219 && cp != 0x21a && cp != 0x21b) return true;
        }
        return false;
    }

    /** Draws the card as big as fits in this many dots. The deck's language decides how shared Chinese characters look. */
    static WatchText draw(String question, String answer, int width, int height, String language) {
        TextPaint bold = paint(Typeface.DEFAULT_BOLD, language), light = paint(Typeface.DEFAULT, language);
        StaticLayout q = null, a = null;
        int gap = answer.isEmpty() ? 0 : GAP;
        for (int size = BIGGEST; size >= SMALLEST; size -= STEP) {
            bold.setTextSize(size);
            light.setTextSize(size);
            q = layout(question, bold, width, Integer.MAX_VALUE);
            a = layout(answer, light, width, Integer.MAX_VALUE);
            int used = q.getHeight() + (gap == 0 ? 0 : gap + a.getHeight());
            if (used <= height && wordsFit(question, bold, width) && wordsFit(answer, light, width)) break;
            if (size > SMALLEST || used <= height) continue;
            // Too long even so: share out the lines, and end with "…".
            int room = Math.max(2, (height - gap) * q.getLineCount() / q.getHeight());
            int la = gap == 0 ? 0 : Math.min(a.getLineCount(), Math.max(room / 2, room - q.getLineCount()));
            q = layout(question, bold, width, room - la);
            if (gap > 0) a = layout(answer, light, width, la);
        }
        WatchText t = new WatchText();
        t.width = width;
        t.split = Math.min(q.getHeight(), height);
        t.height = gap == 0 ? t.split : Math.min(t.split + a.getHeight(), height - gap);
        Bitmap b = Bitmap.createBitmap(width, t.height, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        q.draw(c);
        if (gap > 0) {
            c.translate(0, t.split);
            a.draw(c);
        }
        int[] all = new int[width * t.height];
        b.getPixels(all, 0, width, 0, 0, width, t.height);
        b.recycle();
        t.dots = pack(all, width);
        return t;
    }

    /** Dots that are more than half covered by a letter are on. */
    static byte[] pack(int[] pixels, int width) {
        int row = (width + 7) / 8;
        byte[] out = new byte[row * (pixels.length / width)];
        for (int i = 0; i < pixels.length; i++) {
            if (pixels[i] >>> 24 > 127) out[i / width * row + i % width / 8] |= 0x80 >> i % width % 8;
        }
        return out;
    }

    /** One message's worth: the header and up to "room" bytes of dots from "at" on. */
    byte[] part(int id, int at, int room) {
        int n = Math.min(room, dots.length - at);
        byte[] out = new byte[HEADER + n];
        int[] head = {id, width, height, split, at & 255, at >> 8, dots.length & 255, dots.length >> 8};
        for (int i = 0; i < HEADER; i++) out[i] = (byte) head[i];
        System.arraycopy(dots, at, out, HEADER, n);
        return out;
    }

    private static TextPaint paint(Typeface face, String language) {
        TextPaint p = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTypeface(face);
        if (language != null) p.setTextLocale(new Locale(language));
        return p;
    }

    private static StaticLayout layout(String text, TextPaint p, int width, int lines) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), p, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build();
    }

    /** Whether no word has to be cut in two. Languages without spaces can go on to the next line anywhere. */
    private static boolean wordsFit(String text, TextPaint p, int width) {
        for (String w : text.split("\\s+")) {
            if (!w.matches(".*[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsThai}].*") && p.measureText(w) > width) return false;
        }
        return true;
    }
}
