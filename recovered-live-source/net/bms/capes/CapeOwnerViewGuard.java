/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;
import org.bukkit.entity.Player;

public final class CapeOwnerViewGuard {
    private static final Map<Player, Boolean> hidden = new WeakHashMap<Player, Boolean>();
    private static Field specField;
    private static Field capeField;

    public static boolean nextHidden(boolean bl, float f) {
        return bl ? f > 25.0f : f >= 35.0f;
    }

    public static boolean allow(boolean bl, Player player, Object object, Player player2) {
        if (!bl || player != player2) {
            return bl;
        }
        try {
            Object object2;
            if (specField == null) {
                specField = object.getClass().getDeclaredField("spec");
                specField.setAccessible(true);
                capeField = specField.getType().getDeclaredField("cape");
                capeField.setAccessible(true);
            }
            if (!"bms_metals:dark_lord_cape_2".equals(capeField.get(object2 = specField.get(object)))) {
                return bl;
            }
            boolean bl2 = CapeOwnerViewGuard.nextHidden(hidden.getOrDefault(player, false), player.getLocation().getPitch());
            hidden.put(player, bl2);
            return !bl2;
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            throw new IllegalStateException("Cape owner-view guard cannot read active cape", reflectiveOperationException);
        }
    }

    public static void main(String[] stringArray) {
        if (CapeOwnerViewGuard.nextHidden(false, 0.0f) || CapeOwnerViewGuard.nextHidden(false, 34.9f) || !CapeOwnerViewGuard.nextHidden(false, 35.0f) || !CapeOwnerViewGuard.nextHidden(false, 89.0f) || !CapeOwnerViewGuard.nextHidden(true, 30.0f) || CapeOwnerViewGuard.nextHidden(true, 25.0f) || CapeOwnerViewGuard.nextHidden(true, -90.0f)) {
            throw new AssertionError((Object)"Pitch policy");
        }
        if (CapeOwnerViewGuard.allow(false, null, null, null)) {
            throw new AssertionError((Object)"Visibility policy");
        }
        System.out.println("Cape guard: threshold, hysteresis and base-visibility checks passed");
    }
}

