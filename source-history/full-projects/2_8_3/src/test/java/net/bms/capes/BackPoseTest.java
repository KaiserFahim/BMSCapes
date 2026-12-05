package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class BackPoseTest {
    static int checks;
    static void check(boolean value) {checks++;if(!value)throw new AssertionError("Back pose check "+checks);}
    static BackPose.Pose lerp(BackPose.Pose a,BackPose.Pose b,float progress) {
        return new BackPose.Pose(new Vector3f(a.translation()).lerp(b.translation(),progress),
                new Quaternionf(a.rotation()).slerp(b.rotation(),progress),a.scale()+(b.scale()-a.scale())*progress);
    }
    static void equivalent(Matrix4f expected,Matrix4f actual) {
        for(var point:new Vector3f[]{new Vector3f(),new Vector3f(1.8f,.5f,.8f),new Vector3f(-1.8f,-.6f,.2f)}) {
            float error=expected.transformPosition(new Vector3f(point)).distance(actual.transformPosition(new Vector3f(point)));
            if(error>=.0001f)throw new AssertionError("Endpoint error "+error+" at "+point+"\n"+expected+"\n"+actual);
            check(error<.0001f); // <0.1 mm even after the largest item/attachment scales.
        }
    }
    public static void main(String[] args) {
        check(BackPose.interpolationTicks(1)==1);check(BackPose.interpolationTicks(Double.NaN)==1);
        check(BackPose.interpolationTicks(Double.POSITIVE_INFINITY)==1);
        check(BackPose.interpolationTicks(-1)==0);check(BackPose.interpolationTicks(5)==3);
        check(BackPose.interpolationTicks(0)==0);
        // Preserve the already-working endpoint transforms: classic/slim skins,
        // crouching and attachment scales, plus both original item transforms.
        for(float yaw:new float[]{-181,-179,-90,-1,0,45,90,179,181,359})
        for(boolean crouch:new boolean[]{false,true})for(boolean slim:new boolean[]{false,true})
        for(float scale:new float[]{.1f,1,3}) {
            var local=WingPose.local(crouch?1.5f:1.8f,crouch,slim,new WingPose.Settings(scale,.04f,-.03f,.02f));
            var untouched=new Matrix4f(local);
            var pose=BackPose.orient(local,yaw);
            check(local.equals(untouched));
            var expected=BackFacing.orient(local,yaw);
            equivalent(expected,pose.matrix());
            for(boolean archivist:new boolean[]{false,true}) {
                var item=new Matrix4f().translation((archivist?6f:5.5f)/16,(archivist?0f:-6.5f)/16,(archivist?12.75f:19.75f)/16)
                        .rotateX((float)Math.toRadians(archivist?68.75:67))
                        .scale(archivist?2.5f:2,archivist?2.32f:2,archivist?3.57f:2).translate(-.5f,-.5f,-.5f);
                equivalent(new Matrix4f(expected).rotateY((float)Math.PI).mul(item),
                        pose.matrix().rotateY((float)Math.PI).mul(item));
            }
        }
        // Interpolate turns across +/-180 with the same TRS/quaternion rule as
        // the client. A circular arc must stay rigid; no scaling/axis flips.
        var local=WingPose.local(1.8f,false,false,WingPose.ORIGINAL);
        for(float yaw:new float[]{-179,-120,-90,-45,-1,0,45,90,120,175,179,359}) {
            var a=BackPose.orient(local,yaw);var b=BackPose.orient(local,yaw+6);
            check(BackPose.transitionTicks(a,b,1)==1);
            for(int frame=0;frame<=6;frame++) {
                float t=frame/6f;var sample=lerp(a,b,t);
                var desired=BackPose.orient(local,yaw+6*t);
                check(Math.abs(sample.rotation().dot(desired.rotation()))>.99999f);
                check(Math.abs(sample.rotation().lengthSquared()-1)<.00001f);
                var dimensions=sample.matrix().getScale(new Vector3f());
                check(dimensions.distance(new Vector3f(a.scale()))<.00001f);
                var p=sample.matrix().transformPosition(new Vector3f(-2,0,0));
                var q=sample.matrix().transformPosition(new Vector3f(2,0,0));
                check(Math.abs(p.distance(q)-4*a.scale())<.00001f);
                // Offset follows a short chord. Bound its deviation from the
                // exact circular offset during one ordinary six-degree turn.
                check(sample.translation().distance(desired.translation())<.002f);
            }
        }
        var at0=BackPose.orient(local,0);var at180=BackPose.orient(local,180);
        check(BackPose.transitionTicks(at0,at180,1)==0);
        check(BackPose.transitionTicks(at0,BackPose.orient(local,60),1)==1);
        check(BackPose.transitionTicks(at0,BackPose.orient(local,6),0)==0);
        check(BackPose.transitionTicks(null,at0,1)==1);
        // At 60 FPS a one-tick transition supplies intermediate orientations;
        // instant updates hold then jump six degrees every third frame.
        float smoothMax=0,instantMax=0,lastSmooth=0,lastInstant=0;
        float start=0;
        for(int tick=1;tick<=20;tick++) {
            var a=BackPose.orient(local,start);var b=BackPose.orient(local,tick*6);
            for(int frame=0;frame<3;frame++) {
                var pose=lerp(a,b,frame/3f);
                // Compare to the fixed local orientation, not to world axes.
                var relative=new Quaternionf(pose.rotation()).mul(new Quaternionf(at0.rotation()).conjugate());
                var direction=relative.transform(new Vector3f(0,0,1));
                float angle=(float)-Math.toDegrees(Math.atan2(direction.x,direction.z));
                if(tick>1 || frame>0) {
                    smoothMax=Math.max(smoothMax,Math.abs(BackFacing.wrap(angle-lastSmooth)));
                    instantMax=Math.max(instantMax,Math.abs(tick*6-lastInstant));
                }
                lastSmooth=angle;lastInstant=tick*6;
            }
            start+=(tick*6-start)*2/3f;
        }
        check(smoothMax<instantMax*.6f);
        // Three physical armor capes use the same stable TRS with uniform scale.
        for(float scale:new float[]{.1f,1.25f,3})for(float yaw:new float[]{-179,0,90,179}) {
            var cape=new Matrix4f().translation(0,-.3f,-.14f).rotateX(.2f).rotateZ(-.1f).scale(scale);
            equivalent(BackFacing.orient(cape,yaw),BackPose.orient(cape,yaw).matrix());
        }
        boolean rejected=false;
        try{BackPose.orient(new Matrix4f().scale(1,2,3),0);}catch(IllegalArgumentException expected){rejected=true;}
        check(rejected);
        System.out.println("BackPoseTest: "+checks+" checks passed");
    }
}
