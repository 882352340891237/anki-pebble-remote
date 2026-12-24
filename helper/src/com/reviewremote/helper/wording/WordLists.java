package com.reviewremote.helper.wording;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * What the app knows about words, from two files made on a computer:
 * assets/words.bin (tools/make_words.py): which words are Spanish and which are English, and how typical each letter
 * triple is of one or the other, for words in neither list.
 * assets/letters.bin (tools/make_letters.py): how typical each letter triple is of every other language.
 *
 * To stay small, both hold hashes (FNV-1a) in place of the words and triples. Now and then an unknown word has the
 * hash of a known one, which can only make a word a little less clear.
 */
final class WordLists {
    /** How many numbers there are for the triples of a language. Triples can share one. */
    private static final int TRIPLES = 16384;
    /** The files hold the numbers as whole ones, 20 times too big. */
    private static final double TRIPLE_SCALE = 20;

    private final int[] spanish, english;
    /** More than 0 for Spanish, less for English. */
    private final byte[] spanishOrEnglish = new byte[TRIPLES];
    private final Map<String, byte[]> triplesByLanguage = new HashMap<>();

    WordLists(InputStream words, InputStream letters) throws IOException {
        try (DataInputStream in = new DataInputStream(words)) {
            spanish = readHashes(in);
            english = readHashes(in);
            in.readFully(spanishOrEnglish);
        }
        try (DataInputStream in = new DataInputStream(letters)) {
            byte[] name = new byte[4];
            while (in.read(name, 0, 1) == 1) {
                in.readFully(name, 1, 3);
                byte[] triples = new byte[TRIPLES];
                in.readFully(triples);
                triplesByLanguage.put(new String(name, StandardCharsets.US_ASCII).trim(), triples);
            }
        }
    }

    /** A list of sorted hashes, with its length in front. */
    private static int[] readHashes(DataInputStream in) throws IOException {
        byte[] bytes = new byte[in.readInt() * 4];
        in.readFully(bytes);
        int[] hashes = new int[bytes.length / 4];
        ByteBuffer.wrap(bytes).asIntBuffer().get(hashes);
        return hashes;
    }

    boolean isSpanish(String word) {
        return Arrays.binarySearch(spanish, hash(word)) >= 0;
    }

    boolean isEnglish(String word) {
        return Arrays.binarySearch(english, hash(word)) >= 0;
    }

    /** Whether the letters of a word look Spanish (more than 0) or English (less). */
    double spanishByLetters(String word) {
        return sum(word, spanishOrEnglish, null);
    }

    /** Whether the letters of a word look like the one language (more than 0) or the other (less). */
    double byLetters(String word, String language, String other) {
        return sum(word, triplesOf(language), triplesOf(other));
    }

    /** Bosnian, Croatian and Serbian look the same, so they are in the file once. */
    private byte[] triplesOf(String code) {
        boolean isSerboCroatian = "bs hr sr".contains(code);
        return triplesByLanguage.get(isSerboCroatian ? "sh" : code);
    }

    /** A language without triples (null) counts as 0. */
    private static double sum(String word, byte[] plus, byte[] minus) {
        String edged = "^" + word + "$";  // so that how a word starts and ends counts too
        double sum = 0;
        for (int i = 0; i + 3 <= edged.length(); i++) {
            int at = (hash(edged.substring(i, i + 3)) & 0x7fffffff) % TRIPLES;
            sum += (plus == null ? 0 : plus[at]) - (minus == null ? 0 : minus[at]);
        }
        return sum / TRIPLE_SCALE;
    }

    /** FNV-1a, the same as in the two Python tools. */
    private static int hash(String text) {
        int hash = 0x811C9DC5;
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) hash = (hash ^ (b & 0xff)) * 0x01000193;
        return hash;
    }
}
