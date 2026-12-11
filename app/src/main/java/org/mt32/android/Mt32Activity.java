package org.mt32.android;

import android.media.AudioManager;

public final class Mt32Activity extends ImmersivePanelActivity {
    @Override void prepareSynth(Synth synthesizer) {
        synthesizer.configureAudio(getSystemService(AudioManager.class));
    }

    @Override ImmersivePanelDialog createFrontPanel(LcdView lcd, boolean controlsVisible) {
        return new Mt32FrontPanelDialog(this, lcd, synthesizer(), controlsVisible);
    }

    @Override void immersiveDisplayChanged(boolean fullscreen) {
        frontDisplay().setImmersive(fullscreen);
    }
}
