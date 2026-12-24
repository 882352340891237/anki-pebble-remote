package com.reviewremote.helper;

import android.os.SystemClock;

/**
 * Whether the remote is open on the watch, and how it got there. All of it is lost when Android ends this app's process;
 * the next message from the watch then shows that the remote is open.
 */
final class RemoteState {
    private RemoteState() {}

    /** The watch opens the remote within this time after the phone asked, or else the user did it. */
    private static final long OPENING_MS = 15 * 1000;

    private static volatile boolean isOpen, isOpenedByPhone, isDismissed, keepsCard;
    private static volatile long askedToOpenAt;

    static boolean isOpen() {
        return isOpen;
    }

    /** Whether this app opened the remote, so that it may close it again. */
    static boolean isOpenedByPhone() {
        return isOpenedByPhone;
    }

    /** Whether the remote was closed on the watch itself, with Back, and AnkiDroid hasn't been left since. */
    static boolean isDismissed() {
        return isDismissed;
    }

    static void forgetDismissal() {
        isDismissed = false;
    }

    /** Whether the watch asked to be sent every card, until it closes. */
    static boolean keepsCard() {
        return keepsCard;
    }

    static void setKeepsCard(boolean keeps) {
        keepsCard = keeps;
    }

    static void askedToOpen() {
        askedToOpenAt = SystemClock.elapsedRealtime();
    }

    static void opened() {
        keepsCard = false;
        isOpenedByPhone = askedToOpenAt != 0 && SystemClock.elapsedRealtime() - askedToOpenAt < OPENING_MS;
        askedToOpenAt = 0;
        isOpen = true;
    }

    /** A message proves that the remote is open, even if this app was restarted since it opened. */
    static void heardFrom() {
        isOpen = true;
    }

    /** This app is about to close it. Must come before the watch says "closed", which would count as Back. */
    static void closing() {
        isOpen = false;
        isOpenedByPhone = false;
        keepsCard = false;
    }

    /** The watch says that it closed. */
    static void closed() {
        if (isOpen) isDismissed = true;
        closing();
    }
}
