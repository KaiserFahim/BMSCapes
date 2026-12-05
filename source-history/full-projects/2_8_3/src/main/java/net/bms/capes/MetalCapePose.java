package net.bms.capes;

import org.joml.Matrix4f;

/** Progression capes only. The offhand-reference cosmetic path is unchanged. */
final class MetalCapePose {
    private MetalCapePose() {}
    static final float EXTRA_CLEARANCE = .14f;

    static Matrix4f local(float passengerHeight, boolean crouch, float scale,
                          CapeLogic.Motion motion, float extraClearance) {
        float pitch=crouch?.5f:0;
        float bodyHeight=1.501f-(crouch?.325f:0);
        // The old cape settings lower the neck by .25 when sneaking, while
        // AvatarRenderer lowers the actual body pivot by .325. Correct the
        // difference, and move the attachment offset with the tilted torso.
        float neckHeight=motion.neckHeight()-(crouch?.075f:0);
        float back=Math.max(.27f,motion.backOffset()+extraClearance);
        // A cape may lift away from the torso; never pitch its hem into it.
        float relativeSwing=Math.max(0,(float)Math.toRadians(motion.swing())-pitch);
        return TorsoPose.local(passengerHeight,crouch)
                .translate(0,neckHeight-bodyHeight,-back)
                .rotateX(relativeSwing)
                .rotateZ((float)Math.toRadians(motion.side()))
                .scale(scale);
    }
}
