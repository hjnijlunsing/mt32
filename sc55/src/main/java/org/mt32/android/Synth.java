package org.mt32.android;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;
import java.io.DataInputStream;
import java.io.IOException;

final class Synth implements AutoCloseable {
    static { System.loadLibrary("nuked_sc55_android"); }

    private boolean running;
    private long lastMidi;
    private float volume = 1f;
    private AudioTrack track;
    private Thread audio;

    void start(RomLibrary.Revision revision) throws IOException {
        byte[] background = new byte[741 * 268 * 4];
        try (DataInputStream asset = new DataInputStream(revision.assets.open("sc55-lcd.data"))) {
            asset.readFully(background);
        }
        close();
        int rate = open(revision.model, revision.filenames, background);
        if (rate == 0) throw new IOException("Could not load this SC-55 ROM set");

        int minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) throw new IOException("Stereo audio is unavailable");
        AudioTrack output = null;
        try {
            output = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(minimum, 4096)).build();
            output.setVolume(volume);
            output.play();
        } catch (RuntimeException error) {
            if (output != null) output.release();
            throw new IOException("Could not start SC-55 audio", error);
        }

        synchronized (this) { running = true; }
        track = output;
        AudioTrack activeTrack = output;
        audio = new Thread(() -> play(activeTrack), "SC-55 audio");
        audio.start();
    }

    private void play(AudioTrack output) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        short[] buffer = new short[1024];
        while (!Thread.currentThread().isInterrupted()) {
            synchronized (this) {
                if (!running) return;
                render(buffer);
            }
            int offset = 0;
            while (offset < buffer.length && !Thread.currentThread().isInterrupted()) {
                int written = output.write(buffer, offset, buffer.length - offset);
                if (written <= 0) return;
                offset += written;
            }
        }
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
        track.release();
        if (interrupted) Thread.currentThread().interrupt();
    }

    private static native int open(int model, String[] filenames, byte[] background);
    private static native void render(short[] output);
    private static native boolean midi(byte[] bytes, int length);
    private static native void display(int[] pixels);
}
