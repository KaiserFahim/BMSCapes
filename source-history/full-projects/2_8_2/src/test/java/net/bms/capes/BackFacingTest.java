package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class BackFacingTest {
    static int checks;
    static void check(boolean value) {checks++;if(!value)throw new AssertionError("Back facing check "+checks);}
    static void near(float expected,float actual) {check(Math.abs(BackFacing.wrap(expected-actual))<.001f);}
    public static void main(String[] args) {
        near(0,BackFacing.body(0,0,0,.2,false));
        near(0,BackFacing.body(0,0,0,-.2,false)); // Walking backward must not reverse the torso.
        near(0,BackFacing.body(0,30,0,0,false)); // Small idle head turns leave the torso alone.
        near(40,BackFacing.body(0,90,0,0,false)); // Head/torso separation is bounded to 50 degrees.
        near(75,BackFacing.body(0,90,0,0,false,true)); // A raised shield bounds separation to 15.
        near(9,BackFacing.body(0,30,0,0,true)); // Swinging turns the torso toward look.
        near(-180,BackFacing.wrap(180));
        near(-179,BackFacing.wrap(181));
        near(179,BackFacing.wrap(-181));
        check(Float.isFinite(BackFacing.body(Float.NaN,Float.NaN,0,0,false)));
        check(Float.isFinite(BackFacing.body(0,90,Double.NaN,Double.POSITIVE_INFINITY,false)));

        // Repeated walking turns remain coupled to live look/movement, even
        // when a server's cached visual body angle would have stayed at zero.
        float body=0;
        for(int tick=0;tick<288;tick++) {
            float look=BackFacing.wrap(tick*5);
            double radians=Math.toRadians(look);
            body=BackFacing.body(body,look,-Math.sin(radians)*.2,Math.cos(radians)*.2,false);
            check(Math.abs(BackFacing.wrap(look-body))<=50.0001f);
            if(tick%72==18)check(Math.abs(body)>30); // Cannot remain world-aligned.
        }

        // The regression: entity yaw remains ZERO after client attachment.
        // The old approach rotated the entity separately and left the model
        // metadata unchanged. Compare the new metadata-only path against the
        // native hand renderer for many actual model points and body headings.
        float pi=(float)Math.PI;
        for(float degrees:new float[]{0,45,90,135,179,181,225,270,315,359})
        for(boolean crouch:new boolean[]{false,true})for(boolean slim:new boolean[]{false,true})
        for(boolean archivist:new boolean[]{false,true}) {
            float yaw=(float)Math.toRadians(degrees),anchor=crouch?1.5f:1.8f;
            var item=new Matrix4f().translation((archivist?6f:5.5f)/16,(archivist?0f:-6.5f)/16,(archivist?12.75f:19.75f)/16)
                    .rotateX((float)Math.toRadians(archivist?68.75:67))
                    .scale(archivist?2.5f:2,archivist?2.32f:2,archivist?3.57f:2).translate(-.5f,-.5f,-.5f);
            var expected=new Matrix4f().translate(0,crouch?-.125f:0,0)
                    .rotateY(pi-yaw).scale(-1,-1,1).translate(0,-1.501f,0)
                    .translate((slim?4.5f:5)/16,(2+(crouch?3.2f:0))/16,0)
                    .rotateX(-pi/10+(crouch?.4f:0)).rotateX(-pi/2).rotateY(pi)
                    .translate(-1f/16,2f/16,-10f/16).mul(item);
            var local=WingPose.local(anchor,crouch,slim,WingPose.ORIGINAL);
            var unchanged=new Matrix4f(local);
            var metadata=BackFacing.orient(local,degrees);
            check(local.equals(unchanged)); // Composition must not mutate the cached local pose.
            var display=new Matrix4f().translation(0,anchor,0)
                    // No entity rotation here: the metadata must carry ALL yaw.
                    .mul(metadata).rotateY(pi).mul(item);
            for(float x:new float[]{-.5f,.5f,1.8f})for(float y:new float[]{-.6f,.5f,1.25f})
            for(float z:new float[]{.2f,.8f}) {
                var a=expected.transformPosition(new Vector3f(x,y,z));
                var b=display.transformPosition(new Vector3f(x,y,z));
                check(a.distance(b)<.00002f);
            }
            if(degrees==90) {
                var oldDisplay=new Matrix4f().translation(0,anchor,0).mul(local).rotateY(pi).mul(item);
                var oldPoint=oldDisplay.transformPosition(new Vector3f(1.8f,.5f,.8f));
                var correct=display.transformPosition(new Vector3f(1.8f,.5f,.8f));
                check(oldPoint.distance(correct)>.5f); // Old fixed-facing path MUST fail this scene.
            }
        }
        var capeLocal=new Matrix4f().translation(0,1,-.2f);
        var side=BackFacing.orient(capeLocal,90).transformPosition(new Vector3f());
        check(side.distance(new Vector3f(.2f,1,0))<.00001f); // Rotate offsets with the torso too.
        check(BackFacing.orient(capeLocal,179).equals(BackFacing.orient(capeLocal,-181),.000001f));
        check(WingPose.requiresUpdate(BackFacing.orient(capeLocal,0),BackFacing.orient(capeLocal,90)));
        check(!WingPose.requiresUpdate(BackFacing.orient(capeLocal,90),BackFacing.orient(capeLocal,90)));
        System.out.println("BackFacingTest: "+checks+" checks passed");
    }
}
