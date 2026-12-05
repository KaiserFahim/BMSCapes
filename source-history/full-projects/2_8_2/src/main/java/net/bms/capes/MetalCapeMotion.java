package net.bms.capes;

/** Smoothed backward lift for the lower progression cape, independent of wings. */
final class MetalCapeMotion {
    private MetalCapeMotion() {}
    static float step(float previous,double blocksPerTick,boolean enabled,float maximum) {
        float limit=(float)CapeLogic.bounded(maximum,40,0,40);
        float before=(float)CapeLogic.bounded(previous,0,0,limit);
        double speed=Double.isFinite(blocksPerTick)?Math.max(0,Math.min(.6,blocksPerTick)):0;
        float target=enabled?(float)Math.min(limit,speed/.28*36):0;
        // Similar easing to the client's leg swing envelope: avoid snapping the
        // cape down while the feet are still finishing a stride after stopping.
        float result=before+(target-before)*.35f;
        return Math.abs(result-target)<.025f?target:result;
    }
    static CapeLogic.Motion apply(CapeLogic.Motion base,float lift,boolean crouch) {
        float bodyPitch=crouch?(float)Math.toDegrees(.5):0;
        return new CapeLogic.Motion(Math.max(base.swing(),bodyPitch+lift),base.side(),base.neckHeight(),base.backOffset());
    }
}
