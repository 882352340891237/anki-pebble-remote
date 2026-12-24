package com.reviewremote.helper;

/** One card, named the way AnkiDroid's API names it: its note and which of the note's templates made it. */
final class CardId {
    final long note;
    final int template;

    CardId(long note, int template) {
        this.note = note;
        this.template = template;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CardId && ((CardId) other).note == note && ((CardId) other).template == template;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(note) * 31 + template;
    }

    @Override
    public String toString() {
        return note + ":" + template;
    }
}
