package tickwirecore.codec;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Compact binary writer for network snapshots and commands. Grows as needed.
 * Little-endian numeric encoding.
 */
public final class BitWriter {
    private byte[] buf;
    private int pos;

    public BitWriter() {
        this(256);
    }

    public BitWriter(int capacity) {
        buf = new byte[Math.max(16, capacity)];
    }

    public int position() {
        return pos;
    }

    public byte[] bytes() {
        return buf;
    }

    public byte[] toByteArray() {
        return Arrays.copyOf(buf, pos);
    }

    public void reset() {
        pos = 0;
    }

    private void ensure(int n) {
        int need = pos + n;
        if (need <= buf.length) return;
        int cap = Math.max(need, buf.length * 2);
        buf = Arrays.copyOf(buf, cap);
    }

    public BitWriter writeBool(boolean v) {
        ensure(1);
        buf[pos++] = (byte) (v ? 1 : 0);
        return this;
    }

    public BitWriter writeU8(int v) {
        ensure(1);
        buf[pos++] = (byte) (v & 0xff);
        return this;
    }

    public BitWriter writeU16(int v) {
        ensure(2);
        buf[pos++] = (byte) (v & 0xff);
        buf[pos++] = (byte) ((v >>> 8) & 0xff);
        return this;
    }

    public BitWriter writeI16(int v) {
        return writeU16(v);
    }

    public BitWriter writeI32(int v) {
        ensure(4);
        buf[pos++] = (byte) v;
        buf[pos++] = (byte) (v >>> 8);
        buf[pos++] = (byte) (v >>> 16);
        buf[pos++] = (byte) (v >>> 24);
        return this;
    }

    public BitWriter writeI64(long v) {
        ensure(8);
        for (int i = 0; i < 8; i++) buf[pos++] = (byte) (v >>> (i * 8));
        return this;
    }

    public BitWriter writeF32(float v) {
        return writeI32(Float.floatToRawIntBits(v));
    }

    public BitWriter writeF64(double v) {
        return writeI64(Double.doubleToRawLongBits(v));
    }

    public BitWriter writeVarUInt(int v) {
        long x = v & 0xFFFFFFFFL;
        while ((x & ~0x7fL) != 0) {
            writeU8((int) ((x & 0x7f) | 0x80));
            x >>>= 7;
        }
        writeU8((int) x);
        return this;
    }

    public BitWriter writeVarInt(int v) {
        int zig = (v << 1) ^ (v >> 31);
        return writeVarUInt(zig);
    }

    public BitWriter writeBytes(byte[] data) {
        if (data == null) {
            writeVarUInt(0);
            return this;
        }
        writeVarUInt(data.length);
        ensure(data.length);
        System.arraycopy(data, 0, buf, pos, data.length);
        pos += data.length;
        return this;
    }

    public BitWriter writeString(String s) {
        if (s == null || s.isEmpty()) return writeBytes(new byte[0]);
        return writeBytes(s.getBytes(StandardCharsets.UTF_8));
    }

    public BitWriter writeRaw(byte[] data, int off, int len) {
        if (len <= 0) return this;
        ensure(len);
        System.arraycopy(data, off, buf, pos, len);
        pos += len;
        return this;
    }
}
