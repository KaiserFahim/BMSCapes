package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import dev.lone.itemsadder.api.CustomStack;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** Bedrock-only equipment views. No real inventory component or item is changed.
 * Bukkit, permission and ItemsAdder reads happen on the main thread. Packet
 * callbacks use immutable snapshots and only copy the ITEM_MODEL component.
 */
public final class BedrockVisuals extends PacketListenerAbstract implements AutoCloseable,Listener,PluginMessageListener {
    private static final String CHANNEL="bms:bedrock";
    private static final List<EquipmentSlot> ARMOR=List.of(EquipmentSlot.HELMET,EquipmentSlot.CHEST_PLATE,EquipmentSlot.LEGGINGS,EquipmentSlot.BOOTS);
    record Snapshot(UUID owner,int entity,UUID world,Map<EquipmentSlot,String> models,Map<EquipmentSlot,ItemStack> originals,boolean hideCape) {
        Snapshot {models=Map.copyOf(models);originals=Map.copyOf(originals);}
    }
    private final JavaPlugin plugin;
    private final Properties variants=new Properties();
    private final Set<UUID> bedrock=ConcurrentHashMap.newKeySet();
    private final Map<Integer,Snapshot> states=new ConcurrentHashMap<>();
    private final Map<UUID,Map<UUID,Snapshot>> delivered=new HashMap<>();
    private final Map<UUID,Boolean> capeSent=new HashMap<>();
    private boolean open=true;
    public BedrockVisuals(JavaPlugin plugin)throws IOException {
        super(PacketListenerPriority.HIGHEST);this.plugin=plugin;
        Path file=plugin.getDataFolder().toPath().resolve("bedrock-variants.properties");
        if(!Files.isRegularFile(file))throw new IOException("Missing "+file+"; install the Bedrock release's Survival folder");
        try(var in=Files.newInputStream(file)){variants.load(in);}
        if(variants.isEmpty())throw new IOException("Bedrock appearance table is empty");
        Bukkit.getMessenger().registerIncomingPluginChannel(plugin,CHANNEL,this);
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin,CHANNEL);
        Bukkit.getPluginManager().registerEvents(this,plugin);
        PacketEvents.getAPI().getEventManager().registerListener(this);
        plugin.getLogger().info("Bedrock equipment bridge ready: "+variants.size()+" appearance aliases. Java visuals unchanged.");
    }
    public boolean isBedrock(Player player){return bedrock.contains(player.getUniqueId());}
    @Override public void onPluginMessageReceived(String channel,Player carrier,byte[] bytes) {
        if(!open || !CHANNEL.equals(channel))return;
        try(var in=new DataInputStream(new ByteArrayInputStream(bytes))) {
            if(in.readInt()!=1)return;UUID id=UUID.fromString(in.readUTF());boolean value=in.readBoolean();
            if(!id.equals(carrier.getUniqueId()))return;
            if(value)bedrock.add(id);else bedrock.remove(id);
            delivered.remove(id);capeSent.clear();
        }catch(IOException|IllegalArgumentException problem){plugin.getLogger().warning("Ignored malformed Bedrock bridge identification");}
    }
    private static ItemStack convert(org.bukkit.inventory.ItemStack stack) {
        return stack==null || stack.getType().isAir()?ItemStack.EMPTY:SpigotConversionUtil.fromBukkitItemStack(stack).copy();
    }
    public void publish(Player owner,Wardrobe wardrobe,String back,boolean eligible) {
        if(!open)return;
        Map<EquipmentSlot,String> models=new EnumMap<>(EquipmentSlot.class);
        Map<EquipmentSlot,ItemStack> actual=new EnumMap<>(EquipmentSlot.class);
        var inv=owner.getInventory();
        actual.put(EquipmentSlot.HELMET,convert(inv.getHelmet()));actual.put(EquipmentSlot.CHEST_PLATE,convert(inv.getChestplate()));
        actual.put(EquipmentSlot.LEGGINGS,convert(inv.getLeggings()));actual.put(EquipmentSlot.BOOTS,convert(inv.getBoots()));actual.put(EquipmentSlot.OFF_HAND,convert(inv.getItemInOffHand()));
        if(!eligible)back=null;
        {
            for(var slot:List.of(EquipmentSlot.HELMET,EquipmentSlot.LEGGINGS,EquipmentSlot.BOOTS)) {
                String part=switch(slot){case HELMET->"helmet";case LEGGINGS->"leggings";default->"boots";};
                String selected=wardrobe.armorModel(owner,part);ItemStack item=actual.get(slot);
                if(selected!=null && !item.isEmpty() && item.getType().getName().getKey().endsWith("_"+part))models.put(slot,selected);
            }
            var chest=inv.getChestplate();String base;
            if(chest==null || chest.getType().isAir())base="bare";
            else if(!chest.getType().name().endsWith("_CHESTPLATE"))base=null; // Never replace an elytra/glider or arbitrary worn item.
            else {
                base=wardrobe.armorModel(owner,"chestplate");
                if(base==null){var custom=CustomStack.byItemStack(chest);base=custom==null?"vanilla:"+chest.getType().name().toLowerCase(Locale.ROOT):custom.getNamespacedID();}
            }
            String variant=base==null?null:variants.getProperty(base+"|"+(back==null?"":back));
            if(variant!=null && (!base.startsWith("vanilla:") || back!=null))models.put(EquipmentSlot.CHEST_PLATE,variant);
            String physical=wardrobe.physicalOffhandWing(owner);
            if(physical!=null && models.containsKey(EquipmentSlot.CHEST_PLATE)) {
                String hidden=variants.getProperty("hidden|"+physical);if(hidden!=null)models.put(EquipmentSlot.OFF_HAND,hidden);
            }
        }
        boolean customBack=models.containsKey(EquipmentSlot.CHEST_PLATE) && back!=null;
        boolean hideCape=customBack || wardrobe.minecraftCape(owner)==BackLogic.NativeMode.OFF;
        states.put(owner.getEntityId(),new Snapshot(owner.getUniqueId(),owner.getEntityId(),owner.getWorld().getUID(),models,actual,hideCape));
    }
    static ItemStack view(Snapshot state,EquipmentSlot slot,ItemStack original) {
        String model=state.models().get(slot);if(model==null)return original;
        ItemStack copy;
        if(original==null || original.isEmpty()) {
            if(slot!=EquipmentSlot.CHEST_PLATE)return original;
            // Render-only back carrier. This is never sent in an inventory or
            // accepted as a real item, and its Bedrock armor protection is zero.
            copy=ItemStack.builder().type(ItemTypes.PAPER).amount(1).build();
        }else copy=original.copy();
        copy.setComponent(ComponentTypes.ITEM_MODEL,new ItemModel(new ResourceLocation(model)));return copy;
    }
    @Override public void onPacketSend(PacketSendEvent event) {
        if(!open || event.getUser()==null || !bedrock.contains(event.getUser().getUUID()) || event.getPacketType()!=PacketType.Play.Server.ENTITY_EQUIPMENT)return;
        var packet=new WrapperPlayServerEntityEquipment(event);Snapshot state=states.get(packet.getEntityId());if(state==null)return;
        List<Equipment> items=new ArrayList<>();boolean changed=false;
        for(var equipment:packet.getEquipment()) {
            ItemStack shown=view(state,equipment.getSlot(),equipment.getItem());changed|=shown!=equipment.getItem();items.add(new Equipment(equipment.getSlot(),shown));
        }
        if(changed){packet.setEquipment(items);event.markForReEncode(true);}
    }
    public void flush(List<Player> players) {
        if(!open || bedrock.isEmpty())return;
        Map<UUID,Player> online=new HashMap<>();for(Player player:players)online.put(player.getUniqueId(),player);
        states.entrySet().removeIf(e->!online.containsKey(e.getValue().owner()));
        for(Player viewer:players)if(isBedrock(viewer)) {
            Map<UUID,Snapshot> seen=delivered.computeIfAbsent(viewer.getUniqueId(),id->new HashMap<>());
            for(Snapshot state:states.values()) {
                Player owner=online.get(state.owner());
                if(owner==null || !viewer.getWorld().getUID().equals(state.world()) || !viewer.canSee(owner) || (viewer!=owner && !owner.isTrackedBy(viewer)))continue;
                if(!state.equals(seen.get(state.owner()))) {
                    List<Equipment> equipment=new ArrayList<>();for(var slot:state.originals().keySet())equipment.add(new Equipment(slot,view(state,slot,state.originals().get(slot))));
                    PacketEvents.getAPI().getPlayerManager().sendPacketSilently(viewer,new WrapperPlayServerEntityEquipment(state.entity(),equipment));seen.put(state.owner(),state);
                }
            }
            seen.keySet().retainAll(online.keySet());
        }
        Player carrier=players.isEmpty()?null:players.getFirst();
        if(carrier!=null)for(Snapshot state:states.values()) {
            Boolean old=capeSent.get(state.owner());if(old!=null && old==state.hideCape())continue;
            try {
                var bytes=new ByteArrayOutputStream();var out=new DataOutputStream(bytes);out.writeInt(2);out.writeUTF(state.owner().toString());out.writeBoolean(state.hideCape());
                carrier.sendPluginMessage(plugin,CHANNEL,bytes.toByteArray());capeSent.put(state.owner(),state.hideCape());
            }catch(IOException impossible){throw new UncheckedIOException(impossible);}
        }
    }
    @EventHandler public void quit(PlayerQuitEvent event){UUID id=event.getPlayer().getUniqueId();bedrock.remove(id);delivered.remove(id);capeSent.remove(id);states.remove(event.getPlayer().getEntityId());}
    @EventHandler public void world(PlayerChangedWorldEvent event){delivered.remove(event.getPlayer().getUniqueId());states.remove(event.getPlayer().getEntityId());}
    @EventHandler public void respawn(PlayerRespawnEvent event){delivered.remove(event.getPlayer().getUniqueId());}
    @Override public void close() {
        open=false;
        for(Player viewer:Bukkit.getOnlinePlayers())if(isBedrock(viewer))for(Snapshot state:states.values()) {
            Player owner=Bukkit.getPlayer(state.owner());if(owner==null || owner.getWorld()!=viewer.getWorld())continue;
            List<Equipment> equipment=new ArrayList<>();state.originals().forEach((slot,item)->equipment.add(new Equipment(slot,item)));
            PacketEvents.getAPI().getPlayerManager().sendPacketSilently(viewer,new WrapperPlayServerEntityEquipment(state.entity(),equipment));
        }
        PacketEvents.getAPI().getEventManager().unregisterListener(this);HandlerList.unregisterAll(this);
        Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin,CHANNEL,this);Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin,CHANNEL);
        states.clear();bedrock.clear();delivered.clear();capeSent.clear();
    }
}
