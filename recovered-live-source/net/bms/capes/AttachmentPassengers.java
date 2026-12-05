/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class AttachmentPassengers {
    private AttachmentPassengers() {
    }

    static List<Integer> merge(List<Integer> list, Set<Integer> set, Collection<Integer> collection) {
        LinkedHashSet<Integer> linkedHashSet = new LinkedHashSet<Integer>();
        for (int n : list) {
            if (set.contains(n)) continue;
            linkedHashSet.add(n);
        }
        collection.stream().sorted().forEach(linkedHashSet::add);
        return List.copyOf(linkedHashSet);
    }
}

