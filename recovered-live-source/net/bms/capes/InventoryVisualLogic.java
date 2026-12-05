/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.bms.capes.WardrobeLogic;

public final class InventoryVisualLogic {
    private InventoryVisualLogic() {
    }

    public static String part(String string) {
        if ("ELYTRA".equals(string)) {
            return "elytra";
        }
        String string2 = WardrobeLogic.heldKind(string);
        if (string2 != null || string == null) {
            return string2;
        }
        String[] stringArray = string.split("_", 2);
        if (stringArray.length != 2 || !Set.of("LEATHER", "CHAINMAIL", "COPPER", "IRON", "GOLDEN", "DIAMOND", "NETHERITE", "TURTLE").contains(stringArray[0])) {
            return null;
        }
        return switch (stringArray[1]) {
            case "HELMET" -> "helmet";
            case "CHESTPLATE" -> "chestplate";
            case "LEGGINGS" -> "leggings";
            case "BOOTS" -> "boots";
            default -> null;
        };
    }

    public static final class Ledger {
        private final int limit;
        private final LinkedHashMap<Fingerprint, Mapping> values = new LinkedHashMap(16, 0.75f, true);

        public Ledger(int n) {
            if (n < 1) {
                throw new IllegalArgumentException();
            }
            this.limit = n;
        }

        public synchronized void remember(Fingerprint fingerprint, Fingerprint fingerprint2, ModelPatch modelPatch) {
            Mapping mapping = this.values.get(fingerprint);
            Mapping mapping2 = mapping != null && (mapping.original == null || !mapping.original.equals(fingerprint2)) ? new Mapping(null, null) : new Mapping(fingerprint2, modelPatch);
            this.values.put(fingerprint, mapping2);
            while (this.values.size() > this.limit) {
                this.values.remove(this.values.keySet().iterator().next());
            }
        }

        public synchronized Mapping find(Fingerprint fingerprint) {
            Mapping mapping = this.values.get(fingerprint);
            return mapping == null || mapping.original == null || mapping.original.equals(fingerprint) ? null : mapping;
        }

        public synchronized int size() {
            return this.values.size();
        }
    }

    public record Mapping(Fingerprint original, ModelPatch model) {
    }

    public record ModelPatch(boolean patched, String value) {
    }

    public record Fingerprint(String item, Map<String, Integer> added, Set<String> removed) {
        public Fingerprint {
            map = Map.copyOf(map);
            set = Set.copyOf(set);
        }
    }
}

