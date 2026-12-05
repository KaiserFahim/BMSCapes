/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import net.bms.capes.CapeLogic;
import net.bms.capes.TorsoPose;
import org.joml.Matrix4f;

final class MetalCapePose {
    static final float EXTRA_CLEARANCE = 0.14f;

    private MetalCapePose() {
    }

    static Matrix4f local(float f, boolean bl, float f2, CapeLogic.Motion motion, float f3) {
        float f4 = bl ? 0.5f : 0.0f;
        float f5 = 1.501f - (bl ? 0.325f : 0.0f);
        float f6 = motion.neckHeight() - (bl ? 0.075f : 0.0f);
        float f7 = Math.max(0.27f, motion.backOffset() + f3);
        float f8 = Math.max(0.0f, (float)Math.toRadians(motion.swing()) - f4);
        return TorsoPose.local(f, bl).translate(0.0f, f6 - f5, -f7).rotateX(f8).rotateZ((float)Math.toRadians(motion.side())).scale(f2);
    }
}

