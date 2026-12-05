package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.protocol.entity.data.*;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.destroystokyo.paper.ClientOption;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.event.*;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Only masks the native cape bit. No skin/profile replacement or inventory spoof. */
public final class NativeCapeVisibility extends PacketListenerAbstract implements AutoCloseable {
    private record State(UUID owner,int raw,BackLogic.NativeMode mode,boolean custom) {}
    // Main-thread snapshots; outgoing Netty callbacks perform no Bukkit calls.
    private final Map<Integer,State> states=new ConcurrentHashMap<>();
    private final JavaPlugin plugin;
    private final int skinPartsIndex;
    private java.lang.reflect.Method disguised;
    private boolean open=true;
    public NativeCapeVisibility(JavaPlugin plugin) throws ReflectiveOperationException {
        super(PacketListenerPriority.HIGHEST);this.plugin=plugin;
        if(!Bukkit.getMinecraftVersion().equals("26.2"))throw new IllegalStateException("Native cape adapter targets Java 26.2 only");
        // Resolve the real server accessor rather than hardcoding a metadata index.
        Class<?> avatar=Class.forName("net.minecraft.world.entity.Avatar");
        var field=avatar.getDeclaredField("DATA_PLAYER_MODE_CUSTOMISATION");
        if(!field.trySetAccessible())throw new IllegalAccessException("Cannot read skin-parts accessor");
        Object accessor=field.get(null);
        skinPartsIndex=(Integer)accessor.getClass().getMethod("id").invoke(accessor);
        if(skinPartsIndex<0 || skinPartsIndex>=255)throw new IllegalStateException("Invalid skin-parts index");
        PacketEvents.getAPI().getEventManager().registerListener(this);
        installDisguiseGuard();
        plugin.getLogger().info("26.2 native cape visibility ready (skin parts accessor "+skinPartsIndex+").");
    }
    public void update(Player owner,boolean custom,BackLogic.NativeMode mode) {
        if(disguised!=null)try {
            if(Boolean.TRUE.equals(disguised.invoke(null,owner))){states.remove(owner.getEntityId());return;}
        }catch(ReflectiveOperationException problem){states.remove(owner.getEntityId());return;}
        int raw=owner.getClientOption(ClientOption.SKIN_PARTS).getRaw();
        var next=new State(owner.getUniqueId(),raw,mode,custom);
        State previous=states.put(owner.getEntityId(),next);
        if(!next.equals(previous))send(owner,BackLogic.skinParts(raw,mode,custom));
    }
    @SuppressWarnings("unchecked") private void installDisguiseGuard() {
        var other=Bukkit.getPluginManager().getPlugin("LibsDisguises");
        if(other==null)return;
        try {
            ClassLoader loader=other.getClass().getClassLoader();
            disguised=Class.forName("me.libraryaddict.disguise.DisguiseAPI",true,loader).getMethod("isDisguised",Entity.class);
            Class<? extends Event> type=(Class<? extends Event>)Class.forName("me.libraryaddict.disguise.events.DisguiseEvent",true,loader);
            var entity=type.getMethod("getEntity");
            Bukkit.getPluginManager().registerEvent(type,new Listener(){},EventPriority.MONITOR,(listener,event)->{
                if(!open)return;
                try {if(entity.invoke(event) instanceof Player player)states.remove(player.getEntityId());}
                catch(ReflectiveOperationException problem){throw new EventException(problem);}
            },plugin,true);
        }catch(ReflectiveOperationException problem){plugin.getLogger().warning("Could not install LibsDisguises cape guard: "+problem.getClass().getSimpleName());}
    }
    @Override public void onPacketSend(PacketSendEvent event) {
        if(!open || event.getPacketType()!=PacketType.Play.Server.ENTITY_METADATA)return;
        var packet=new WrapperPlayServerEntityMetadata(event);
        State state=states.get(packet.getEntityId());
        if(state==null)return;
        List<EntityData<?>> values=new ArrayList<>(packet.getEntityMetadata());
        boolean found=false,changed=false;
        for(int i=0;i<values.size();i++) {
            var entry=values.get(i);
            if(entry.getIndex()!=skinPartsIndex || entry.getType()!=EntityDataTypes.BYTE || !(entry.getValue() instanceof Byte raw))continue;
            found=true;byte target=BackLogic.skinParts(raw,state.mode,state.custom);
            if(target!=raw){values.set(i,new EntityData<>(skinPartsIndex,EntityDataTypes.BYTE,target));changed=true;}
            break;
        }
        // Newly tracked players may omit default-valued skin metadata.
        if(!found && BackLogic.skinParts(state.raw,state.mode,state.custom)!=(byte)state.raw) {
            values.add(new EntityData<>(skinPartsIndex,EntityDataTypes.BYTE,BackLogic.skinParts(state.raw,state.mode,state.custom)));changed=true;
        }
        if(changed){packet.setEntityMetadata(values);event.markForReEncode(true);}
    }
    private void send(Player owner,byte flags) {
        var packet=new WrapperPlayServerEntityMetadata(owner.getEntityId(),List.of(new EntityData<>(skinPartsIndex,EntityDataTypes.BYTE,flags)));
        // Silent sends avoid remasking explicit restore packets during shutdown.
        PacketEvents.getAPI().getPlayerManager().sendPacketSilently(owner,packet);
        for(Player viewer:owner.getTrackedBy())if(viewer!=owner && viewer.getWorld()==owner.getWorld() && viewer.canSee(owner))
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(viewer,packet);
    }
    public void forget(Player player){states.remove(player.getEntityId());}
    @Override public void close() {
        open=false;PacketEvents.getAPI().getEventManager().unregisterListener(this);
        for(State state:states.values()) {
            Player player=Bukkit.getPlayer(state.owner);
            if(player!=null && player.isOnline())send(player,(byte)player.getClientOption(ClientOption.SKIN_PARTS).getRaw());
        }
        states.clear();
    }
}
