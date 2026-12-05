package net.bms.capes;

import java.nio.file.Files;
import java.nio.file.Path;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class MetalCapePoseTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    public static void main(String[] args) throws Exception {
        var vertices=Files.readAllLines(Path.of(args[0])).stream().map(line->{
            var p=line.split(",");return new Vector3f(Float.parseFloat(p[1]),Float.parseFloat(p[2]),Float.parseFloat(p[3]));
        }).toList();
        check(vertices.size()==72,"Use all authored vertices from all three progression capes");
        int oldCollisions=0;
        for(boolean crouch:new boolean[]{false,true})for(float anchor:new float[]{1.5f,1.8f})
        for(float yaw:new float[]{-179,-90,0,45,179})for(float side:new float[]{-4,0,4})
        for(boolean sway:new boolean[]{false,true}) {
            var motion=sway?CapeLogic.motion(.28f,side*12.5f,20,crouch,true,1.5f,1.25f,.14f,32):BackLogic.attached(crouch,1.5f,1.25f,.14f);
            var local=MetalCapePose.local(anchor,crouch,1.25f,motion,MetalCapePose.EXTRA_CLEARANCE);
            var result=BackPose.orient(local,yaw).matrix();
            var body=BackPose.orient(TorsoPose.local(anchor,crouch),yaw).matrix();
            var inverse=new Matrix4f(body).invert();
            for(var vertex:vertices) {
                var point=inverse.transformPosition(result.transformPosition(new Vector3f(vertex)));
                // Vanilla body half depth .125 + armor dilation .0625.
                // Ensure every authored point clears this plane by >= .0175.
                check(point.z<=-.205f,"Cape enters armored torso plane: "+point+" crouch="+crouch+" sway="+sway);
            }
            var old=new Matrix4f().translation(0,motion.neckHeight()-anchor,-motion.backOffset())
                    .rotateX((float)Math.toRadians(motion.swing())).rotateZ((float)Math.toRadians(motion.side())).scale(1.25f);
            var oldRelative=new Matrix4f(TorsoPose.local(anchor,crouch)).invert().mul(old);
            for(var vertex:vertices)if(oldRelative.transformPosition(new Vector3f(vertex)).z>-.1875f)oldCollisions++;
            var dims=local.getScale(new Vector3f());
            check(dims.distance(new Vector3f(1.25f))<.00001,"Preserve model size");
        }
        check(oldCollisions>0,"Fixture must reproduce the old overlap");
        // Passenger height changes cancel; the pose is anchored to the body.
        for(boolean crouch:new boolean[]{false,true}) {
            var motion=BackLogic.attached(crouch,1.5f,1.25f,.14f);
            var a=MetalCapePose.local(1.8f,crouch,1.25f,motion,.10f).translateLocal(0,1.8f,0);
            var b=MetalCapePose.local(1.5f,crouch,1.25f,motion,.10f).translateLocal(0,1.5f,0);
            check(a.equals(b,.00001f),"No passenger posture trail");
        }
        System.out.println("MetalCapePoseTest: "+checks+" checks passed; reproduced "+oldCollisions+" old torso-plane overlaps");
    }
}
