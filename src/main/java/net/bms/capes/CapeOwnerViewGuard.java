package net.bms.capes;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import org.bukkit.entity.Player;

/** Owner-only camera clearance. Does not alter the cape seen by other players. */
public final class CapeOwnerViewGuard {
    private static final Map<Player, Boolean> hidden = new WeakHashMap<>();
    private static Field specField, capeField;
    public static boolean nextHidden(boolean previous, float pitch) {
        return previous ? pitch > 25f : pitch >= 35f;
    }
    public static boolean allow(boolean visible, Player owner, Object active, Player viewer) {
        if (!visible || owner != viewer) return visible;
        try {
            if (specField == null) {
                specField = active.getClass().getDeclaredField("spec");
                specField.setAccessible(true);
                capeField = specField.getType().getDeclaredField("cape");
                capeField.setAccessible(true);
            }
            Object spec = specField.get(active);
            if (!"bms_metals:dark_lord_cape_2".equals(capeField.get(spec))) return visible;
            boolean hide = nextHidden(hidden.getOrDefault(owner, false), owner.getLocation().getPitch());
            hidden.put(owner, hide);
            return !hide;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cape owner-view guard cannot read active cape", e);
        }
    }
    public static void main(String[] args) {
        if (nextHidden(false, 0) || nextHidden(false, 34.9f) || !nextHidden(false, 35)
            || !nextHidden(false, 89) || !nextHidden(true, 30) || nextHidden(true, 25)
            || nextHidden(true, -90)) throw new AssertionError("Pitch policy");
        if (allow(false,null,null,null))
            throw new AssertionError("Visibility policy");
        System.out.println("Cape guard: threshold, hysteresis and base-visibility checks passed");
    }
}
