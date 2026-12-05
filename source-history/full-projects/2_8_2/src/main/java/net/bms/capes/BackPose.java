package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Stable translation/rotation/uniform scale for native display interpolation.
 * Back models have a positive uniform attachment scale. Their item-model
 * transforms (including nonuniform scale) remain inside the client renderer.
 * A matrix has multiple rotation/scale factorizations. Describe this attachment
 * explicitly with a single rotation and identity right rotation, so interpolation
 * always has the same channel layout without a fresh matrix decomposition.
 */
public final class BackPose {
    private BackPose() {}
    public record Pose(Vector3f translation,Quaternionf rotation,float scale) {
        public Matrix4f matrix() {
            return new Matrix4f().translation(translation).rotate(rotation).scale(scale);
        }
    }
    public static Pose orient(Matrix4fc local,float yawDegrees) {
        var scale=local.getScale(new Vector3f());
        float size=(scale.x+scale.y+scale.z)/3;
        if(!Float.isFinite(size) || size<=0 || Math.abs(scale.x-size)>size*.0001f
                || Math.abs(scale.y-size)>size*.0001f || Math.abs(scale.z-size)>size*.0001f)
            throw new IllegalArgumentException("Back attachment must have a positive uniform scale");
        var yaw=new Quaternionf().rotateY(-(float)Math.toRadians(BackFacing.wrap(yawDegrees)));
        var translation=yaw.transform(local.getTranslation(new Vector3f()));
        var rotation=yaw.mul(local.getUnnormalizedRotation(new Quaternionf())).normalize();
        return new Pose(translation,rotation,size);
    }
    public static int interpolationTicks(double value) {
        return (int)CapeLogic.bounded(value,1,0,3);
    }
    public static int transitionTicks(Pose before,Pose after,int configured) {
        // Abrupt reversals should settle immediately rather than sweep a huge
        // wing through the wearer while interpolating its offset along a chord.
        // Ordinary walking/running turns stay below this one-update limit.
        return before!=null && Math.abs(before.rotation.dot(after.rotation))<.70710677f?0:configured;
    }
    public static int transitionTicks(Pose before,Pose after,int configured,boolean postureChanged) {
        return postureChanged?0:transitionTicks(before,after,configured);
    }
}
