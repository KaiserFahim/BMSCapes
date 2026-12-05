package net.bms.capes;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Plain Java assertions; no test libraries or production mocks are shipped. */
public final class CapeLogicTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        check(CapeLogic.eligible(new CapeLogic.Status(true,false,false,false,false,false,false,false,false)),"normal wearer");
        check(!CapeLogic.eligible(new CapeLogic.Status(false,false,false,false,false,false,false,false,false)),"offline cleanup");
        for (int hidden = 0; hidden < 8; hidden++) {
            boolean[] flags = new boolean[8];flags[hidden] = true;
            check(!CapeLogic.eligible(new CapeLogic.Status(true,flags[0],flags[1],flags[2],flags[3],flags[4],flags[5],flags[6],flags[7])),"hidden pose " + hidden);
        }
        check(CapeLogic.visible(true,true,false,true,100,48),"normal observer");
        check(!CapeLogic.visible(true,false,false,true,100,48),"vanished from viewer");
        check(!CapeLogic.visible(false,true,false,true,0,48),"different world");
        check(!CapeLogic.visible(true,true,true,false,0,48),"hide own cape");
        check(!CapeLogic.visible(true,true,false,true,2401,48),"view distance");
        check(!CapeLogic.visible(true,true,false,true,Double.NaN,48),"invalid distance");
        check(CapeLogic.wrappedDelta(-179,179)==2,"positive yaw wrap");
        check(CapeLogic.wrappedDelta(179,-179)==-2,"negative yaw wrap");
        var rest=CapeLogic.motion(0,0,0,false,false,1.5f,1.25f,.2f,32);
        check(rest.swing()==0 && rest.side()==0 && rest.neckHeight()==1.5f,"disabled animation rest");
        var running=CapeLogic.motion(2,1000,100,true,true,1.5f,1.25f,.2f,32);
        check(running.swing()<=32 && running.swing()>=0,"swing bounded at speed/teleport extremes");
        check(running.side()==4 && running.neckHeight()==1.25f,"turn bounded and crouch anchor");
        check(Math.abs(running.backOffset()-.24f)<.00001,"crouch clears armor back");
        check(Float.isFinite(CapeLogic.motion(Double.NaN,0,0,false,true,1.5f,1.25f,.2f,32).swing()),"invalid velocity guarded");
        check(CapeLogic.bounded(Double.NaN,48,8,96)==48,"invalid configuration fallback");
        check(CapeLogic.bounded(1000,48,8,96)==96,"configuration upper bound");
        // Reproduce the actual vanilla display transform: entity -yaw, display
        // translation/swing/scale, then native ItemDisplay's 180-degree Y turn.
        // Model point is below the neck with its source back direction +Z.
        for (int yaw : new int[]{0,90,180,270}) {
            Matrix4f transform=new Matrix4f().rotateY((float)Math.toRadians(-yaw))
                    .translate(0,1.5f,-.2f).rotateX((float)Math.toRadians(20))
                    .scale(1.25f).rotateY((float)Math.PI);
            Vector3f hem=transform.transformPosition(new Vector3f(0,-.8f,.12f));
            double theta=Math.toRadians(yaw);
            double backward=hem.x*Math.sin(theta)-hem.z*Math.cos(theta);
            check(backward>0,"cape stays behind at cardinal yaw " + yaw);
            check(hem.y>0 && hem.y<1.5,"hem remains below shoulder above floor");
        }
        System.out.println("CapeLogicTest: " + checks + " checks passed");
    }
}
