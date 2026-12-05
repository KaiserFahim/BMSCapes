/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

public final class CapeLogic {
    private CapeLogic() {
    }

    public static boolean eligible(Status status) {
        return status.online && !status.dead && !status.invisible && !status.spectator && !status.sleeping && !status.swimming && !status.gliding && !status.riptiding && !status.riding;
    }

    public static boolean visible(boolean bl, boolean bl2, boolean bl3, boolean bl4, double d, double d2) {
        return bl && bl2 && (!bl3 || bl4) && Double.isFinite(d) && d <= d2 * d2;
    }

    public static float wrappedDelta(float f, float f2) {
        float f3 = (f - f2) % 360.0f;
        if (f3 >= 180.0f) {
            f3 -= 360.0f;
        }
        if (f3 < -180.0f) {
            f3 += 360.0f;
        }
        return f3;
    }

    public static Motion motion(double d, float f, long l, boolean bl, boolean bl2, float f2, float f3, float f4, float f5) {
        float f6;
        double d2 = Double.isFinite(d) ? Math.max(0.0, Math.min(0.6, d)) : 0.0;
        float f7 = f6 = bl2 ? (float)(d2 * 55.0 + 0.8 * Math.sin((double)l * 0.09)) : 0.0f;
        if (bl) {
            f6 += 14.0f;
        }
        f6 = Math.max(0.0f, Math.min(f5, f6));
        float f8 = bl2 ? Math.max(-4.0f, Math.min(4.0f, f * 0.08f)) : 0.0f;
        return new Motion(f6, f8, bl ? f3 : f2, f4 + (bl ? 0.04f : 0.0f));
    }

    public static double bounded(double d, double d2, double d3, double d4) {
        return Double.isFinite(d) ? Math.max(d3, Math.min(d4, d)) : d2;
    }

    public record Status(boolean online, boolean dead, boolean invisible, boolean spectator, boolean sleeping, boolean swimming, boolean gliding, boolean riptiding, boolean riding) {
    }

    public record Motion(float swing, float side, float neckHeight, float backOffset) {
    }
}

