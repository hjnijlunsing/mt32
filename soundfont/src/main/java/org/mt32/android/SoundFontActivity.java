package org.mt32.android;

import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Bundle;

public final class SoundFontActivity extends ImmersivePanelActivity {
    private static final String VOLUME = "front-panel-volume";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        synthesizer().setVolume(getPreferences(MODE_PRIVATE).getInt(VOLUME, 100) / 100f);
    }

    @Override void prepareSynth(Synth synthesizer) {
        synthesizer.configureAudio(getSystemService(AudioManager.class));
    }

    @Override void addLibraryActions() {
        button("Import SF2 file", () -> launchLibraryPicker(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")));
    }

    @Override ImmersivePanelDialog createFrontPanel(LcdView lcd, boolean controlsVisible) {
        SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        return new SoundFontPanel(this, lcd, synthesizer(), controlsVisible,
                preferences.getInt(VOLUME, 100), percent -> preferences.edit().putInt(VOLUME, percent).apply());
    }

    @Override String libraryPrompt() { return "Import a SoundFont"; }
    @Override String libraryButton(boolean imported) { return "Import SF2 folder"; }
    @Override String selectionPrompt() { return "Choose SoundFont"; }
    @Override String selectionTitle() { return "SoundFonts"; }
    @Override String importStatus() { return "Importing SoundFonts…"; }
    @Override String importError() { return "Could not read the SoundFont selection"; }
    @Override String missingLibrary() { return "Import and select a SoundFont first"; }
    @Override String synthError() { return "SoundFont or audio error"; }
}
