package org.mt32.android;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Process;
import java.io.IOException;
import java.util.Arrays;

final class Synth implements AutoCloseable {
    static { System.loadLibrary("soundfont_module"); }

    private final float[] channelPeaks = new float[16];
    private final long[] lastNote = new long[16];
    private long lastMidi;
    private long handle;
    private String bankName = "";
    private int channel;
    private float gain = 1f;
    private float left, right;
    private AudioTrack track;
    private Thread audio;

    void start(RomLibrary.Revision revision) throws IOException {
        int rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
        int minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) throw new IOException("Stereo audio is unavailable");

        long next = open(revision.file.getAbsolutePath(), rate);
        if (next == 0) throw new IOException("FluidSynth could not load " + revision.label);
        AudioTrack output = null;
        try {
            output = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(minimum, 4096)).build();
            output.setVolume(gain);
            output.play();
        } catch (RuntimeException error) {
            if (output != null) output.release();
            close(next);
            throw new IOException("Could not start SoundFont audio", error);
        }

        close();
        synchronized (this) {
            handle = next;
            bankName = revision.label;
        }
        track = output;
        AudioTrack activeTrack = output;
        audio = new Thread(() -> play(activeTrack), "SoundFont audio");
        audio.start();
    }

    private void play(AudioTrack output) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        short[] buffer = new short[1024];
        while (!Thread.currentThread().isInterrupted()) {
            synchronized (this) {
                if (handle == 0) return;
                render(handle, buffer);
                int peakLeft = 0, peakRight = 0;
                for (int i = 0; i < buffer.length; i += 2) {
                    peakLeft = Math.max(peakLeft, Math.abs((int) buffer[i]));
                    peakRight = Math.max(peakRight, Math.abs((int) buffer[i + 1]));
                }
                left = Math.max(left * 0.94f, peakLeft * gain / 32768f);
                right = Math.max(right * 0.94f, peakRight * gain / 32768f);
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
        if (handle == 0 || length == 0) return;
        int status = bytes[0] & 255;
        if (status == 0xf0 && length >= 3 && bytes[length - 1] == (byte) 0xf7) {
            sysex(handle, bytes, length);
            lastMidi = System.nanoTime();
        } else if (status >= 0x80 && status < 0xf0 && length == MidiStream.dataLength(status) + 1) {
            send(status, bytes[1] & 127, length == 3 ? bytes[2] & 127 : 0);
        }
    }

    private void send(int status, int a, int b) {
        long now = System.nanoTime();
        if ((status & 0xf0) == 0x90 && b != 0) {
            int noteChannel = status & 15;
            channelPeaks[noteChannel] = Math.max(activity(noteChannel, now), b / 127f);
            lastNote[noteChannel] = now;
        }
        message(handle, status, a, b);
        lastMidi = now;
    }

    private float activity(int ch, long now) {
        return channelPeaks[ch] * Math.max(0, 1f - (now - lastNote[ch]) / 450_000_000f);
    }

    synchronized boolean frame(float[] meters) {
        long now = System.nanoTime();
        for (int ch = 0; ch < 16; ch++) meters[ch] = activity(ch, now);
        meters[16] = left;
        meters[17] = right;
        return now - lastMidi < 120_000_000L;
    }

    synchronized String bankName() { return bankName; }
    synchronized int channel() { return channel; }
    synchronized void setChannel(int value) { channel = value; }
    synchronized String instrument() { return handle == 0 ? "" : instrument(handle, channel).trim(); }
    synchronized String[] presetList() { return handle == 0 ? null : presets(handle); }

    synchronized boolean selectInstrument(int selectedChannel, int bank, int program) {
        return handle != 0 && select(handle, selectedChannel, bank, program);
    }

    synchronized void audition(int selectedChannel, boolean pressed) {
        if (handle != 0) send((pressed ? 0x90 : 0x80) | selectedChannel, 60, pressed ? 100 : 0);
    }

    synchronized void panic() {
        if (handle != 0) panic(handle);
        Arrays.fill(channelPeaks, 0);
        left = right = 0;
    }

    synchronized void setVolume(float value) {
        gain = value;
        if (track != null) track.setVolume(value);
    }

    @Override public void close() {
        synchronized (this) {
            if (handle == 0) return;
            close(handle);
            handle = 0;
            bankName = "";
            Arrays.fill(channelPeaks, 0);
            left = right = 0;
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
        track = null;
        if (interrupted) Thread.currentThread().interrupt();
    }

    private static native long open(String file, int rate);
    private static native void close(long handle);
    private static native void render(long handle, short[] buffer);
    private static native void message(long handle, int status, int a, int b);
    private static native void sysex(long handle, byte[] bytes, int length);
    private static native void panic(long handle);
    private static native boolean select(long handle, int channel, int bank, int program);
    private static native String instrument(long handle, int channel);
    private static native String[] presets(long handle);
}
