package net.bms.capes;

import java.util.*;
import java.util.function.Predicate;

/** Permission and selection policy, independent of Bukkit/server state. */
public final class WardrobeLogic {
    private WardrobeLogic() {}
    public static final List<String> PARTS = List.of("helmet", "chestplate", "leggings", "boots", "wings");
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
