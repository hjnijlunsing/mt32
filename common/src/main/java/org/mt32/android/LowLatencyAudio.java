package org.mt32.android;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;
import android.util.Log;
import java.io.IOException;

final class LowLatencyAudio {
    private static final int BYTES_PER_FRAME = 4;
    private static final int MAX_RENDER_FRAMES = 128;

    interface Renderer {
        boolean render(short[] buffer);
    }

    private final String tag;
    private final AudioManager audioManager;
    private final int burst;
    final int rate;

    LowLatencyAudio(AudioManager audioManager, String tag) {
        this.audioManager = audioManager;
        this.tag = tag;
        rate = outputProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE,
                AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC));
        burst = outputProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER, Math.max(64, rate / 200));
    }

    AudioTrack open(float gain) throws IOException {
        int minimum = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minimum <= 0) throw new IOException("Stereo audio is unavailable");

        AudioTrack output = null;
        try {
            output = buildTrack(rate, minimum, burst);
            boolean fast = Build.VERSION.SDK_INT >= 26
                    && output.getPerformanceMode() == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY;
            int initial = fast ? 2 * burst : Math.max(1024, minimum / BYTES_PER_FRAME);
            output.setBufferSizeInFrames(initial);
            Log.i(tag, "output " + rate + " Hz, burst " + burst + ", buffer "
                    + output.getBufferSizeInFrames() + " frames, capacity "
                    + output.getBufferCapacityInFrames() + ", fast path " + fast);
            output.setVolume(gain);
            output.play();
            return output;
        } catch (RuntimeException error) {
            if (output != null) output.release();
            throw new IOException("Could not start audio", error);
        }
    }

    private AudioTrack buildTrack(int rate, int minimum, int burst) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                return trackBuilder(rate, Math.max(minimum, 6 * burst * BYTES_PER_FRAME))
                        .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
            } catch (IllegalArgumentException | UnsupportedOperationException error) {
                Log.w(tag, "Using standard audio after low-latency setup failed", error);
            }
        }
        return trackBuilder(rate, Math.max(minimum, 4096)).build();
    }

    private AudioTrack.Builder trackBuilder(int rate, int bytes) {
        return new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(bytes);
    }

    private int outputProperty(String property, int fallback) {
        if (audioManager == null) return fallback;
        try {
            int value = Integer.parseInt(audioManager.getProperty(property));
            return value > 0 ? value : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private int underrunCount(AudioTrack output) {
        return Build.VERSION.SDK_INT >= 24 ? output.getUnderrunCount() : 0;
    }

    void play(AudioTrack output, Renderer renderer) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        int blockFrames = burst >= 2 * MAX_RENDER_FRAMES ? MAX_RENDER_FRAMES : 64;
        short[] buffer = new short[2 * blockFrames];
        int bufferFrames = output.getBufferSizeInFrames();
        int underruns = underrunCount(output);
        int blocksUntilCheck = Math.max(1, output.getSampleRate() / (2 * blockFrames));
        int blocks = blocksUntilCheck;
        while (!Thread.currentThread().isInterrupted()) {
            if (!renderer.render(buffer)) return;
            int offset = 0;
            while (offset < buffer.length && !Thread.currentThread().isInterrupted()) {
                int written = output.write(buffer, offset, buffer.length - offset);
                if (written <= 0) return;
                offset += written;
            }
            if (--blocks == 0) {
                int current = underrunCount(output);
                if (current > underruns && bufferFrames < output.getBufferCapacityInFrames()) {
                    int updated = output.setBufferSizeInFrames(bufferFrames + burst);
                    if (updated > bufferFrames) {
                        bufferFrames = updated;
                        Log.i(tag, "increased buffer to " + bufferFrames + " frames after underrun");
                    }
                }
                underruns = current;
                blocks = blocksUntilCheck;
            }
        }
    }

}
