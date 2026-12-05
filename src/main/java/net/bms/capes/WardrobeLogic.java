package net.bms.capes;

import java.util.*;
import java.util.function.Predicate;

/** Permission and selection policy, independent of Bukkit/server state. */
public final class WardrobeLogic {
    private WardrobeLogic() {}
    public static final List<String> PARTS = List.of("helmet", "chestplate", "leggings", "boots", "wings", "elytra",
            "sword", "spear", "axe", "pickaxe", "shovel", "hoe", "bow", "crossbow", "shield", "fishingrod", "mace");
    public static String heldKind(String material) {
        if(material==null)return null;
        return switch(material) {
            case "MACE" -> "mace";case "BOW" -> "bow";case "CROSSBOW" -> "crossbow";case "SHIELD" -> "shield";case "FISHING_ROD" -> "fishingrod";
            default -> {
                String[] bits=material.split("_",2);
                if(bits.length!=2 || !Set.of("WOODEN","STONE","COPPER","IRON","GOLDEN","DIAMOND","NETHERITE").contains(bits[0]))yield null;
                String kind=bits[1].toLowerCase(java.util.Locale.ROOT);
                yield Set.of("sword","spear","axe","pickaxe","shovel","hoe").contains(kind)?kind:null;
            }
        };
    }
    public static boolean compatibleHeld(String realMaterial,String templateMaterial,String part) {
        return part!=null && part.equals(heldKind(realMaterial)) && part.equals(heldKind(templateMaterial));
    }
    public static boolean backChoice(boolean current,String action) {
        return switch(action.toLowerCase(Locale.ROOT)) {case "on"->true;case "off"->false;case "toggle"->!current;default->throw new IllegalArgumentException("Expected on/off/toggle");};
    }
    public static String permission(String set, String part) {
        if (!validId(set) || !PARTS.contains(part)) throw new IllegalArgumentException("Invalid set/part");
        return "bms.cosmetics." + set + "." + part;
    }
    public static boolean validId(String value) {
        return value != null && value.matches("[a-z0-9_]{1,48}");
    }
    public static boolean canWear(String set, String part, Predicate<String> permission) {
        return permission.test(permission(set, part));
    }
    public static Map<String,String> sanitize(Map<String,String> saved, Set<String> sets) {
        Map<String,String> result = new LinkedHashMap<>();
        for (String part : PARTS) {
            String set = saved.get(part);
            if (set != null && sets.contains(set)) result.put(part, set);
        }
        return result;
    }
    public static Map<String,String> allowed(Map<String,String> selected, Set<String> sets, Predicate<String> permissions) {
        Map<String,String> result = new LinkedHashMap<>();
        for (var entry : sanitize(selected, sets).entrySet())
            if (canWear(entry.getValue(), entry.getKey(), permissions)) result.put(entry.getKey(), entry.getValue());
        return result;
    }
    public static int page(int page, int entries, int pageSize) {
        return Math.max(0, Math.min(page, Math.max(0, (entries-1)/pageSize)));
    }
}
