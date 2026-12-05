/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import net.bms.capes.BackFacing;
import net.bms.capes.CapeLogic;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class BackPose {
    private BackPose() {
    }

    public static Pose orient(Matrix4fc matrix4fc, float f) {
        Vector3f vector3f = matrix4fc.getScale(new Vector3f());
        float f2 = (vector3f.x + vector3f.y + vector3f.z) / 3.0f;
        if (!Float.isFinite(f2) || f2 <= 0.0f || Math.abs(vector3f.x - f2) > f2 * 1.0E-4f || Math.abs(vector3f.y - f2) > f2 * 1.0E-4f || Math.abs(vector3f.z - f2) > f2 * 1.0E-4f) {
            throw new IllegalArgumentException("Back attachment must have a positive uniform scale");
        }
        Quaternionf quaternionf = new Quaternionf().rotateY(-((float)Math.toRadians(BackFacing.wrap(f))));
        Vector3f vector3f2 = quaternionf.transform(matrix4fc.getTranslation(new Vector3f()));
        Quaternionf quaternionf2 = quaternionf.mul((Quaternionfc)matrix4fc.getUnnormalizedRotation(new Quaternionf())).normalize();
        return new Pose(vector3f2, quaternionf2, f2);
    }

    public static int interpolationTicks(double d) {
        return (int)CapeLogic.bounded(d, 1.0, 0.0, 3.0);
    }

    public static int transitionTicks(Pose pose, Pose pose2, int n) {
        return pose != null && Math.abs(pose.rotation.dot(pose2.rotation)) < 0.70710677f ? 0 : n;
    }

    public static int transitionTicks(Pose pose, Pose pose2, int n, boolean bl) {
        return bl ? 0 : BackPose.transitionTicks(pose, pose2, n);
    }

    public record Pose(Vector3f translation, Quaternionf rotation, float scale) {
        public Matrix4f matrix() {
            return new Matrix4f().translation((Vector3fc)this.translation).rotate((Quaternionfc)this.rotation).scale(this.scale);
        }
    }
}

