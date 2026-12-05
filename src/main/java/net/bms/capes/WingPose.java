package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/** Java 26.2's ordinary LEFT/ITEM arm transform, relative to a player passenger.
 * The client applies the ORIGINAL model's thirdperson_lefthand transform after
 * this matrix, including its nonuniform scale. No model vertices are rebuilt.
 * Keep a neutral hand reference for placement only. Never drive this back
 * attachment from walking, age, attacks or arm bob: those rotate the whole wing.
 */
public final class WingPose {
    private WingPose() {}
    public record Settings(float scale, float x, float y, float z) {}
    public static final Settings ORIGINAL = new Settings(1,0,0,0);

    public static Matrix4f local(float passengerHeight, boolean crouch, boolean slim, Settings settings) {
        float armX=-(float)Math.PI/10;
        if(crouch)armX+=.4f;
        // LivingEntityRenderer: RY(180-yaw) S(-1,-1,1) T(0,-1.501,0).
        // After removing the display's RY(-yaw), RY(pi)S(-1,-1,1)=RX(pi).
        // Crouching AvatarRenderer also adds -2/16 before the model transform.
        return new Matrix4f().translation(settings.x,settings.y-passengerHeight,settings.z)
                .scale(settings.scale)
                .translate(0,crouch?-.125f:0,0)
                .rotateX((float)Math.PI)
                .translate(0,-1.501f,0)
                .translate((slim?4.5f:5f)/16f,(2f+(crouch?3.2f:0))/16f,0)
                .rotateX(armX)
                .rotateX(-(float)Math.PI/2).rotateY((float)Math.PI)
                .translate(-1f/16,2f/16,-10f/16)
                // ItemDisplayRenderer adds RY(pi) immediately before item rendering.
                .rotateY(-(float)Math.PI);
    }

    /** Avoid restarting client matrix interpolation for an unchanged pose. */
    public static boolean requiresUpdate(Matrix4fc previous,Matrix4fc desired) {
        return previous==null || !previous.equals(desired,.000001f);
    }

    /** A real wing item already has its own native held-item rendering. */
    public static boolean duplicate(String physicalWingId, String automaticWingId) {
        return physicalWingId!=null && automaticWingId!=null;
    }
}
