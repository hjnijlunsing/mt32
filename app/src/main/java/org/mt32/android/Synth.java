package org.mt32.android;

import android.media.AudioManager;
import android.media.AudioTrack;
import java.io.IOException;

final class Synth implements AutoCloseable {
    static { System.loadLibrary("mt32_android"); }

    private long handle;
    private AudioManager audioManager;
    private AudioTrack track;
    private Thread audio;

    void configureAudio(AudioManager audioManager) {
        this.audioManager = audioManager;
    }

    void start(RomLibrary.Revision revision) throws IOException {
        LowLatencyAudio playback = new LowLatencyAudio(audioManager, "MT32Audio");
        long next = open(revision.control.getAbsolutePath(), revision.pcm.getAbsolutePath(), playback.rate);
        if (next == 0) throw new IOException("Choose a compatible full control and PCM ROM pair");
        close();
        AudioTrack output;
        try {
            output = playback.open(1f);
        } catch (IOException error) {
            close(next);
            throw error;
        }

        synchronized (this) { handle = next; }
        track = output;
        audio = new Thread(() -> playback.play(output, this::renderBlock), "MT-32 audio");
        audio.start();
    }

    private synchronized boolean renderBlock(short[] buffer) {
        if (handle == 0) return false;
        render(handle, buffer);
        return true;
    }

    synchronized void accept(byte[] bytes, int length) {
        if (handle != 0) midi(handle, bytes, length);
    }

    synchronized String lcd() {
        return handle == 0 ? "" : display(handle);
    }

    synchronized boolean isRunning() {
        return handle != 0;
    }

    synchronized int readPanelParameter(int address) {
        return handle == 0 ? 0 : readParameter(handle, address);
    }

    synchronized void writePanelParameters(int address, byte... values) {
        if (handle != 0) writeParameters(handle, address, values);
    }

    synchronized String panelSoundName(int group, int number) {
        return handle == 0 ? "" : soundName(handle, group, number);
    }

    synchronized void showMainDisplay() {
        if (handle != 0) mainDisplay(handle);
    }

    private static native int readParameter(long handle, int address);
    private static native void writeParameters(long handle, int address, byte[] values);
    private static native String soundName(long handle, int group, int number);
    private static native void mainDisplay(long handle);

    @Override public void close() {
        synchronized (this) {
            if (handle == 0) return;
            close(handle);
            handle = 0;
        }
        audio.interrupt();
        track.stop();
        boolean interrupted = false;
        while (audio.isAlive()) {
            try { audio.join(); }
            catch (InterruptedException error) { interrupted = true; }
        }
        track.release();
        track = null;
        if (interrupted) Thread.currentThread().interrupt();
    }

    static native String[] identifyRom(String filename);
    private static native long open(String control, String pcm, int rate);
    private static native void close(long handle);
    private static native void midi(long handle, byte[] bytes, int length);
    private static native void render(long handle, short[] output);
    private static native String display(long handle);
}
