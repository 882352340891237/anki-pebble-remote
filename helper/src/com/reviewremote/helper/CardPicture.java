package com.reviewremote.helper;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.icu.text.BreakIterator;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws a card as a picture for Android Auto, with the text as big as fits. Android Auto gives a
 * song's title one small size, but shows its cover large.
 */
final class CardPicture {
    private CardPicture() {}

    static final int SIZE = 800;
    /**
     * Where the text goes: a narrow column in the middle, above the lower third. Some cars show the
     * picture in a tall card and cut its sides (only the middle 55% or so shows), and put the title
     * and the play button over its lower part.
     */
    private static final int LEFT = 185, TOP = 40, HEIGHT = 420;
    /** With no title lines under the picture, only the play button: the text can go further down. */
    private static final int TALL_HEIGHT = 560;
    /**
     * Wide: for Android Auto's full screen player, which shows the whole picture with the title
     * beside it. The words can use nearly all of it. Easy to change once a photo shows the real margins.
     */
    private static final int WIDE_LEFT = 50, WIDE_TOP = 50, WIDE_HEIGHT = SIZE - 2 * WIDE_TOP;
    /** The width of the text for the picture being drawn (draw is synchronized). */
    private static int WIDTH = SIZE - 2 * LEFT;
    private static final int BIGGEST = 150, SMALLEST = 34, STEP = 4, LONG_WORD = 22;
    /** The question above its answer: at most this big and this high. */
    private static final int SMALL = 50, SMALL_HEIGHT = 130, GAP = 26;
    /** The car darkens the picture behind its own text, so: black ground, the heaviest letters, a dark edge. */
    private static final Typeface HEAVY = Typeface.create("sans-serif-black", Typeface.NORMAL);

    static synchronized Bitmap draw(String question, String answer, boolean tall, boolean wide) {
        WIDTH = SIZE - 2 * (wide ? WIDE_LEFT : LEFT);
        Bitmap b = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(b);
        canvas.drawColor(Color.BLACK);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(HEAVY);
        p.setTextAlign(Paint.Align.CENTER);
        int top = wide ? WIDE_TOP : TOP, height = wide ? WIDE_HEIGHT : tall ? TALL_HEIGHT : HEIGHT;
        if (!answer.isEmpty() && !question.isEmpty()) {
            p.setColor(Color.rgb(190, 215, 240));
            List<String> small = fit(question, p, SMALL, SMALL_HEIGHT);
            int used = lineHeight(p) * small.size();
            write(canvas, small, p, top, used);
            top += used + GAP;
            height -= used + GAP;
        }
        p.setColor(Color.WHITE);
        List<String> big = fit(answer.isEmpty() ? question : answer, p, BIGGEST, height);
        write(canvas, big, p, top, height);
        return b;
    }

    /** Sets the biggest text size that fits, and returns the lines. Text too long for that is cut. */
    private static List<String> fit(String text, Paint p, int biggest, int height) {
        for (int size = biggest; size >= SMALLEST; size -= STEP) {
            p.setTextSize(size);
            List<String> lines = wrap(text, p, false);
            if (lines != null && lines.size() * lineHeight(p) <= height) return lines;
        }
        // One word too long for the width: smaller still, rather than cut it in two.
        for (int size = SMALLEST - STEP; size >= LONG_WORD; size -= STEP) {
            p.setTextSize(size);
            List<String> lines = wrap(text, p, false);
            if (lines != null && lines.size() * lineHeight(p) <= height) return lines;
        }
        p.setTextSize(SMALLEST);
        List<String> lines = wrap(text, p, true);
        int most = Math.max(1, height / lineHeight(p));
        if (lines.size() <= most) return lines;
        lines = new ArrayList<>(lines.subList(0, most));
        String last = lines.get(most - 1);
        while (!last.isEmpty() && p.measureText(last + "\u2026") > WIDTH) last = last.substring(0, last.length() - 1);
        lines.set(most - 1, last.trim() + "\u2026");
        return lines;
    }

    /** Null if a word is wider than the picture, unless such words may be cut in two. */
    private static List<String> wrap(String text, Paint p, boolean cut) {
        List<String> out = new ArrayList<>();
        for (String part : text.split("\n")) {
            String line = "";
            part = part.trim().replaceAll("\\s+", " ");
            // Where a line may end: after spaces, and in Japanese or Thai between words without any.
            BreakIterator ends = BreakIterator.getLineInstance();
            ends.setText(part);
            for (int from = 0, to; (to = ends.next()) != BreakIterator.DONE; from = to) {
                String word = part.substring(from, to);
                if (p.measureText((line + word).trim()) <= WIDTH) {
                    line += word;
                    continue;
                }
                if (!line.isEmpty()) out.add(line.trim());
                word = word.trim();
                while (p.measureText(word) > WIDTH) {
                    if (!cut) return null;
                    int n = Math.max(1, p.breakText(word, true, WIDTH, null));
                    out.add(word.substring(0, n));
                    word = word.substring(n);
                }
                line = to < part.length() && part.charAt(to - 1) == ' ' ? word + " " : word;
            }
            if (!line.isEmpty()) out.add(line.trim());
        }
        return out;
    }

    private static int lineHeight(Paint p) {
        return Math.round(p.getTextSize() * 1.18f);
    }

    /** Centred in the space. */
    private static void write(Canvas canvas, List<String> lines, Paint p, int top, int height) {
        int step = lineHeight(p);
        float y = top + (height - step * lines.size()) / 2f + p.getTextSize() * 0.94f;
        Paint edge = new Paint(p);
        edge.setColor(Color.BLACK);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeJoin(Paint.Join.ROUND);
        edge.setStrokeWidth(Math.max(3, p.getTextSize() / 12f));
        for (String l : lines) {
            canvas.drawText(l, SIZE / 2f, y, edge);
            canvas.drawText(l, SIZE / 2f, y, p);
            y += step;
        }
    }
}
