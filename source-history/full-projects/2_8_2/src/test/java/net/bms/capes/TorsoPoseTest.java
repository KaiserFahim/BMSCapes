package net.bms.capes;
import org.joml.Vector3f;

public final class TorsoPoseTest {
    static int checks;
    static void near(float actual,float expected){checks++;if(Math.abs(actual-expected)>1e-5)throw new AssertionError(actual+" != "+expected);}
    public static void main(String[] args) {
        // Passenger height changes must cancel without moving the torso pivot.
        for(boolean crouch:new boolean[]{false,true})for(float anchor:new float[]{0,1.5f,1.8f,2.1f}) {
            var pose=TorsoPose.local(anchor,crouch);
            var root=pose.transformPosition(new Vector3f());root.y+=anchor;
            near(root.x,0);near(root.y,crouch?1.176f:1.501f);near(root.z,0);
            var hem=pose.transformPosition(new Vector3f(0,-.75f,0));hem.y+=anchor;
            near(hem.y,root.y-.75f*(float)Math.cos(crouch?.5:0));
            near(hem.z,-.75f*(float)Math.sin(crouch?.5:0));
            var scale=pose.getScale(new Vector3f());near(scale.x,1);near(scale.y,1);near(scale.z,1);
        }
        System.out.println("TorsoPoseTest: "+checks+" checks passed");
    }
}
