/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

public final class WardrobeLogic {
    public static final List<String> PARTS = List.of("helmet", "chestplate", "leggings", "boots", "wings", "elytra", "sword", "spear", "axe", "pickaxe", "shovel", "hoe", "bow", "crossbow", "shield", "fishingrod", "mace");

    private WardrobeLogic() {
    }

    public static String heldKind(String string) {
        if (string == null) {
            return null;
        }
        return switch (string) {
            case "MACE" -> "mace";
            case "BOW" -> "bow";
            case "CROSSBOW" -> "crossbow";
            case "SHIELD" -> "shield";
            case "FISHING_ROD" -> "fishingrod";
            default -> {
                String[] var3_3 = string.split("_", 2);
                if (var3_3.length != 2 || !Set.of("WOODEN", "STONE", "COPPER", "IRON", "GOLDEN", "DIAMOND", "NETHERITE").contains(var3_3[0])) {
                    yield null;
                }
                String var4_4 = var3_3[1].toLowerCase(Locale.ROOT);
                if (Set.of("sword", "spear", "axe", "pickaxe", "shovel", "hoe").contains(var4_4)) {
                    yield var4_4;
                }
                yield null;
            }
        };
    }

    public static boolean compatibleHeld(String string, String string2, String string3) {
        return string3 != null && string3.equals(WardrobeLogic.heldKind(string)) && string3.equals(WardrobeLogic.heldKind(string2));
    }

    public static boolean backChoice(boolean bl, String string) {
        return switch (string.toLowerCase(Locale.ROOT)) {
            case "on" -> true;
            case "off" -> false;
            case "toggle" -> {
                if (!bl) {
                    yield true;
                }
                yield false;
            }
            default -> throw new IllegalArgumentException("Expected on/off/toggle");
        };
    }

    public static String permission(String string, String string2) {
        if (!WardrobeLogic.validId(string) || !PARTS.contains(string2)) {
            throw new IllegalArgumentException("Invalid set/part");
        }
        return "bms.cosmetics." + string + "." + string2;
    }

    public static boolean validId(String string) {
        return string != null && string.matches("[a-z0-9_]{1,48}");
    }

    public static boolean canWear(String string, String string2, Predicate<String> predicate) {
        return predicate.test(WardrobeLogic.permission(string, string2));
    }

    public static Map<String, String> sanitize(Map<String, String> map, Set<String> set) {
        LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<String, String>();
        for (String string : PARTS) {
            String string2 = map.get(string);
            if (string2 == null || !set.contains(string2)) continue;
            linkedHashMap.put(string, string2);
        }
        return linkedHashMap;
    }

    public static Map<String, String> allowed(Map<String, String> map, Set<String> set, Predicate<String> predicate) {
        LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> entry : WardrobeLogic.sanitize(map, set).entrySet()) {
            if (!WardrobeLogic.canWear(entry.getValue(), entry.getKey(), predicate)) continue;
            linkedHashMap.put(entry.getKey(), entry.getValue());
        }
        return linkedHashMap;
    }

    public static int page(int n, int n2, int n3) {
        return Math.max(0, Math.min(n, Math.max(0, (n2 - 1) / n3)));
    }
}

