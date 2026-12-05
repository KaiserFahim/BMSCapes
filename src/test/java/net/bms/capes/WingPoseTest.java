package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class WingPoseTest {
    static int checks;
    static void check(boolean value) {checks++;if(!value)throw new AssertionError("Wing pose check "+checks);}
    public static void main(String[] args) {
        // Compare actual model corners against the independent 26.2 living-
        // renderer/hand-renderer chain. Two models have different, nonuniform
        // offhand transforms. Raw NONE rendering cannot pass this comparison.
        float pi=(float)Math.PI;
        for(boolean crouch:new boolean[]{false,true})for(boolean slim:new boolean[]{false,true})
        for(float yaw:new float[]{0,.4f,2.1f,4.8f})for(float anchor:new float[]{1.5f,1.8f,2.2f})
        for(boolean archivist:new boolean[]{false,true}) {
            float angle=(float)Math.toRadians(archivist?68.75:67);
            var item=new Matrix4f().translation((archivist?6f:5.5f)/16f,(archivist?0f:-6.5f)/16f,(archivist?12.75f:19.75f)/16f)
                    .rotateX(angle).scale(archivist?2.5f:2,archivist?2.32f:2,archivist?3.57f:2).translate(-.5f,-.5f,-.5f);
            var nativeHand=new Matrix4f().translate(0,crouch?-.125f:0,0)
                    .rotateY(pi-yaw).scale(-1,-1,1).translate(0,-1.501f,0)
                    .translate((slim?4.5f:5)/16f,(2+(crouch?3.2f:0))/16f,0)
                    .rotateX(-pi/10+(crouch?.4f:0)).rotateX(-pi/2).rotateY(pi)
                    .translate(-1f/16,2f/16,-10f/16).mul(item);
            var automatic=new Matrix4f().translation(0,anchor,0).rotateY(-yaw)
                    .mul(WingPose.local(anchor,crouch,slim,WingPose.ORIGINAL))
                    .rotateY(pi).mul(item);
            for(float x:new float[]{-.5f,.5f,1.8f})for(float y:new float[]{-.6f,.5f,1.25f})
            for(float z:new float[]{.2f,.8f}) {
                var a=nativeHand.transformPosition(new Vector3f(x,y,z));
                var b=automatic.transformPosition(new Vector3f(x,y,z));
                check(a.distance(b)<.00001f);
            }
        }
        var rest=WingPose.local(1.8f,false,false,WingPose.ORIGINAL);
        check(!rest.equals(WingPose.local(1.5f,true,false,WingPose.ORIGINAL),.00001f));
        check(!rest.equals(WingPose.local(1.8f,false,true,WingPose.ORIGINAL),.00001f));
        check(WingPose.requiresUpdate(null,rest));
        // Repeated moving ticks must not restart a local pose transform. Body
        // travel and yaw happen outside it; no walking/age/arm inputs exist.
        for(int tick=0;tick<256;tick++) {
            var stable=WingPose.local(1.8f,false,false,WingPose.ORIGINAL);
            check(!WingPose.requiresUpdate(rest,stable));
            // Passenger origin compensation must preserve the same placement
            // even if its anchor moves vertically (e.g. a pose change).
            float anchor=1.5f+tick/512f;
            var adjusted=new Matrix4f().translation(0,anchor,0)
                    .mul(WingPose.local(anchor,false,false,WingPose.ORIGINAL));
            var original=new Matrix4f().translation(0,1.8f,0).mul(rest);
            check(original.equals(adjusted,.00001f));
        }
        check(WingPose.requiresUpdate(rest,WingPose.local(1.5f,true,false,WingPose.ORIGINAL)));
        check(!WingPose.requiresUpdate(rest,new Matrix4f(rest).m30(rest.m30()+.0000001f)));
        check(WingPose.requiresUpdate(rest,new Matrix4f(rest).m30(rest.m30()+.01f)));
        check(WingPose.duplicate("soul:wings","soul:wings"));
        check(WingPose.duplicate("other:wings","soul:wings"));
        check(!WingPose.duplicate(null,"soul:wings"));
        check(!WingPose.duplicate("soul:wings",null));
        System.out.println("WingPoseTest: "+checks+" checks passed");
    }
}
