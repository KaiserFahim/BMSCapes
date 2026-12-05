/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BackTransport {
    private final Map<Integer, Entry> displays = new ConcurrentHashMap<Integer, Entry>();

    public void register(int n, int n3) {
        if (n == n3) {
            throw new IllegalArgumentException("A wearer cannot be its own back display");
        }
        this.displays.compute(n, (n2, entry) -> entry != null && entry.wearer == n3 ? entry : new Entry(n3));
    }

    public void viewers(int n, Set<UUID> set) {
        Entry entry = this.displays.get(n);
        if (entry == null) {
            return;
        }
        Set<UUID> set2 = Set.copyOf(set);
        if (!entry.viewers.equals(set2)) {
            entry.viewers = set2;
            entry.stages.keySet().removeIf(uUID -> !set2.contains(uUID));
        }
    }

    public Integer wearer(int n) {
        Entry entry = this.displays.get(n);
        return entry == null ? null : Integer.valueOf(entry.wearer);
    }

    public boolean spawned(UUID uUID, int n) {
        Entry entry = this.displays.get(n);
        if (entry == null || uUID == null) {
            return false;
        }
        entry.stages.put(uUID, Stage.SPAWNED);
        return true;
    }

    public boolean ready(UUID uUID, int n) {
        Entry entry = this.displays.get(n);
        return entry != null && uUID != null && entry.viewers.contains(uUID) && entry.stages.containsKey(uUID);
    }

    public boolean mountSent(UUID uUID2, int n) {
        Entry entry = this.displays.get(n);
        if (entry == null || uUID2 == null || !entry.viewers.contains(uUID2)) {
            return false;
        }
        return entry.stages.computeIfPresent(uUID2, (uUID, stage) -> Stage.MOUNTED) == Stage.MOUNTED;
    }

    public boolean suppress(UUID uUID, int n) {
        Entry entry = this.displays.get(n);
        return entry != null && uUID != null && entry.viewers.contains(uUID) && entry.stages.get(uUID) == Stage.MOUNTED;
    }

    public void destroyed(UUID uUID, int n) {
        Entry entry = this.displays.get(n);
        if (entry != null && uUID != null) {
            entry.stages.remove(uUID);
        }
    }

    public void remove(int n) {
        this.displays.remove(n);
    }

    public void quit(UUID uUID) {
        for (Entry entry : this.displays.values()) {
            entry.stages.remove(uUID);
        }
    }

    public Counts counts(int n) {
        Entry entry = this.displays.get(n);
        if (entry == null) {
            return new Counts(0, 0, 0);
        }
        int n2 = 0;
        int n3 = 0;
        for (UUID uUID : entry.viewers) {
            Stage stage = entry.stages.get(uUID);
            if (stage != null) {
                ++n2;
            }
            if (stage != Stage.MOUNTED) continue;
            ++n3;
        }
        return new Counts(entry.viewers.size(), n2, n3);
    }

    public int size() {
        return this.displays.size();
    }

    public void clear() {
        this.displays.clear();
    }

    private static final class Entry {
        final int wearer;
        volatile Set<UUID> viewers = Set.of();
        final Map<UUID, Stage> stages = new ConcurrentHashMap<UUID, Stage>();

        Entry(int n) {
            this.wearer = n;
        }
    }

    private static enum Stage {
        SPAWNED,
        MOUNTED;

    }

    public record Counts(int wanted, int spawned, int mounted) {
    }
}

