/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRelativeMoveAndRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.bms.capes.AttachmentPassengers;
import net.bms.capes.BackTransport;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

public final class ClientAttachments
extends PacketListenerAbstract
implements AutoCloseable {
    private final Map<Integer, Map<Integer, Mount>> roots = new ConcurrentHashMap<Integer, Map<Integer, Mount>>();
    private final Map<ViewerRoot, List<Integer>> originals = new ConcurrentHashMap<ViewerRoot, List<Integer>>();
    private final Map<Integer, Integer> retries = new HashMap<Integer, Integer>();
    private final Set<Integer> dirty = ConcurrentHashMap.newKeySet();
    private final BackTransport transport = new BackTransport();
    private final AtomicLong suppressed = new AtomicLong();
    private volatile boolean open = true;

    public ClientAttachments() {
        super(PacketListenerPriority.HIGHEST);
        PacketEvents.getAPI().getEventManager().registerListener((PacketListenerCommon)this);
    }

    public void prepare(Player player, int n2) {
        this.transport.register(n2, player.getEntityId());
        this.roots.computeIfAbsent(player.getEntityId(), n -> new ConcurrentHashMap()).put(n2, new Mount(player.getUniqueId(), n2, player.getPassengers().stream().map(entity -> entity.getEntityId()).toList(), Set.of()));
    }

    private List<Integer> ready(Map<Integer, Mount> map, UUID uUID) {
        return map.values().stream().filter(mount -> mount.viewers.contains(uUID) && this.transport.ready(uUID, mount.display)).map(Mount::display).toList();
    }

    private List<Integer> merged(int n, UUID uUID, List<Integer> list, Map<Integer, Mount> map) {
        return AttachmentPassengers.merge(list, map.keySet(), this.ready(map, uUID));
    }

    private void mount(Player player, int n, List<Integer> list, Map<Integer, Mount> map) {
        List<Integer> list2 = this.merged(n, player.getUniqueId(), list, map);
        PacketEvents.getAPI().getPlayerManager().sendPacketSilently((Object)player, (PacketWrapper)new WrapperPlayServerSetPassengers(n, list2.stream().mapToInt(Integer::intValue).toArray()));
        for (int n2 : this.ready(map, player.getUniqueId())) {
            this.transport.mountSent(player.getUniqueId(), n2);
        }
    }

    public void update(Player player, int n2, Set<UUID> set) {
        Map map = this.roots.computeIfAbsent(player.getEntityId(), n -> new ConcurrentHashMap());
        List<Integer> list = player.getPassengers().stream().map(entity -> entity.getEntityId()).toList();
        Mount mount2 = new Mount(player.getUniqueId(), n2, list, Set.copyOf(set));
        this.transport.register(n2, player.getEntityId());
        this.transport.viewers(n2, mount2.viewers);
        Mount mount3 = map.put(n2, mount2);
        boolean bl = !mount2.equals(mount3);
        boolean bl2 = this.retries.remove(player.getEntityId()) != null;
        boolean bl3 = this.dirty.remove(player.getEntityId());
        boolean bl4 = map.values().stream().anyMatch(mount -> mount.viewers.stream().anyMatch(uUID -> this.transport.ready((UUID)uUID, mount.display) && !this.transport.suppress((UUID)uUID, mount.display)));
        if (!(bl || bl2 || bl3 || bl4)) {
            return;
        }
        if (bl || bl3 || bl4) {
            this.retries.put(player.getEntityId(), 1);
        }
        HashSet<UUID> hashSet = new HashSet<UUID>();
        map.values().forEach(mount -> hashSet.addAll(mount.viewers));
        if (mount3 != null) {
            hashSet.addAll(mount3.viewers);
        }
        for (UUID uUID : hashSet) {
            Player player2 = Bukkit.getPlayer((UUID)uUID);
            if (player2 == null || !player2.isOnline() || player2.getWorld() != player.getWorld() || !player2.canSee(player)) continue;
            this.mount(player2, player.getEntityId(), this.originals.getOrDefault(new ViewerRoot(uUID, player.getEntityId()), list), map);
        }
    }

    public void onPacketSend(PacketSendEvent packetSendEvent) {
        if (!this.open || this.transport.size() == 0 || packetSendEvent.isCancelled() || packetSendEvent.getUser() == null) {
            return;
        }
        UUID uUID = packetSendEvent.getUser().getUUID();
        if (uUID == null) {
            return;
        }
        PacketTypeCommon packetTypeCommon = packetSendEvent.getPacketType();
        if (packetTypeCommon == PacketType.Play.Server.SPAWN_ENTITY) {
            int n2 = new WrapperPlayServerSpawnEntity(packetSendEvent).getEntityId();
            Integer n3 = this.transport.wearer(n2);
            if (n3 != null && this.transport.spawned(uUID, n2)) {
                this.dirty.add(n3);
            }
            return;
        }
        if (packetTypeCommon == PacketType.Play.Server.DESTROY_ENTITIES) {
            for (int n4 : new WrapperPlayServerDestroyEntities(packetSendEvent).getEntityIds()) {
                this.transport.destroyed(uUID, n4);
            }
            return;
        }
        int n5 = -1;
        if (packetTypeCommon == PacketType.Play.Server.ENTITY_TELEPORT) {
            n5 = new WrapperPlayServerEntityTeleport(packetSendEvent).getEntityId();
        } else if (packetTypeCommon == PacketType.Play.Server.ENTITY_POSITION_SYNC) {
            n5 = new WrapperPlayServerEntityPositionSync(packetSendEvent).getId();
        } else if (packetTypeCommon == PacketType.Play.Server.ENTITY_RELATIVE_MOVE) {
            n5 = new WrapperPlayServerEntityRelativeMove(packetSendEvent).getEntityId();
        } else if (packetTypeCommon == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
            n5 = new WrapperPlayServerEntityRelativeMoveAndRotation(packetSendEvent).getEntityId();
        } else if (packetTypeCommon == PacketType.Play.Server.ENTITY_ROTATION) {
            n5 = new WrapperPlayServerEntityRotation(packetSendEvent).getEntityId();
        } else if (packetTypeCommon == PacketType.Play.Server.ENTITY_HEAD_LOOK) {
            n5 = new WrapperPlayServerEntityHeadLook(packetSendEvent).getEntityId();
        } else if (packetTypeCommon == PacketType.Play.Server.ENTITY_VELOCITY) {
            n5 = new WrapperPlayServerEntityVelocity(packetSendEvent).getEntityId();
        }
        if (n5 != -1 && this.transport.suppress(uUID, n5)) {
            packetSendEvent.setCancelled(true);
            this.suppressed.incrementAndGet();
            return;
        }
        if (packetTypeCommon != PacketType.Play.Server.SET_PASSENGERS) {
            return;
        }
        WrapperPlayServerSetPassengers wrapperPlayServerSetPassengers = new WrapperPlayServerSetPassengers(packetSendEvent);
        Map<Integer, Mount> map = this.roots.get(wrapperPlayServerSetPassengers.getEntityId());
        if (map == null) {
            return;
        }
        List<Integer> list = Arrays.stream(wrapperPlayServerSetPassengers.getPassengers()).boxed().filter(n -> !map.containsKey(n)).toList();
        this.originals.put(new ViewerRoot(uUID, wrapperPlayServerSetPassengers.getEntityId()), list);
        List<Integer> list2 = this.merged(wrapperPlayServerSetPassengers.getEntityId(), uUID, list, map);
        if (list2.equals(Arrays.stream(wrapperPlayServerSetPassengers.getPassengers()).boxed().toList())) {
            return;
        }
        wrapperPlayServerSetPassengers.setPassengers(list2.stream().mapToInt(Integer::intValue).toArray());
        packetSendEvent.markForReEncode(true);
        for (int n6 : this.ready(map, uUID)) {
            this.transport.mountSent(uUID, n6);
        }
    }

    public void detachDisplay(UUID uUID, int n) {
        for (Map.Entry<Integer, Map<Integer, Mount>> entry : new ArrayList<Map.Entry<Integer, Map<Integer, Mount>>>(this.roots.entrySet())) {
            Map<Integer, Mount> map = entry.getValue();
            Mount mount2 = map.get(n);
            if (mount2 == null || !mount2.owner.equals(uUID)) continue;
            map.remove(n);
            this.transport.remove(n);
            this.dirty.add(entry.getKey());
            Player player = Bukkit.getPlayer((UUID)uUID);
            HashSet<UUID> hashSet = new HashSet<UUID>(mount2.viewers);
            map.values().forEach(mount -> hashSet.addAll(mount.viewers));
            for (UUID uUID2 : hashSet) {
                Player player2 = Bukkit.getPlayer((UUID)uUID2);
                ViewerRoot viewerRoot2 = new ViewerRoot(uUID2, entry.getKey());
                List<Integer> list = this.originals.get(viewerRoot2);
                if (player != null && player2 != null && player2.isOnline() && player2.getWorld() == player.getWorld() && player2.canSee(player)) {
                    this.mount(player2, entry.getKey(), list == null ? player.getPassengers().stream().map(entity -> entity.getEntityId()).toList() : list, map);
                }
                if (!map.isEmpty()) continue;
                this.originals.remove(viewerRoot2);
            }
            if (!map.isEmpty()) continue;
            this.roots.remove(entry.getKey());
            this.dirty.remove(entry.getKey());
            this.retries.remove(entry.getKey());
            this.originals.keySet().removeIf(viewerRoot -> viewerRoot.root == (Integer)entry.getKey());
        }
    }

    public void detach(UUID uUID) {
        for (Map<Integer, Mount> map : new ArrayList<Map<Integer, Mount>>(this.roots.values())) {
            for (Mount mount : new ArrayList<Mount>(map.values())) {
                if (!mount.owner.equals(uUID)) continue;
                this.detachDisplay(uUID, mount.display);
            }
        }
    }

    public String status(Player player, int n) {
        BackTransport.Counts counts = this.transport.counts(n);
        UUID uUID = player.getUniqueId();
        return "client passengers " + counts.mounted() + "/" + counts.wanted() + "; owner spawn=" + this.transport.ready(uUID, n) + ", mount=" + this.transport.suppress(uUID, n) + "; filtered movement packets=" + this.suppressed.get();
    }

    public void quit(Player player) {
        this.detach(player.getUniqueId());
        this.transport.quit(player.getUniqueId());
        this.originals.keySet().removeIf(viewerRoot -> viewerRoot.viewer.equals(player.getUniqueId()));
    }

    @Override
    public void close() {
        this.open = false;
        PacketEvents.getAPI().getEventManager().unregisterListener((PacketListenerCommon)this);
        for (Map<Integer, Mount> map : new ArrayList<Map<Integer, Mount>>(this.roots.values())) {
            for (Mount mount : new ArrayList<Mount>(map.values())) {
                this.detach(mount.owner);
            }
        }
        this.roots.clear();
        this.originals.clear();
        this.transport.clear();
        this.dirty.clear();
        this.retries.clear();
    }

    private record Mount(UUID owner, int display, List<Integer> real, Set<UUID> viewers) {
    }

    private record ViewerRoot(UUID viewer, int root) {
    }
}

