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
 * Draws a card as a picture for Android Auto, with the text as big as fits. Android Auto gives a song's title one small
 * size, but shows its cover large.
 */
final class CarPicture {
    /** Where the text goes. */
    enum Shape {
        /**
         * A narrow column in the middle, above the lower third. Some cars show the picture in a tall card and cut its
         * sides (only the middle 55% or so shows), and put the title and the play button over its lower part.
         */
        ABOVE_TITLE(185, 40, 420),
        /** The same with no title lines under it, only the play button: the text can go further down. */
        ABOVE_BUTTON(185, 40, 560),
        /**
         * For Android Auto's full screen player, which shows the whole picture with the title beside it: the words can use
         * nearly all of it. The margins are a guess, to change once a photo of a car shows the real ones.
         */
        WIDE(50, 50, SIZE - 2 * 50);

        private final int top, width, height;

        Shape(int left, int top, int height) {
            this.top = top;
            this.width = SIZE - 2 * left;
            this.height = height;
        }
    }

    private static final int SIZE = 800;
    /** Text sizes. Words too long for the width may go below the smallest, rather than be cut in two. */
    private static final int BIGGEST = 150, SMALLEST = 34, SMALLEST_FOR_LONG_WORD = 22, STEP = 4;
    /** The question above its answer: at most this big and this high. */
    private static final int BIGGEST_ABOVE = 50, HEIGHT_ABOVE = 130, GAP = 26;
    private static final int COLOR_ABOVE = Color.rgb(190, 215, 240);
    /** The car darkens the picture behind its own text, so: black ground, the heaviest letters, a dark edge. */
    private static final Typeface HEAVY = Typeface.create("sans-serif-black", Typeface.NORMAL);

    private final Canvas canvas;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int width;

    private CarPicture(Bitmap bitmap, int width) {
        canvas = new Canvas(bitmap);
        this.width = width;
        canvas.drawColor(Color.BLACK);
        paint.setTypeface(HEAVY);
        paint.setTextAlign(Paint.Align.CENTER);
    }

    /** The side that is up, and above an answer also its question. The answer is "" until it shows. */
    static Bitmap draw(String question, String answer, Shape shape) {
        Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        CarPicture picture = new CarPicture(bitmap, shape.width);
        int top = shape.top, height = shape.height;
        if (!answer.isEmpty() && !question.isEmpty()) {
            List<String> lines = picture.fit(question, BIGGEST_ABOVE, HEIGHT_ABOVE);
            int used = picture.lineHeight() * lines.size();
            picture.write(lines, COLOR_ABOVE, top, used);
            top += used + GAP;
            height -= used + GAP;
        }
        picture.write(picture.fit(answer.isEmpty() ? question : answer, BIGGEST, height), Color.WHITE, top, height);
        return bitmap;
    }

    /** Sets the biggest text size that fits, and returns the lines. Text too long for that is cut. */
    private List<String> fit(String text, int biggest, int height) {
        List<String> lines = fitWhole(text, biggest, SMALLEST, height);
        if (lines == null) lines = fitWhole(text, SMALLEST - STEP, SMALLEST_FOR_LONG_WORD, height);
        if (lines != null) return lines;
        paint.setTextSize(SMALLEST);
        lines = wrap(text, true);
        int most = Math.max(1, height / lineHeight());
        if (lines.size() <= most) return lines;
        lines = new ArrayList<>(lines.subList(0, most));
        String last = lines.get(most - 1);
        while (!last.isEmpty() && paint.measureText(last + "\u2026") > width) last = last.substring(0, last.length() - 1);
        lines.set(most - 1, last.trim() + "\u2026");
        return lines;
    }

    /** Null if the text doesn't fit in any of these sizes without cutting it. */
    private List<String> fitWhole(String text, int biggest, int smallest, int height) {
        for (int size = biggest; size >= smallest; size -= STEP) {
            paint.setTextSize(size);
            List<String> lines = wrap(text, false);
            if (lines != null && lines.size() * lineHeight() <= height) return lines;
        }
        return null;
    }

    /** Null if a word is wider than the space, unless such words may be cut in two. */
    private List<String> wrap(String text, boolean mayCut) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\n")) {
            String line = "";
            paragraph = paragraph.trim().replaceAll("\\s+", " ");
            // Where a line may end: after spaces, and in Japanese or Thai between words without any.
            BreakIterator breaks = BreakIterator.getLineInstance();
            breaks.setText(paragraph);
            for (int from = 0, to = breaks.next(); to != BreakIterator.DONE; from = to, to = breaks.next()) {
                String word = paragraph.substring(from, to);
                if (paint.measureText((line + word).trim()) <= width) {
                    line += word;
                    continue;
                }
                if (!line.isEmpty()) lines.add(line.trim());
                word = word.trim();
                while (paint.measureText(word) > width) {
                    if (!mayCut) return null;
                    int fits = Math.max(1, paint.breakText(word, true, width, null));
                    lines.add(word.substring(0, fits));
                    word = word.substring(fits);
                }
                line = to < paragraph.length() && paragraph.charAt(to - 1) == ' ' ? word + " " : word;
            }
            if (!line.isEmpty()) lines.add(line.trim());
        }
        return lines;
    }

    private int lineHeight() {
        return Math.round(paint.getTextSize() * 1.18f);
    }

    /** Centred in the space. */
    private void write(List<String> lines, int color, int top, int height) {
        paint.setColor(color);
        float y = top + (height - lineHeight() * lines.size()) / 2f + paint.getTextSize() * 0.94f;
        Paint edge = new Paint(paint);
        edge.setColor(Color.BLACK);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeJoin(Paint.Join.ROUND);
        edge.setStrokeWidth(Math.max(3, paint.getTextSize() / 12f));
        for (String line : lines) {
            canvas.drawText(line, SIZE / 2f, y, edge);
            canvas.drawText(line, SIZE / 2f, y, paint);
            y += lineHeight();
        }
    }
}
