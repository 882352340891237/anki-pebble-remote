package com.reviewremote.helper;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * A quick settings tile for the one switch for all reading aloud (see {@link VoiceSwitch}), so that it can
 * be reached from inside AnkiDroid, for example to listen to music during a review on the phone.
 */
public class AloudTile extends TileService {
    @Override
    public void onStartListening() {
        show();
    }

    @Override
    public void onClick() {
        VoiceSwitch.setMuted(this, !Settings.isMuted(this));
        show();
    }

    /** Asks Android to show the tile again, after the switch changed somewhere else. */
    static void refresh(android.content.Context c) {
        try {
            requestListeningState(c, new android.content.ComponentName(c, AloudTile.class));
        } catch (RuntimeException e) {
            // no tile added: nothing to show
        }
    }

    private void show() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = !Settings.isMuted(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Read cards aloud");
        if (android.os.Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "On" : "Off");
        t.updateTile();
    }
}
