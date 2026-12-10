package org.mt32.android;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Map;

final class NetworkMidi implements AutoCloseable {
    static final int RAW_PORT = 5006;
    static final int RTP_PORT = 5004;
    private static final int INVITE = 0x494E;
    private static final int ACCEPT = 0x4F4B;
    private static final int REJECT = 0x4E4F;
    private static final int END = 0x4259;
    private static final int CLOCK = 0x434B;
    private static final int FEEDBACK = 0x5253;
    private static final long TIMEOUT = 60_000_000_000L;

    private final int localId = new SecureRandom().nextInt();
    private final DatagramSocket[] sockets = new DatagramSocket[3];
    private final Map<SocketAddress, MidiStream> rawSources = new LinkedHashMap<>();
    private final MidiStream.Sink sink;
    private final byte[] sessionName;
    private Session session;

    private static final class Session {
        InetSocketAddress control;
        InetSocketAddress data;
        int token;
        int id;
        int sequence = -1;
        long seen;
        ByteArrayOutputStream sysex;
    }

    NetworkMidi(String name, MidiStream.Sink sink) throws IOException {
        this.sink = sink;
        sessionName = name.getBytes(StandardCharsets.US_ASCII);
        try {
            sockets[0] = new DatagramSocket(RTP_PORT);
            sockets[1] = new DatagramSocket(RTP_PORT + 1);
            sockets[2] = new DatagramSocket(RAW_PORT);
        } catch (IOException error) {
            close();
            throw error;
        }
        for (int i = 0; i < sockets.length; i++) {
            int port = i;
            new Thread(() -> listen(port), "MIDI UDP " + sockets[i].getLocalPort()).start();
        }
    }

    private void listen(int port) {
        DatagramSocket socket = sockets[port];
        byte[] bytes = new byte[65535];
        DatagramPacket packet = new DatagramPacket(bytes, bytes.length);
        while (!socket.isClosed()) {
            try {
                packet.setLength(bytes.length);
                socket.receive(packet);
            } catch (IOException error) {
                return;
            }
            if (port == 2) {
                SocketAddress address = packet.getSocketAddress();
                if (!rawSources.containsKey(address) && rawSources.size() == 16) {
                    rawSources.remove(rawSources.keySet().iterator().next());
                }
                MidiStream stream = rawSources.get(address);
                if (stream == null) {
                    stream = new MidiStream(sink);
                    rawSources.put(address, stream);
                }
                stream.receive(bytes, 0, packet.getLength());
            } else {
                try { apple(port, packet); }
                catch (IOException ignored) { /* A peer can retry its control message. */ }
            }
        }
    }

    private synchronized void apple(int port, DatagramPacket packet) throws IOException {
        ByteBuffer bytes = ByteBuffer.wrap(packet.getData(), 0, packet.getLength());
        if (bytes.remaining() < 4) return;
        InetSocketAddress peer = (InetSocketAddress) packet.getSocketAddress();
        long now = System.nanoTime();
        if (session != null && now - session.seen > TIMEOUT) session = null;
        if ((bytes.getShort(0) & 65535) != 65535) {
            if (port == 1 && session != null && peer.equals(session.data)) {
                if (rtp(bytes, session, sink)) {
                    session.seen = now;
                    ByteBuffer reply = command(FEEDBACK, 12).putInt(localId)
                            .putShort((short) session.sequence).putShort((short) 0);
                    send(0, session.control, reply);
                }
            }
            return;
        }

        int type = bytes.getShort(2) & 65535;
        if ((type == INVITE || type == END) && bytes.remaining() >= 16 && bytes.getInt(4) == 2) {
            int token = bytes.getInt(8);
            int id = bytes.getInt(12);
            boolean matching = session != null && token == session.token && id == session.id
                    && peer.getAddress().equals(session.control.getAddress());
            if (type == END) {
                if (matching && (peer.equals(session.control) || peer.equals(session.data))) session = null;
                return;
            }
            if (port == 0 && session == null) {
                session = new Session();
                session.control = peer;
                session.token = token;
                session.id = id;
                matching = true;
            }
            boolean accepted = matching && (port == 0 ? peer.equals(session.control)
                    : session.data == null || peer.equals(session.data));
            if (accepted) {
                if (port == 1) session.data = peer;
                session.seen = now;
            }
            send(port, peer, command(accepted ? ACCEPT : REJECT, 17 + sessionName.length)
                    .putInt(2).putInt(token).putInt(localId).put(sessionName).put((byte) 0));
        } else if (port == 1 && type == CLOCK && bytes.remaining() == 36 && session != null
                && peer.equals(session.data) && bytes.getInt(4) == session.id) {
            session.seen = now;
            if (bytes.get(8) == 0) {
                send(port, peer, command(CLOCK, 36).putInt(localId).putInt(0x01000000)
                        .putLong(bytes.getLong(12)).putLong(now / 100_000).putLong(0));
            }
        }
    }

    private static boolean rtp(ByteBuffer bytes, Session session, MidiStream.Sink sink) {
        int size = bytes.limit();
        if (size < 13 || (bytes.get(0) & 0xC0) != 0x80 || (bytes.get(1) & 127) != 97
                || bytes.getInt(8) != session.id) return false;

        int flags = bytes.get(0) & 255;
        int start = 12 + 4 * (flags & 15);
        if ((flags & 0x10) != 0) {
            if (size < start + 4) return false;
            start += 4 + 4 * (bytes.getShort(start + 2) & 65535);
        }
        if ((flags & 0x20) != 0) {
            int padding = bytes.get(size - 1) & 255;
            if (padding == 0) return false;
            size -= padding;
        }
        if (start >= size) return false;
        int header = bytes.get(start++) & 255;
        int length = header & 15;
        if ((header & 128) != 0) {
            if (start >= size) return false;
            length = (length << 8) | (bytes.get(start++) & 255);
        }
        if (start + length > size) return false;
        int sequence = bytes.getShort(2) & 65535;
        if (session.sequence != -1) {
            int distance = (sequence - session.sequence) & 65535;
            if (distance == 0 || distance >= 32768) return false;
            if (distance != 1) session.sysex = null;
        }
        session.sequence = sequence;
        decode(bytes.array(), start, start + length, (header & 0x20) != 0, session, sink);
        return true;
    }

    private static void decode(byte[] bytes, int cursor, int end, boolean delta,
                               Session session, MidiStream.Sink sink) {
        int running = 0;
        byte[] message = new byte[3];
        while (cursor < end) {
            if (delta) {
                int count = 0;
                int value;
                do {
                    if (cursor >= end || ++count > 4) return;
                    value = bytes[cursor++] & 255;
                } while (value >= 128);
                if (cursor == end) return;
            }
            delta = true;
            int status = bytes[cursor] & 255;
            if (status < 128) {
                if (running == 0) return;
                status = running;
            } else {
                cursor++;
                if (status < 0xF0) running = status;
                else if (status < 0xF8) running = 0;
            }

            if (status == 0xF0 || status == 0xF7) {
                int payload = cursor;
                while (cursor < end && bytes[cursor] >= 0) cursor++;
                if (cursor == end) return;
                int tail = bytes[cursor++] & 255;
                if (status == 0xF0) {
                    session.sysex = new ByteArrayOutputStream();
                    session.sysex.write(0xF0);
                }
                if (session.sysex != null && (tail == 0xF0 || tail == 0xF7)
                        && session.sysex.size() + cursor - payload < 65536) {
                    session.sysex.write(bytes, payload, cursor - payload - 1);
                    if (tail == 0xF7) {
                        session.sysex.write(tail);
                        byte[] complete = session.sysex.toByteArray();
                        sink.accept(complete, complete.length);
                        session.sysex = null;
                    }
                } else session.sysex = null;
                continue;
            }

            int count = MidiStream.dataLength(status);
            if (cursor + count > end) return;
            message[0] = (byte) status;
            for (int i = 0; i < count; i++) {
                if (bytes[cursor] < 0) return;
                message[i + 1] = bytes[cursor++];
            }
            if (status < 0xF0) sink.accept(message, count + 1);
        }
    }

    private static ByteBuffer command(int type, int size) {
        return ByteBuffer.allocate(size).putShort((short) 0xFFFF).putShort((short) type);
    }

    private void send(int port, InetSocketAddress peer, ByteBuffer bytes) throws IOException {
        sockets[port].send(new DatagramPacket(bytes.array(), bytes.position(), peer));
    }

    @Override public void close() {
        for (DatagramSocket socket : sockets) if (socket != null) socket.close();
    }
}
