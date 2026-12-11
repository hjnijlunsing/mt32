package org.mt32.android;

import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;

public final class SoundCanvasActivity extends ImmersivePanelActivity {
    @Override void prepareSynth(Synth synthesizer) {
        synthesizer.configureAudio(getSystemService(AudioManager.class));
    }

    private static final String VOLUME = "front-panel-volume";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        synthesizer().setVolume(getPreferences(MODE_PRIVATE).getInt(VOLUME, 100) / 100f);
    }

    @Override ImmersivePanelDialog createFrontPanel(LcdView lcd, boolean controlsVisible) {
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        return new FrontPanelDialog(this, lcd, synthesizer(), controlsVisible,
                prefs.getInt(VOLUME, 100), volume -> prefs.edit().putInt(VOLUME, volume).apply());
    }
}
