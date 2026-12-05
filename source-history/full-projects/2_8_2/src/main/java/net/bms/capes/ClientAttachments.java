package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** One client passenger list per wearer, containing independent body/back art. */
public final class ClientAttachments extends PacketListenerAbstract implements AutoCloseable {
    private record Mount(UUID owner,int display,List<Integer> real,Set<UUID> viewers) {}
    private record ViewerRoot(UUID viewer,int root) {}
    private final Map<Integer,Map<Integer,Mount>> roots=new ConcurrentHashMap<>();
    private final Map<ViewerRoot,List<Integer>> originals=new ConcurrentHashMap<>();
    private final Map<Integer,Integer> retries=new HashMap<>();
    private final Set<Integer> dirty=ConcurrentHashMap.newKeySet();
    private final BackTransport transport=new BackTransport();
    private final AtomicLong suppressed=new AtomicLong();
    private volatile boolean open=true;
    public ClientAttachments(){super(PacketListenerPriority.HIGHEST);PacketEvents.getAPI().getEventManager().registerListener(this);}
    public void prepare(Player owner,int display) {
        transport.register(display,owner.getEntityId());
        roots.computeIfAbsent(owner.getEntityId(),k->new ConcurrentHashMap<>()).put(display,
                new Mount(owner.getUniqueId(),display,owner.getPassengers().stream().map(e->e.getEntityId()).toList(),Set.of()));
    }
    private List<Integer> ready(Map<Integer,Mount> group,UUID viewer) {
        return group.values().stream().filter(m->m.viewers.contains(viewer) && transport.ready(viewer,m.display)).map(Mount::display).toList();
    }
    private List<Integer> merged(int root,UUID viewer,List<Integer> baseline,Map<Integer,Mount> group) {
        return AttachmentPassengers.merge(baseline,group.keySet(),ready(group,viewer));
    }
    private void mount(Player viewer,int root,List<Integer> baseline,Map<Integer,Mount> group) {
        var passengers=merged(root,viewer.getUniqueId(),baseline,group);
        PacketEvents.getAPI().getPlayerManager().sendPacketSilently(viewer,new WrapperPlayServerSetPassengers(root,passengers.stream().mapToInt(Integer::intValue).toArray()));
        for(int id:ready(group,viewer.getUniqueId()))transport.mountSent(viewer.getUniqueId(),id);
    }
    public void update(Player owner,int display,Set<UUID> viewers) {
        var group=roots.computeIfAbsent(owner.getEntityId(),k->new ConcurrentHashMap<>());
        var real=owner.getPassengers().stream().map(e->e.getEntityId()).toList();
        var next=new Mount(owner.getUniqueId(),display,real,Set.copyOf(viewers));
        transport.register(display,owner.getEntityId());transport.viewers(display,next.viewers);
        Mount previous=group.put(display,next);
        boolean changed=!next.equals(previous),retry=retries.remove(owner.getEntityId())!=null,newSpawn=dirty.remove(owner.getEntityId());
        boolean pending=group.values().stream().anyMatch(m->m.viewers.stream().anyMatch(v->transport.ready(v,m.display) && !transport.suppress(v,m.display)));
        if(!changed && !retry && !newSpawn && !pending)return;
        if(changed || newSpawn || pending)retries.put(owner.getEntityId(),1);
        var targets=new HashSet<UUID>();group.values().forEach(m->targets.addAll(m.viewers));
        if(previous!=null)targets.addAll(previous.viewers);
        for(UUID id:targets) {
            Player viewer=Bukkit.getPlayer(id);
            if(viewer!=null && viewer.isOnline() && viewer.getWorld()==owner.getWorld() && viewer.canSee(owner))
                mount(viewer,owner.getEntityId(),originals.getOrDefault(new ViewerRoot(id,owner.getEntityId()),real),group);
        }
    }
    @Override public void onPacketSend(PacketSendEvent event) {
        if(!open || transport.size()==0 || event.isCancelled() || event.getUser()==null)return;
        UUID viewer=event.getUser().getUUID();if(viewer==null)return;
        var type=event.getPacketType();
        if(type==PacketType.Play.Server.SPAWN_ENTITY) {
            int id=new WrapperPlayServerSpawnEntity(event).getEntityId();Integer root=transport.wearer(id);
            if(root!=null && transport.spawned(viewer,id))dirty.add(root);return;
        }
        if(type==PacketType.Play.Server.DESTROY_ENTITIES) {
            for(int id:new WrapperPlayServerDestroyEntities(event).getEntityIds())transport.destroyed(viewer,id);return;
        }
        int moved=-1;
        if(type==PacketType.Play.Server.ENTITY_TELEPORT)moved=new WrapperPlayServerEntityTeleport(event).getEntityId();
        else if(type==PacketType.Play.Server.ENTITY_POSITION_SYNC)moved=new WrapperPlayServerEntityPositionSync(event).getId();
        else if(type==PacketType.Play.Server.ENTITY_RELATIVE_MOVE)moved=new WrapperPlayServerEntityRelativeMove(event).getEntityId();
        else if(type==PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION)moved=new WrapperPlayServerEntityRelativeMoveAndRotation(event).getEntityId();
        else if(type==PacketType.Play.Server.ENTITY_ROTATION)moved=new WrapperPlayServerEntityRotation(event).getEntityId();
        else if(type==PacketType.Play.Server.ENTITY_HEAD_LOOK)moved=new WrapperPlayServerEntityHeadLook(event).getEntityId();
        else if(type==PacketType.Play.Server.ENTITY_VELOCITY)moved=new WrapperPlayServerEntityVelocity(event).getEntityId();
        if(moved!=-1 && transport.suppress(viewer,moved)){event.setCancelled(true);suppressed.incrementAndGet();return;}
        if(type!=PacketType.Play.Server.SET_PASSENGERS)return;
        var packet=new WrapperPlayServerSetPassengers(event);var group=roots.get(packet.getEntityId());
        if(group==null)return;
        var baseline=Arrays.stream(packet.getPassengers()).boxed().filter(id->!group.containsKey(id)).toList();
        originals.put(new ViewerRoot(viewer,packet.getEntityId()),baseline);
        var passengers=merged(packet.getEntityId(),viewer,baseline,group);
        if(passengers.equals(Arrays.stream(packet.getPassengers()).boxed().toList()))return;
        packet.setPassengers(passengers.stream().mapToInt(Integer::intValue).toArray());event.markForReEncode(true);
        for(int id:ready(group,viewer))transport.mountSent(viewer,id);
    }
    public void detachDisplay(UUID owner,int display) {
        for(var entry:new ArrayList<>(roots.entrySet())) {
            var group=entry.getValue();Mount old=group.get(display);
            if(old==null || !old.owner.equals(owner))continue;
            group.remove(display);transport.remove(display);dirty.add(entry.getKey());
            Player wearer=Bukkit.getPlayer(owner);
            var targets=new HashSet<>(old.viewers);group.values().forEach(m->targets.addAll(m.viewers));
            for(UUID id:targets) {
                Player viewer=Bukkit.getPlayer(id);var key=new ViewerRoot(id,entry.getKey());
                var baseline=originals.get(key);
                if(wearer!=null && viewer!=null && viewer.isOnline() && viewer.getWorld()==wearer.getWorld() && viewer.canSee(wearer))
                    mount(viewer,entry.getKey(),baseline==null?wearer.getPassengers().stream().map(e->e.getEntityId()).toList():baseline,group);
                if(group.isEmpty())originals.remove(key);
            }
            if(group.isEmpty()){roots.remove(entry.getKey());dirty.remove(entry.getKey());retries.remove(entry.getKey());originals.keySet().removeIf(k->k.root==entry.getKey());}
        }
    }
    public void detach(UUID owner) {
        for(var group:new ArrayList<>(roots.values()))for(var mount:new ArrayList<>(group.values()))if(mount.owner.equals(owner))detachDisplay(owner,mount.display);
    }
    public String status(Player owner,int display) {
        var c=transport.counts(display);UUID id=owner.getUniqueId();
        return "client passengers "+c.mounted()+"/"+c.wanted()+"; owner spawn="+transport.ready(id,display)+", mount="+transport.suppress(id,display)+"; filtered movement packets="+suppressed.get();
    }
    public void quit(Player p){detach(p.getUniqueId());transport.quit(p.getUniqueId());originals.keySet().removeIf(k->k.viewer.equals(p.getUniqueId()));}
    @Override public void close(){open=false;PacketEvents.getAPI().getEventManager().unregisterListener(this);for(var group:new ArrayList<>(roots.values()))for(var mount:new ArrayList<>(group.values()))detach(mount.owner);roots.clear();originals.clear();transport.clear();dirty.clear();retries.clear();}
}
