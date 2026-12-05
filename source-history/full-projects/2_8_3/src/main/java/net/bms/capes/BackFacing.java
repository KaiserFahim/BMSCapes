package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Body facing from live movement/look, plus explicit display-metadata rotation.
 * A client passenger follows its parent's position, not its parent's torso yaw.
 * Never rely on an attached ItemDisplay inheriting that yaw or on a server
 * player's cached visual body angle matching the locally rendered player.
 */
public final class BackFacing {
    private BackFacing() {}

    /** Ordinary 26.2 LivingEntity.tick/tickHeadTurn body-turn rules. */
    public static float body(float previous,float look,double dx,double dz,boolean attacking) {
        return body(previous,look,dx,dz,attacking,false);
    }
    public static float body(float previous,float look,double dx,double dz,boolean attacking,boolean blocking) {
        if(!Float.isFinite(look))look=Float.isFinite(previous)?previous:0;
        if(!Float.isFinite(previous))previous=look;
        float target=previous;
        if(Double.isFinite(dx) && Double.isFinite(dz) && dx*dx+dz*dz>.0025000002) {
            float movement=(float)Math.toDegrees(Math.atan2(dz,dx))-90;
            float difference=Math.abs(wrap(look)-movement);
            target=difference>95 && difference<265?movement-180:movement;
        }
        if(attacking)target=look;
        float next=previous+wrap(target-previous)*.3f;
        float headDelta=wrap(look-next);
        float limit=blocking?15:50; // Player's native blocking override.
        if(Math.abs(headDelta)>limit)next+=headDelta-Math.copySign(limit,headDelta);
        return wrap(next);
    }

    public static float wrap(float degrees) {
        float value=degrees%360;
        if(value>=180)value-=360;
        if(value< -180)value+=360;
        return value;
    }

    /** Entity yaw is always zero. The COMPLETE facing lives in metadata, so
     * local wearers and observers take the same rotation path, even mounted. */
    public static Matrix4f orient(Matrix4fc local,float yawDegrees) {
        return new Matrix4f().rotateY(-(float)Math.toRadians(wrap(yawDegrees))).mul(local);
    }
}
