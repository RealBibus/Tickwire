package tickwirecore.codec;

/** Quantization helpers for compact network state. */
public final class Quant {
    private Quant() {}

    public static int quantize(float v, float scale) {
        return Math.round(v * scale);
    }

    public static float dequantize(int v, float scale) {
        return scale == 0f ? 0f : v / scale;
    }

    public static int clampI(int v, int min, int max) {
        return v < min ? min : (v > max ? max : v);
    }

    public static int packUnitFloat(float v, int bits) {
        int max = (1 << bits) - 1;
        float c = v < 0f ? 0f : (v > 1f ? 1f : v);
        return Math.round(c * max);
    }

    public static float unpackUnitFloat(int v, int bits) {
        int max = (1 << bits) - 1;
        if (max <= 0) return 0f;
        int c = clampI(v, 0, max);
        return c / (float) max;
    }
}
