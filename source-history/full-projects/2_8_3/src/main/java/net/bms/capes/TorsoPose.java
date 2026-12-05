package net.bms.capes;
import org.joml.Matrix4f;

/** Player body pivot: native standing/crouching model offsets, in blocks. */
final class TorsoPose {
    private TorsoPose() {}
    static Matrix4f local(float passengerHeight,boolean crouch) {
        // Avatar crouch offset -2/16 and body pivot +3.2/16 downward.
        return new Matrix4f().translation(0,1.501f-(crouch?.325f:0)-passengerHeight,0)
                .rotateX(crouch?.5f:0);
    }
}
