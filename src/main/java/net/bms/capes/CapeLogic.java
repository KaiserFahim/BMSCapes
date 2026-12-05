package net.bms.capes;

/** Pure decisions and motion math, independently testable without a server. */
public final class CapeLogic {
    private CapeLogic() {}

    public record Status(boolean online, boolean dead, boolean invisible, boolean spectator,
                         boolean sleeping, boolean swimming, boolean gliding,
                         boolean riptiding, boolean riding) {}

    public record Motion(float swing, float side, float neckHeight, float backOffset) {}

    public static boolean eligible(Status s) {
        return s.online && !s.dead && !s.invisible && !s.spectator && !s.sleeping
                && !s.swimming && !s.gliding && !s.riptiding && !s.riding;
    }

    public static boolean visible(boolean sameWorld, boolean canSeeOwner,
                                  boolean ownerViewer, boolean showToOwner,
                                  double distanceSquared, double range) {
        return sameWorld && canSeeOwner && (!ownerViewer || showToOwner)
                && Double.isFinite(distanceSquared) && distanceSquared <= range * range;
    }

    public static float wrappedDelta(float current, float previous) {
        float value = (current - previous) % 360f;
        if (value >= 180f) value -= 360f;
        if (value < -180f) value += 360f;
        return value;
    }

    public static Motion motion(double speed, float turn, long tick, boolean crouching,
                                boolean animate, float standingHeight, float crouchingHeight,
                                float backOffset, float maxSwing) {
        double finiteSpeed = Double.isFinite(speed) ? Math.max(0, Math.min(.6, speed)) : 0;
        float swing = animate ? (float) (finiteSpeed * 55 + .8 * Math.sin(tick * .09)) : 0;
        if (crouching) swing += 14;
        swing = Math.max(0, Math.min(maxSwing, swing));
        float side = animate ? Math.max(-4, Math.min(4, turn * .08f)) : 0;
        return new Motion(swing, side, crouching ? crouchingHeight : standingHeight,
                backOffset + (crouching ? .04f : 0));
    }

    public static double bounded(double value, double fallback, double minimum, double maximum) {
        return Double.isFinite(value) ? Math.max(minimum, Math.min(maximum, value)) : fallback;
    }
}
