/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import org.joml.Matrix4f;

final class TorsoPose {
    private TorsoPose() {
    }

    static Matrix4f local(float f, boolean bl) {
        return new Matrix4f().translation(0.0f, 1.501f - (bl ? 0.325f : 0.0f) - f, 0.0f).rotateX(bl ? 0.5f : 0.0f);
    }
}

