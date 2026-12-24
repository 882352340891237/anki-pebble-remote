package com.reviewremote.helper;

import android.content.Context;

/** Turns all reading aloud off or on. It can be done on the first screen, in quick settings and on the watch, and shows on all three. */
final class VoiceSwitch {
    private VoiceSwitch() {}

    static void setMuted(Context c, boolean isMuted) {
        Settings.saveMuted(c, isMuted);
        SpokenCards.forget();
        if (isMuted) ReviewSession.hush();  // a card being read stops at once
        AloudTile.refresh(c);
        WatchLink.sendDisplay(c);
    }
}
