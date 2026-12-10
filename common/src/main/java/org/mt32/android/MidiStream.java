package org.mt32.android;

final class MidiStream {
    interface Sink { void accept(byte[] bytes, int length); }

    private final Sink sink;
    private final byte[] message = new byte[65536];
    private int used;
    private int running;
    private int expected;
    private boolean sysex;

    MidiStream(Sink sink) { this.sink = sink; }

    static int dataLength(int status) {
        if (status < 0xC0) return 2;
        if (status < 0xE0) return 1;
        if (status < 0xF0) return 2;
        if (status == 0xF2) return 2;
        if (status == 0xF1 || status == 0xF3) return 1;
        return 0;
    }

    synchronized void receive(byte[] bytes, int offset, int length) {
        for (int i = offset; i < offset + length; i++) {
            int value = bytes[i] & 255;
            if (value >= 0xF8) continue; // MT-32 does not use MIDI realtime commands.
            if (sysex && value == 0xF7) {
                if (used < message.length) {
                    message[used++] = (byte) value;
                    sink.accept(message, used);
                }
                used = 0;
                sysex = false;
            } else if (value >= 128) {
                used = 0;
                sysex = value == 0xF0;
                running = value < 0xF0 ? value : 0;
                expected = 1 + dataLength(value);
                if (sysex || expected > 1) message[used++] = (byte) value;
            } else if (sysex) {
                if (used < message.length) message[used++] = (byte) value;
            } else {
                if (used == 0 && running != 0) message[used++] = (byte) running;
                if (used > 0) {
                    message[used++] = (byte) value;
                    if (used == expected) {
                        sink.accept(message, used);
                        used = 0;
                    }
                }
            }
        }
    }
}
