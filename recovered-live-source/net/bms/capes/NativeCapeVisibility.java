/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import com.destroystokyo.paper.ClientOption;
import com.destroystokyo.paper.SkinParts;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.bms.capes.BackLogic;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventException;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class NativeCapeVisibility
extends PacketListenerAbstract
implements AutoCloseable {
    private final Map<Integer, State> states = new ConcurrentHashMap<Integer, State>();
    private final JavaPlugin plugin;
    private final int skinPartsIndex;
    private Method disguised;
    private boolean open = true;

    public NativeCapeVisibility(JavaPlugin javaPlugin) throws ReflectiveOperationException {
        super(PacketListenerPriority.HIGHEST);
        this.plugin = javaPlugin;
        if (!Bukkit.getMinecraftVersion().equals("26.2")) {
            throw new IllegalStateException("Native cape adapter targets Java 26.2 only");
        }
        Class<?> clazz = Class.forName("net.minecraft.world.entity.Avatar");
        Field field = clazz.getDeclaredField("DATA_PLAYER_MODE_CUSTOMISATION");
        if (!field.trySetAccessible()) {
            throw new IllegalAccessException("Cannot read skin-parts accessor");
        }
        Object object = field.get(null);
        this.skinPartsIndex = (Integer)object.getClass().getMethod("id", new Class[0]).invoke(object, new Object[0]);
        if (this.skinPartsIndex < 0 || this.skinPartsIndex >= 255) {
            throw new IllegalStateException("Invalid skin-parts index");
        }
        PacketEvents.getAPI().getEventManager().registerListener((PacketListenerCommon)this);
        this.installDisguiseGuard();
        javaPlugin.getLogger().info("26.2 native cape visibility ready (skin parts accessor " + this.skinPartsIndex + ").");
    }

    public void update(Player player, boolean bl, BackLogic.NativeMode nativeMode) {
        State state;
        if (this.disguised != null) {
            try {
                if (Boolean.TRUE.equals(this.disguised.invoke(null, player))) {
                    this.states.remove(player.getEntityId());
                    return;
                }
            }
            catch (ReflectiveOperationException reflectiveOperationException) {
                this.states.remove(player.getEntityId());
                return;
            }
        }
        int n = ((SkinParts)player.getClientOption(ClientOption.SKIN_PARTS)).getRaw();
        State state2 = new State(player.getUniqueId(), n, nativeMode, bl);
        if (!state2.equals(state = this.states.put(player.getEntityId(), state2))) {
            this.send(player, BackLogic.skinParts(n, nativeMode, bl));
        }
    }

    private void installDisguiseGuard() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("LibsDisguises");
        if (plugin == null) {
            return;
        }
        try {
            ClassLoader classLoader = plugin.getClass().getClassLoader();
            this.disguised = Class.forName("me.libraryaddict.disguise.DisguiseAPI", true, classLoader).getMethod("isDisguised", Entity.class);
            Class<?> clazz = Class.forName("me.libraryaddict.disguise.events.DisguiseEvent", true, classLoader);
            Method method = clazz.getMethod("getEntity", new Class[0]);
            Bukkit.getPluginManager().registerEvent(clazz, new Listener(this){
                {
                    Objects.requireNonNull(nativeCapeVisibility);
                }
            }, EventPriority.MONITOR, (listener, event) -> {
                if (!this.open) {
                    return;
                }
                try {
                    Object object = method.invoke((Object)event, new Object[0]);
                    if (object instanceof Player) {
                        Player player = (Player)object;
                        this.states.remove(player.getEntityId());
                    }
                }
                catch (ReflectiveOperationException reflectiveOperationException) {
                    throw new EventException((Throwable)reflectiveOperationException);
                }
            }, (Plugin)this.plugin, true);
        }
        catch (ReflectiveOperationException reflectiveOperationException) {
            this.plugin.getLogger().warning("Could not install LibsDisguises cape guard: " + reflectiveOperationException.getClass().getSimpleName());
        }
    }

    public void onPacketSend(PacketSendEvent packetSendEvent) {
        if (!this.open || packetSendEvent.getPacketType() != PacketType.Play.Server.ENTITY_METADATA) {
            return;
        }
        WrapperPlayServerEntityMetadata wrapperPlayServerEntityMetadata = new WrapperPlayServerEntityMetadata(packetSendEvent);
        State state = this.states.get(wrapperPlayServerEntityMetadata.getEntityId());
        if (state == null) {
            return;
        }
        ArrayList<EntityData> arrayList = new ArrayList<EntityData>(wrapperPlayServerEntityMetadata.getEntityMetadata());
        boolean bl = false;
        boolean bl2 = false;
        for (int i = 0; i < arrayList.size(); ++i) {
            Object object;
            EntityData entityData = (EntityData)arrayList.get(i);
            if (entityData.getIndex() != this.skinPartsIndex || entityData.getType() != EntityDataTypes.BYTE || !((object = entityData.getValue()) instanceof Byte)) continue;
            Byte by = (Byte)object;
            bl = true;
            byte by2 = BackLogic.skinParts(by.byteValue(), state.mode, state.custom);
            if (by2 == by) break;
            arrayList.set(i, new EntityData(this.skinPartsIndex, EntityDataTypes.BYTE, (Object)by2));
            bl2 = true;
            break;
        }
        if (!bl && BackLogic.skinParts(state.raw, state.mode, state.custom) != (byte)state.raw) {
            arrayList.add(new EntityData(this.skinPartsIndex, EntityDataTypes.BYTE, (Object)BackLogic.skinParts(state.raw, state.mode, state.custom)));
            bl2 = true;
        }
        if (bl2) {
            wrapperPlayServerEntityMetadata.setEntityMetadata(arrayList);
            packetSendEvent.markForReEncode(true);
        }
    }

    private void send(Player player, byte by) {
        WrapperPlayServerEntityMetadata wrapperPlayServerEntityMetadata = new WrapperPlayServerEntityMetadata(player.getEntityId(), List.of(new EntityData(this.skinPartsIndex, EntityDataTypes.BYTE, (Object)by)));
        PacketEvents.getAPI().getPlayerManager().sendPacketSilently((Object)player, (PacketWrapper)wrapperPlayServerEntityMetadata);
        for (Player player2 : player.getTrackedBy()) {
            if (player2 == player || player2.getWorld() != player.getWorld() || !player2.canSee(player)) continue;
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently((Object)player2, (PacketWrapper)wrapperPlayServerEntityMetadata);
        }
    }

    public void forget(Player player) {
        this.states.remove(player.getEntityId());
    }

    @Override
    public void close() {
        this.open = false;
        PacketEvents.getAPI().getEventManager().unregisterListener((PacketListenerCommon)this);
        for (State state : this.states.values()) {
            Player player = Bukkit.getPlayer((UUID)state.owner);
            if (player == null || !player.isOnline()) continue;
            this.send(player, (byte)((SkinParts)player.getClientOption(ClientOption.SKIN_PARTS)).getRaw());
        }
        this.states.clear();
    }

    private record State(UUID owner, int raw, BackLogic.NativeMode mode, boolean custom) {
    }
}

