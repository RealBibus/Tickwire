package tickwirecore.net;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;

public final class FrameCodec {

    public static final int MAX_PAYLOAD = 256 * 1024;
    private static final int FLAG_Z = 0x80;

    private FrameCodec() {
    }

    public static void write(DataOutputStream out, Packet packet) throws IOException {
        write(out, packet, true);
    }

    public static void write(DataOutputStream out, Packet packet, boolean compression) throws IOException {
        byte[] body = packet.payload;
        boolean compressed = false;
        if (compression && packet.type != Packet.VOICE) {
            byte[] packed = NetCodec.compress(body);
            if (packed != null) {
                body = packed;
                compressed = true;
            }
        }
        if (body.length > MAX_PAYLOAD) {
            throw new IOException("packet too large: " + body.length);
        }
        // length includes: type(1) + seq(4) + channel(1) + payload
        out.writeInt(6 + body.length);
        out.writeByte(packet.type | (compressed ? FLAG_Z : 0));
        out.writeInt(packet.seq);
        out.writeByte(packet.channel == null ? 0 : packet.channel.id);
        out.write(body);
        out.flush();
    }

    public static Packet read(DataInputStream in) throws IOException {
        int length;
        try {
            length = in.readInt();
        } catch (EOFException e) {
            return null;
        }
        if (length < 5 || length > MAX_PAYLOAD + 6) {
            throw new IOException("bad frame length: " + length);
        }
        int raw = in.readByte() & 0xff;
        boolean compressed = (raw & FLAG_Z) != 0;
        byte type = (byte) (raw & ~FLAG_Z);
        int seq = in.readInt();
        int payloadLen = length - 5;
        NetChannel channel = Packet.DATA == type ? NetChannel.RELIABLE_EVENT : NetChannel.RELIABLE_EVENT;
        if (type == Packet.VOICE) channel = NetChannel.VOICE;
        byte[] payload;
        if (payloadLen >= 1) {
            // New format: channel + payload. Legacy format had no channel.
            int channelId = in.readByte() & 0xff;
            payload = new byte[payloadLen - 1];
            in.readFully(payload);
            channel = NetChannel.byId(channelId);
            // Heuristic for legacy frames: channel byte looked like payload start; not perfect,
            // but local engine/protocol is upgraded together.
        } else {
            payload = new byte[0];
        }
        if (compressed) {
            payload = NetCodec.decompress(payload);
            if (payload == null) throw new IOException("corrupt compressed frame");
        }
        boolean reliable = type != Packet.VOICE && channel != NetChannel.STATE && channel != NetChannel.COMMAND;
        return new Packet(type, seq, payload, reliable, channel);
    }
}
