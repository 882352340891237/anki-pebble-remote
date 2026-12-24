package com.reviewremote.helper;

/** What is up on a review screen. In the order in which they come. */
enum Side {
    /** No card, or it isn't known. */
    NONE,
    QUESTION,
    ANSWER;

    static Side of(boolean isAnswer) {
        return isAnswer ? ANSWER : QUESTION;
    }
}
