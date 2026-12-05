/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class BackFacing {
    private BackFacing() {
    }

    public static float body(float f, float f2, double d, double d2, boolean bl) {
        return BackFacing.body(f, f2, d, d2, bl, false);
    }

    public static float body(float f, float f2, double d, double d2, boolean bl, boolean bl2) {
        float f3;
        float f4;
        float f5;
        if (!Float.isFinite(f2)) {
            float f6 = f2 = Float.isFinite(f) ? f : 0.0f;
        }
        if (!Float.isFinite(f)) {
            f = f2;
        }
        float f7 = f;
        if (Double.isFinite(d) && Double.isFinite(d2) && d * d + d2 * d2 > 0.0025000002) {
            f5 = (float)Math.toDegrees(Math.atan2(d2, d)) - 90.0f;
            f4 = Math.abs(BackFacing.wrap(f2) - f5);
            float f8 = f7 = f4 > 95.0f && f4 < 265.0f ? f5 - 180.0f : f5;
        }
        if (bl) {
            f7 = f2;
        }
        f5 = f + BackFacing.wrap(f7 - f) * 0.3f;
        f4 = BackFacing.wrap(f2 - f5);
        float f9 = f3 = bl2 ? 15.0f : 50.0f;
        if (Math.abs(f4) > f3) {
            f5 += f4 - Math.copySign(f3, f4);
        }
        return BackFacing.wrap(f5);
    }

    public static float wrap(float f) {
        float f2 = f % 360.0f;
        if (f2 >= 180.0f) {
            f2 -= 360.0f;
        }
        if (f2 < -180.0f) {
            f2 += 360.0f;
        }
        return f2;
    }

    public static Matrix4f orient(Matrix4fc matrix4fc, float f) {
        return new Matrix4f().rotateY(-((float)Math.toRadians(BackFacing.wrap(f)))).mul(matrix4fc);
    }
}

