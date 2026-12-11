package org.mt32.android;

import android.media.AudioManager;
import android.media.AudioTrack;
import java.io.DataInputStream;
import java.io.IOException;

final class Synth implements AutoCloseable {
    static { System.loadLibrary("nuked_sc55_android"); }

    private boolean running;
    private long lastMidi;
    private float volume = 1f;
    private AudioManager audioManager;
    private AudioTrack track;
    private Thread audio;

    void configureAudio(AudioManager audioManager) {
        this.audioManager = audioManager;
    }

    void start(RomLibrary.Revision revision) throws IOException {
        byte[] background = new byte[741 * 268 * 4];
        try (DataInputStream asset = new DataInputStream(revision.assets.open("sc55-lcd.data"))) {
            asset.readFully(background);
        }
        close();
        LowLatencyAudio playback = new LowLatencyAudio(audioManager, "SC55Audio");
        if (open(revision.model, revision.filenames, background, playback.rate) == 0) {
            throw new IOException("Could not load this SC-55 ROM set");
        }
        AudioTrack output = playback.open(volume);

        synchronized (this) { running = true; }
        track = output;
        audio = new Thread(() -> playback.play(output, this::renderBlock), "SC-55 audio");
        audio.start();
    }

    private synchronized boolean renderBlock(short[] buffer) {
        if (!running) return false;
        render(buffer);
        return true;
    }

    synchronized void accept(byte[] bytes, int length) {
        if (running && midi(bytes, length)) lastMidi = System.nanoTime();
    }

    synchronized boolean frame(int[] pixels) {
        if (!running) return false;
        display(pixels);
        return true;
    }

    synchronized boolean midiActive() {
        return running && System.nanoTime() - lastMidi < 120_000_000L;
    }

    void setVolume(float value) {
        volume = value;
        if (track != null && running) track.setVolume(value);
    }

    synchronized void panelKey(int key, boolean pressed) {
        if (running) setPanelKey(key, pressed);
    }

    synchronized void releasePanelKeys() {
        clearPanelKeys();
    }

    private static native void setPanelKey(int key, boolean pressed);
    private static native void clearPanelKeys();

    @Override public void close() {
        synchronized (this) {
            if (!running) return;
            running = false;
            lastMidi = 0;
        }
        audio.interrupt();
        track.stop();
        boolean interrupted = false;
        while (audio.isAlive()) {
            try { audio.join(); }
            catch (InterruptedException error) { interrupted = true; }
        }
        closeCore();
        track.release();
        track = null;
        if (interrupted) Thread.currentThread().interrupt();
    }

    private static native int open(int model, String[] filenames, byte[] background, int outputRate);
    private static native void closeCore();
    private static native void render(short[] output);
    private static native boolean midi(byte[] bytes, int length);
    private static native void display(int[] pixels);
}
