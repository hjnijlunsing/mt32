package org.mt32.android;

public final class Mt32Activity extends ImmersivePanelActivity {
    @Override ImmersivePanelDialog createFrontPanel(LcdView lcd, boolean controlsVisible) {
        return new Mt32FrontPanelDialog(this, lcd, synthesizer(), controlsVisible);
    }

    @Override void immersiveDisplayChanged(boolean fullscreen) {
        frontDisplay().setImmersive(fullscreen);
    }
}
