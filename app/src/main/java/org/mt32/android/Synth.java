package org.mt32.android;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Process;
import java.io.IOException;

final class Synth implements AutoCloseable {
    static { System.loadLibrary("mt32_android"); }

    private long handle;
    private AudioTrack track;
    private Thread audio;

    void start(RomLibrary.Revision revision) throws IOException {
        int rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
        int minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) throw new IOException("Stereo audio is unavailable");

        long next = open(revision.control.getAbsolutePath(), revision.pcm.getAbsolutePath(), rate);
        if (next == 0) throw new IOException("Choose a compatible full control and PCM ROM pair");
        AudioTrack output = null;
        try {
            output = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(minimum, 2048)).build();
            output.play();
        } catch (RuntimeException error) {
            if (output != null) output.release();
            close(next);
            throw new IOException("Could not start audio", error);
        }

        close();
        synchronized (this) { handle = next; }
        track = output;
        AudioTrack activeTrack = output;
        audio = new Thread(() -> play(activeTrack), "MT-32 audio");
        audio.start();
    }

    private void play(AudioTrack output) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        short[] buffer = new short[512];
        while (!Thread.currentThread().isInterrupted()) {
            synchronized (this) {
                if (handle == 0) return;
                render(handle, buffer);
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
        if (interrupted) Thread.currentThread().interrupt();
    }

    static native String[] identifyRom(String filename);
    private static native long open(String control, String pcm, int rate);
    private static native void close(long handle);
    private static native void midi(long handle, byte[] bytes, int length);
    private static native void render(long handle, short[] output);
    private static native String display(long handle);
}
