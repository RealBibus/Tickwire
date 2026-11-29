package tickwirecore.codec;

import java.nio.charset.StandardCharsets;

/** Little-endian binary reader matching {@link BitWriter}. */
public final class BitReader {
    private final byte[] buf;
    private final int end;
    private int pos;

    public BitReader(byte[] buf) {
        this(buf, 0, buf == null ? 0 : buf.length);
    }

    public BitReader(byte[] buf, int off, int len) {
        this.buf = buf == null ? new byte[0] : buf;
        this.pos = Math.max(0, off);
        this.end = Math.min(this.buf.length, this.pos + Math.max(0, len));
    }

    public int remaining() {
        return Math.max(0, end - pos);
    }

    public int position() {
        return pos;
    }

    private int need(int n) {
        if (pos + n > end) throw new IndexOutOfBoundsException("bitreader underflow");
        int p = pos;
        pos += n;
        return p;
    }

    public boolean readBool() {
        return buf[need(1)] != 0;
    }

    public int readU8() {
        return buf[need(1)] & 0xff;
    }

    public int readU16() {
        int p = need(2);
        return (buf[p] & 0xff) | ((buf[p + 1] & 0xff) << 8);
    }

    public short readI16() {
        return (short) readU16();
    }

    public int readI32() {
        int p = need(4);
        return (buf[p] & 0xff)
                | ((buf[p + 1] & 0xff) << 8)
                | ((buf[p + 2] & 0xff) << 16)
                | ((buf[p + 3] & 0xff) << 24);
    }

    public long readI64() {
        long v = 0;
        for (int i = 0; i < 8; i++) v |= ((long) readU8() & 0xff) << (i * 8);
        return v;
    }

    public float readF32() {
        return Float.intBitsToFloat(readI32());
    }

    public double readF64() {
        return Double.longBitsToDouble(readI64());
    }

    public int readVarUInt() {
        int shift = 0;
        int result = 0;
        for (int i = 0; i < 5; i++) {
            int b = readU8();
            result |= (b & 0x7f) << shift;
            if ((b & 0x80) == 0) return result;
            shift += 7;
        }
        throw new IllegalArgumentException("varuint too long");
    }

    public int readVarInt() {
        int zig = readVarUInt();
        return (zig >>> 1) ^ -(zig & 1);
    }

    public byte[] readBytes() {
        int len = readVarUInt();
        if (len < 0 || len > remaining()) throw new IndexOutOfBoundsException("bad byte length");
        int p = need(len);
        byte[] out = new byte[len];
        System.arraycopy(buf, p, out, 0, len);
        return out;
    }

    public String readString() {
        byte[] data = readBytes();
        return data.length == 0 ? "" : new String(data, StandardCharsets.UTF_8);
    }

    public byte[] readRaw(int len) {
        if (len < 0 || len > remaining()) throw new IndexOutOfBoundsException("bad raw length");
        int p = need(len);
        byte[] out = new byte[len];
        System.arraycopy(buf, p, out, 0, len);
        return out;
    }
}
