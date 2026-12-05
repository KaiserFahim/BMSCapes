package net.bms.capes;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.joml.Vector3f;

public final class MetalCapeMotionTest {
    static int checks;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static boolean inLeg(Vector3f p,float angle,float legX) {
        float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
        float y=(p.y-.75f)*c+p.z*s,z=-(p.y-.75f)*s+p.z*c;
        return Math.abs(p.x-legX)<.1874f && y<0 && y>-.75f && Math.abs(z)<.1874f;
    }
    public static void main(String[] args) throws Exception {
        float value=0;
        for(int i=0;i<40;i++) {
            float next=MetalCapeMotion.step(value,.28,true,40);
            check(next>=value && next<=36,"Smooth bounded running lift");value=next;
        }
        check(Math.abs(value-36)<.025,"Running target reached");
        for(int i=0;i<40;i++) {
            float next=MetalCapeMotion.step(value,0,true,40);
            check(next<=value && next>=0,"Smooth bounded settling");value=next;
        }
        check(value==0,"Rest settles exactly");
        check(MetalCapeMotion.step(0,Double.NaN,true,32)==0,"Invalid speed does not explode");
        check(MetalCapeMotion.step(0,1,true,0)==0,"Zero maximum disables lift");
        check(MetalCapeMotion.step(0,.28,false,32)==0,"Disabled movement stays at rest");
        var v=Files.readAllLines(Path.of(args[0])).stream().map(line->{
            var p=line.split(",");return new Vector3f(Float.parseFloat(p[1]),Float.parseFloat(p[2]),Float.parseFloat(p[3]));
        }).toList();
        // Sample all authored cape surfaces, not only vertices. Each 8-point
        // group is a rotated source cube with the original binary XYZ order.
        var surface=new ArrayList<Vector3f>();
        for(int box=0;box<v.size();box+=8)for(int x=0;x<=4;x++)for(int y=0;y<=4;y++)for(int z=0;z<=4;z++) {
            if(x>0 && x<4 && y>0 && y<4 && z>0 && z<4)continue;
            var p=new Vector3f();
            for(int i=0;i<8;i++) {
                float weight=((i&4)==0?1-x/4f:x/4f)*((i&2)==0?1-y/4f:y/4f)*((i&1)==0?1-z/4f:z/4f);
                p.fma(weight,v.get(box+i));
            }
            surface.add(p);
        }
        int oldHits=0,newHits=0;
        var rest=BackLogic.attached(false,1.5f,1.25f,.14f);
        var old=MetalCapePose.local(0,false,1.25f,rest,.14f);
        for(double speed:new double[]{.10,.215,.28}) {
            float lift=0;for(int tick=0;tick<40;tick++)lift=MetalCapeMotion.step(lift,speed,true,40);
            var moved=MetalCapePose.local(0,false,1.25f,MetalCapeMotion.apply(rest,lift,false),.14f);
            for(int frame=0;frame<24;frame++) {
                float angle=(float)(Math.cos(frame*Math.PI/12)*1.4*Math.min(1,speed*4));
                for(var point:surface) {
                    var a=old.transformPosition(new Vector3f(point));var b=moved.transformPosition(new Vector3f(point));
                    if(inLeg(a,angle,-.125f)||inLeg(a,-angle,.125f))oldHits++;
                    if(inLeg(b,angle,-.125f)||inLeg(b,-angle,.125f))newHits++;
                }
            }
        }
        check(oldHits>0,"Fixture must reproduce rigid-cape intersections with moving armored legs");
        check(newHits==0,"Lifted cape intersects leg sample: "+newHits);
        // Neck position and back offset are unchanged by this motion layer.
        for(boolean crouch:new boolean[]{false,true}) {
            var base=BackLogic.attached(crouch,1.5f,1.25f,.14f);
            var lifted=MetalCapeMotion.apply(base,20,crouch);
            check(lifted.neckHeight()==base.neckHeight() && lifted.backOffset()==base.backOffset(),"Preserve attachment root");
            check(lifted.swing()>base.swing(),"Lift away from legs in each posture");
        }
        System.out.println("MetalCapeMotionTest: "+checks+" checks passed; sampled "+surface.size()+" surface points over 72 stride frames; old intersections="+oldHits+", lifted intersections="+newHits);
    }
}
