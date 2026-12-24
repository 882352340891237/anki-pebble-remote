package com.reviewremote.helper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.icu.text.Transliterator;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;

import java.text.Normalizer;
import java.util.BitSet;
import java.util.Locale;

/**
 * Draws a card for the watch, whose own fonts only have Latin letters: Japanese, Russian or Arabic
 * would show as empty boxes there. The phone has all letters, so it sends the text as a black and
 * white picture. Cards that the watch can show are sent as text.
 */
final class WatchCardText {
    private WatchCardText() {}

    private static final int BIGGEST = 36, SMALLEST = 18, STEP = 2;
    /** Between question and answer, where the watch draws its line. Same as in picture.c. */
    private static final int GAP = 7;
    /** Bytes before the dots in each part, so that the watch can join them again (picture_receive in picture.c). */
    private static final int HEADER = 8;

    private int width, height;
    /** The first row of the answer, or the height if it isn't showing. */
    private int answerTop;
    /** One bit per dot, rows filled up to whole bytes, leftmost dot in the highest bit. */
    private byte[] dots;

    /**
     * What the watch's fonts have between U+0180 and U+2BFF, in hex. Found by drawing every character on
     * the emulator. They have everything before that, but for the ones in plain().
     */
    private static final String SHOWN_RANGES = "218-21b 2c6-2c7 2d8-2dd 3c0 2013-2014 2018-201a 201c-201e 2020-2022 2026 2030 2039-203a 2044 "
            + "20ac 2102 210a-210e 2110-2113 2115 2119-211d 2122 2124 2126 2128 212a-212d 212f-2131 2133-2134 "
            + "2139 2145-2149 2192 2202 2206 220f 2211-2212 221a 221e 222b 2248 2260 2264-2265 231a-231b 2328 "
            + "23cf 23e9-23f3 23f8-23fa 25aa-25ab 25b6 25ba 25c0 25ca 25fb-25fe 2600-2605 260e 2611 2614-2615 "
            + "2618 261d 2620 2622-2623 2626 262a 262e-262f 2638-263a 2640 2642 2648-2653 265f-2661 2663 "
            + "2665-2666 2668 267b 267e 2692-2697 2699 269b-269c 26a0-26a1 26a7 26aa-26ab 26b0-26b1 26bd-26be "
            + "26c4-26c5 26c8 26ce-26cf 26d1 26d3-26d4 26e9-26ea 26f0-26f5 26f7-26fa 26fd 2702 2705 2708-270d "
            + "270f 2712 2714 2716 271d 2721 2728 2733-2734 2744 2747 274c 274e 2753-2755 2757 2763-2764 "
            + "2795-2797 27a1 27b0 27bf 2b05-2b07 2b1b-2b1c 2b50 2b55";
    private static final BitSet SHOWN = new BitSet();

    static {
        for (String range : SHOWN_RANGES.split(" ")) {
            String[] ends = range.split("-");
            SHOWN.set(Integer.parseInt(ends[0], 16), Integer.parseInt(ends[ends.length - 1], 16) + 1);
        }
    }

    /** Whether the text has letters or signs that the watch can't show. Emoji don't count: it has many of them. */
    static boolean needsPicture(String text) {
        for (int i = 0; i < text.length(); i += Character.charCount(text.codePointAt(i))) {
            int letter = text.codePointAt(i);
            if (letter < 0x180 || letter == 0x200d || letter == 0xfe0f) continue;  // the last two only join emoji
            if (letter < 0x2c00 ? !SHOWN.get(letter) : letter < 0x1f000 || Character.isLetter(letter)) return true;
        }
        return false;
    }

    /** The text with signs the watch lacks replaced by ones that look the same, and invisible ones left out. */
    static String plain(String text) {
        StringBuilder out = new StringBuilder();
        for (char c : Normalizer.normalize(text, Normalizer.Form.NFC).toCharArray()) {
            if (c == '\u00d7') out.append('x');
            else if (c == '\u2010' || c == '\u2011') out.append('-');
            else if (c == '\u2032' || c == '\u02bc') out.append('\'');
            else if (c == '\u2033') out.append('"');
            else if (c == '\u00a0' || c >= '\u2000' && c <= '\u200a' || c == '\u202f') out.append(' ');
            else if (c != '\u00ad' && c != '\u200b' && c != '\u200e' && c != '\u200f' && c != '\u2060' && c != '\ufeff') out.append(c);
        }
        return out.toString();
    }

    /**
     * A deck's name for the watch. In other alphabets it is spelled out in Latin letters (Chinese and Japanese as in
     * Chinese), on Android 10 and later.
     */
    static String name(String deck) {
        String name = plain(deck);
        if (!needsPicture(name) || Build.VERSION.SDK_INT < 29) return name;
        return Transliterator.getInstance("Any-Latin; Latin-ASCII").transliterate(name)
                .replaceAll("[\\u02b0-\\u036f]", "");  // signs left over, such as Arabic ayn
    }

    /** Draws the card as big as fits in this many dots. The deck's language decides how shared Chinese characters look. */
    static WatchCardText draw(String question, String answer, int width, int height, String language) {
        TextPaint bold = paint(Typeface.DEFAULT_BOLD, language), light = paint(Typeface.DEFAULT, language);
        StaticLayout top = null, bottom = null;
        boolean hasAnswer = !answer.isEmpty();
        int gap = hasAnswer ? GAP : 0;
        for (int size = BIGGEST; size >= SMALLEST; size -= STEP) {
            bold.setTextSize(size);
            light.setTextSize(size);
            top = layout(question, bold, width, Integer.MAX_VALUE);
            bottom = layout(answer, light, width, Integer.MAX_VALUE);
            boolean fits = top.getHeight() + (hasAnswer ? gap + bottom.getHeight() : 0) <= height;
            if (fits && wordsFit(question, bold, width) && wordsFit(answer, light, width)) break;
            if (size > SMALLEST || fits) continue;
            // Too long even so: share out the lines, and end with "…".
            int lines = Math.max(2, (height - gap) * top.getLineCount() / top.getHeight());
            int answerLines = hasAnswer ? Math.min(bottom.getLineCount(), Math.max(lines / 2, lines - top.getLineCount())) : 0;
            top = layout(question, bold, width, lines - answerLines);
            if (hasAnswer) bottom = layout(answer, light, width, answerLines);
        }
        WatchCardText picture = new WatchCardText();
        picture.width = width;
        picture.answerTop = Math.min(top.getHeight(), height);
        picture.height = hasAnswer ? Math.min(picture.answerTop + bottom.getHeight(), height - gap) : picture.answerTop;
        Bitmap bitmap = Bitmap.createBitmap(width, picture.height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        top.draw(canvas);
        if (hasAnswer) {
            canvas.translate(0, picture.answerTop);
            bottom.draw(canvas);
        }
        int[] pixels = new int[width * picture.height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, picture.height);
        bitmap.recycle();
        picture.dots = pack(pixels, width);
        return picture;
    }

    /** Dots that are more than half covered by a letter are on. */
    private static byte[] pack(int[] pixels, int width) {
        int bytesInRow = (width + 7) / 8;
        byte[] dots = new byte[bytesInRow * (pixels.length / width)];
        for (int i = 0; i < pixels.length; i++) {
            int row = i / width, column = i % width, alpha = pixels[i] >>> 24;
            if (alpha > 127) dots[row * bytesInRow + column / 8] |= 0x80 >> column % 8;
        }
        return dots;
    }

    /** How many bytes of dots there are to send. */
    int size() {
        return dots.length;
    }

    /** One message's worth: the header, and up to "room" bytes of dots from "start" on. id tells pictures apart. */
    byte[] part(int id, int start, int room) {
        int length = Math.min(room, dots.length - start);
        byte[] part = new byte[HEADER + length];
        int[] header = {id, width, height, answerTop, start & 255, start >> 8, dots.length & 255, dots.length >> 8};
        for (int i = 0; i < HEADER; i++) part[i] = (byte) header[i];
        System.arraycopy(dots, start, part, HEADER, length);
        return part;
    }

    private static TextPaint paint(Typeface face, String language) {
        TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTypeface(face);
        if (language != null) paint.setTextLocale(new Locale(language));
        return paint;
    }

    private static StaticLayout layout(String text, TextPaint paint, int width, int lines) {
        return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build();
    }

    /** Whether no word has to be cut in two. Languages without spaces can go on to the next line anywhere. */
    private static boolean wordsFit(String text, TextPaint paint, int width) {
        for (String word : text.split("\\s+")) {
            boolean mayBeCut = word.matches(".*[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsThai}].*");
            if (!mayBeCut && paint.measureText(word) > width) return false;
        }
        return true;
    }
}
