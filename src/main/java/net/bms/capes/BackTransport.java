package net.bms.capes;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Per-viewer lifecycle for client-mounted displays. No Bukkit/world access. */
public final class BackTransport {
    private enum Stage {SPAWNED,MOUNTED}
    private static final class Entry {
        final int wearer;
        volatile Set<UUID> viewers=Set.of();
        final Map<UUID,Stage> stages=new ConcurrentHashMap<>();
        Entry(int wearer){this.wearer=wearer;}
    }
    public record Counts(int wanted,int spawned,int mounted) {}
    private final Map<Integer,Entry> displays=new ConcurrentHashMap<>();
    public void register(int display,int wearer) {
        if(display==wearer)throw new IllegalArgumentException("A wearer cannot be its own back display");
        displays.compute(display,(id,old)->old!=null && old.wearer==wearer?old:new Entry(wearer));
    }
    public void viewers(int display,Set<UUID> viewers) {
        Entry entry=displays.get(display);if(entry==null)return;
        Set<UUID> next=Set.copyOf(viewers);
        if(!entry.viewers.equals(next)) {
            entry.viewers=next;entry.stages.keySet().removeIf(id->!next.contains(id));
        }
    }
    public Integer wearer(int display) {Entry entry=displays.get(display);return entry==null?null:entry.wearer;}
    public boolean spawned(UUID viewer,int display) {
        Entry entry=displays.get(display);if(entry==null || viewer==null)return false;
        entry.stages.put(viewer,Stage.SPAWNED);return true;
    }
    public boolean ready(UUID viewer,int display) {
        Entry entry=displays.get(display);
        return entry!=null && viewer!=null && entry.viewers.contains(viewer) && entry.stages.containsKey(viewer);
    }
    public boolean mountSent(UUID viewer,int display) {
        Entry entry=displays.get(display);if(entry==null || viewer==null || !entry.viewers.contains(viewer))return false;
        return entry.stages.computeIfPresent(viewer,(id,stage)->Stage.MOUNTED)==Stage.MOUNTED;
    }
    public boolean suppress(UUID viewer,int display) {
        Entry entry=displays.get(display);
        return entry!=null && viewer!=null && entry.viewers.contains(viewer) && entry.stages.get(viewer)==Stage.MOUNTED;
    }
    public void destroyed(UUID viewer,int display) {Entry entry=displays.get(display);if(entry!=null && viewer!=null)entry.stages.remove(viewer);}
    public void remove(int display){displays.remove(display);}
    public void quit(UUID viewer){for(Entry entry:displays.values())entry.stages.remove(viewer);}
    public Counts counts(int display) {
        Entry entry=displays.get(display);if(entry==null)return new Counts(0,0,0);
        int spawned=0,mounted=0;
        for(UUID viewer:entry.viewers) {
            Stage stage=entry.stages.get(viewer);
            if(stage!=null)spawned++;
            if(stage==Stage.MOUNTED)mounted++;
        }
        return new Counts(entry.viewers.size(),spawned,mounted);
    }
    public int size(){return displays.size();}
    public void clear(){displays.clear();}
}
