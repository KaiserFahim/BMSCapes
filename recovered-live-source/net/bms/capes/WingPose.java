/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

public final class WingPose {
    public static final Settings ORIGINAL = new Settings(1.0f, 0.0f, 0.0f, 0.0f);

    private WingPose() {
    }

    public static Matrix4f local(float f, boolean bl, boolean bl2, Settings settings) {
        float f2 = -0.31415927f;
        if (bl) {
            f2 += 0.4f;
        }
        return new Matrix4f().translation(settings.x, settings.y - f, settings.z).scale(settings.scale).translate(0.0f, bl ? -0.125f : 0.0f, 0.0f).rotateX((float)Math.PI).translate(0.0f, -1.501f, 0.0f).translate((bl2 ? 4.5f : 5.0f) / 16.0f, (2.0f + (bl ? 3.2f : 0.0f)) / 16.0f, 0.0f).rotateX(f2).rotateX(-1.5707964f).rotateY((float)Math.PI).translate(-0.0625f, 0.125f, -0.625f).rotateY((float)(-Math.PI));
    }

    public static boolean requiresUpdate(Matrix4fc matrix4fc, Matrix4fc matrix4fc2) {
        return matrix4fc == null || !matrix4fc.equals(matrix4fc2, 1.0E-6f);
    }

    public static boolean duplicate(String string, String string2) {
        return string != null && string2 != null;
    }

    public record Settings(float scale, float x, float y, float z) {
    }
}

