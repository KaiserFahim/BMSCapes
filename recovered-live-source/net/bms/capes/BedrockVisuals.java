/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import dev.lone.itemsadder.api.CustomStack;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.bms.capes.BackLogic;
import net.bms.capes.Wardrobe;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

public final class BedrockVisuals
extends PacketListenerAbstract
implements AutoCloseable,
Listener,
PluginMessageListener {
    private static final String CHANNEL = "bms:bedrock";
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HELMET, EquipmentSlot.CHEST_PLATE, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS);
    private final JavaPlugin plugin;
    private final Properties variants = new Properties();
    private final Set<UUID> bedrock = ConcurrentHashMap.newKeySet();
    private final Map<Integer, Snapshot> states = new ConcurrentHashMap<Integer, Snapshot>();
    private final Map<UUID, Map<UUID, Snapshot>> delivered = new HashMap<UUID, Map<UUID, Snapshot>>();
    private final Map<UUID, Boolean> capeSent = new HashMap<UUID, Boolean>();
    private boolean open = true;

    public BedrockVisuals(JavaPlugin javaPlugin) throws IOException {
        super(PacketListenerPriority.HIGHEST);
        this.plugin = javaPlugin;
        Path path = javaPlugin.getDataFolder().toPath().resolve("bedrock-variants.properties");
        if (!Files.isRegularFile(path, new LinkOption[0])) {
            throw new IOException("Missing " + String.valueOf(path) + "; install the Bedrock release's Survival folder");
        }
        try (InputStream inputStream = Files.newInputStream(path, new OpenOption[0]);){
            this.variants.load(inputStream);
        }
        if (this.variants.isEmpty()) {
            throw new IOException("Bedrock appearance table is empty");
        }
        Bukkit.getMessenger().registerIncomingPluginChannel((Plugin)javaPlugin, CHANNEL, (PluginMessageListener)this);
        Bukkit.getMessenger().registerOutgoingPluginChannel((Plugin)javaPlugin, CHANNEL);
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        PacketEvents.getAPI().getEventManager().registerListener((PacketListenerCommon)this);
        javaPlugin.getLogger().info("Bedrock equipment bridge ready: " + this.variants.size() + " appearance aliases. Java visuals unchanged.");
    }

    public boolean isBedrock(Player player) {
        return this.bedrock.contains(player.getUniqueId());
    }

    public void onPluginMessageReceived(String string, Player player, byte[] byArray) {
        if (!this.open || !CHANNEL.equals(string)) {
            return;
        }
        try (DataInputStream dataInputStream = new DataInputStream(new ByteArrayInputStream(byArray));){
            if (dataInputStream.readInt() != 1) {
                return;
            }
            UUID uUID = UUID.fromString(dataInputStream.readUTF());
            boolean bl = dataInputStream.readBoolean();
            if (!uUID.equals(player.getUniqueId())) {
                return;
            }
            if (bl) {
                this.bedrock.add(uUID);
            } else {
                this.bedrock.remove(uUID);
            }
            this.delivered.remove(uUID);
            this.capeSent.clear();
        }
        catch (IOException | IllegalArgumentException exception) {
            this.plugin.getLogger().warning("Ignored malformed Bedrock bridge identification");
        }
    }

    private static com.github.retrooper.packetevents.protocol.item.ItemStack convert(ItemStack itemStack) {
        return itemStack == null || itemStack.getType().isAir() ? com.github.retrooper.packetevents.protocol.item.ItemStack.EMPTY : SpigotConversionUtil.fromBukkitItemStack((ItemStack)itemStack).copy();
    }

    /*
     * WARNING - void declaration
     */
    public void publish(Player player, Wardrobe wardrobe, String string, boolean bl) {
        void var9_15;
        Object object;
        String string2;
        String string3;
        if (!this.open) {
            return;
        }
        EnumMap<EquipmentSlot, String> enumMap = new EnumMap<EquipmentSlot, String>(EquipmentSlot.class);
        EnumMap<EquipmentSlot, com.github.retrooper.packetevents.protocol.item.ItemStack> enumMap2 = new EnumMap<EquipmentSlot, com.github.retrooper.packetevents.protocol.item.ItemStack>(EquipmentSlot.class);
        PlayerInventory playerInventory = player.getInventory();
        enumMap2.put(EquipmentSlot.HELMET, BedrockVisuals.convert(playerInventory.getHelmet()));
        enumMap2.put(EquipmentSlot.CHEST_PLATE, BedrockVisuals.convert(playerInventory.getChestplate()));
        enumMap2.put(EquipmentSlot.LEGGINGS, BedrockVisuals.convert(playerInventory.getLeggings()));
        enumMap2.put(EquipmentSlot.BOOTS, BedrockVisuals.convert(playerInventory.getBoots()));
        enumMap2.put(EquipmentSlot.OFF_HAND, BedrockVisuals.convert(playerInventory.getItemInOffHand()));
        if (!bl) {
            string = null;
        }
        for (EquipmentSlot object22 : List.of(EquipmentSlot.HELMET, EquipmentSlot.LEGGINGS, EquipmentSlot.BOOTS)) {
            string3 = switch (object22) {
                case EquipmentSlot.HELMET -> "helmet";
                case EquipmentSlot.LEGGINGS -> "leggings";
                default -> "boots";
            };
            string2 = wardrobe.armorModel(player, string3);
            object = (com.github.retrooper.packetevents.protocol.item.ItemStack)enumMap2.get(object22);
            if (string2 == null || object.isEmpty() || !object.getType().getName().getKey().endsWith("_" + string3)) continue;
            enumMap.put(object22, string2);
        }
        ItemStack itemStack = playerInventory.getChestplate();
        if (itemStack == null || itemStack.getType().isAir()) {
            String bl3 = "bare";
        } else if (!itemStack.getType().name().endsWith("_CHESTPLATE")) {
            Object var9_12 = null;
        } else {
            String string4 = wardrobe.armorModel(player, "chestplate");
            if (string4 == null) {
                String string5;
                string3 = CustomStack.byItemStack((ItemStack)itemStack);
                String string6 = string5 = string3 == null ? "vanilla:" + itemStack.getType().name().toLowerCase(Locale.ROOT) : string3.getNamespacedID();
            }
        }
        String string7 = var9_15 == null ? null : (string3 = this.variants.getProperty((String)var9_15 + "|" + (string == null ? "" : string)));
        if (!(string3 == null || var9_15.startsWith("vanilla:") && string == null)) {
            enumMap.put(EquipmentSlot.CHEST_PLATE, string3);
        }
        if ((string2 = wardrobe.physicalOffhandWing(player)) != null && enumMap.containsKey(EquipmentSlot.CHEST_PLATE) && (object = this.variants.getProperty("hidden|" + string2)) != null) {
            enumMap.put(EquipmentSlot.OFF_HAND, (String)object);
        }
        boolean bl2 = enumMap.containsKey(EquipmentSlot.CHEST_PLATE) && string != null;
        boolean bl3 = bl2 || wardrobe.minecraftCape(player) == BackLogic.NativeMode.OFF;
        this.states.put(player.getEntityId(), new Snapshot(player.getUniqueId(), player.getEntityId(), player.getWorld().getUID(), enumMap, enumMap2, bl3));
    }

    static com.github.retrooper.packetevents.protocol.item.ItemStack view(Snapshot snapshot, EquipmentSlot equipmentSlot, com.github.retrooper.packetevents.protocol.item.ItemStack itemStack) {
        com.github.retrooper.packetevents.protocol.item.ItemStack itemStack2;
        String string = snapshot.models().get(equipmentSlot);
        if (string == null) {
            return itemStack;
        }
        if (itemStack == null || itemStack.isEmpty()) {
            if (equipmentSlot != EquipmentSlot.CHEST_PLATE) {
                return itemStack;
            }
            itemStack2 = com.github.retrooper.packetevents.protocol.item.ItemStack.builder().type(ItemTypes.PAPER).amount(1).build();
        } else {
            itemStack2 = itemStack.copy();
        }
        itemStack2.setComponent(ComponentTypes.ITEM_MODEL, (Object)new ItemModel(new ResourceLocation(string)));
        return itemStack2;
    }

    public void onPacketSend(PacketSendEvent packetSendEvent) {
        if (!this.open || packetSendEvent.getUser() == null || !this.bedrock.contains(packetSendEvent.getUser().getUUID()) || packetSendEvent.getPacketType() != PacketType.Play.Server.ENTITY_EQUIPMENT) {
            return;
        }
        WrapperPlayServerEntityEquipment wrapperPlayServerEntityEquipment = new WrapperPlayServerEntityEquipment(packetSendEvent);
        Snapshot snapshot = this.states.get(wrapperPlayServerEntityEquipment.getEntityId());
        if (snapshot == null) {
            return;
        }
        ArrayList<Equipment> arrayList = new ArrayList<Equipment>();
        boolean bl = false;
        for (Equipment equipment : wrapperPlayServerEntityEquipment.getEquipment()) {
            com.github.retrooper.packetevents.protocol.item.ItemStack itemStack = BedrockVisuals.view(snapshot, equipment.getSlot(), equipment.getItem());
            bl |= itemStack != equipment.getItem();
            arrayList.add(new Equipment(equipment.getSlot(), itemStack));
        }
        if (bl) {
            wrapperPlayServerEntityEquipment.setEquipment(arrayList);
            packetSendEvent.markForReEncode(true);
        }
    }

    public void flush(List<Player> list) {
        Object object;
        if (!this.open || this.bedrock.isEmpty()) {
            return;
        }
        HashMap<UUID, Player> hashMap = new HashMap<UUID, Player>();
        for (Player object2 : list) {
            hashMap.put(object2.getUniqueId(), object2);
        }
        this.states.entrySet().removeIf(entry -> !hashMap.containsKey(((Snapshot)entry.getValue()).owner()));
        Iterator<Player> iterator = list.iterator();
        while (iterator.hasNext()) {
            Player player = iterator.next();
            if (!this.isBedrock(player)) continue;
            Map map = this.delivered.computeIfAbsent(player.getUniqueId(), uUID -> new HashMap());
            for (Snapshot snapshot : this.states.values()) {
                object = (Player)hashMap.get(snapshot.owner());
                if (object == null || !player.getWorld().getUID().equals(snapshot.world()) || !player.canSee((Player)object) || player != object && !object.isTrackedBy(player) || snapshot.equals(map.get(snapshot.owner()))) continue;
                ArrayList<Equipment> arrayList = new ArrayList<Equipment>();
                for (EquipmentSlot equipmentSlot : snapshot.originals().keySet()) {
                    arrayList.add(new Equipment(equipmentSlot, BedrockVisuals.view(snapshot, equipmentSlot, snapshot.originals().get(equipmentSlot))));
                }
                PacketEvents.getAPI().getPlayerManager().sendPacketSilently((Object)player, (PacketWrapper)new WrapperPlayServerEntityEquipment(snapshot.entity(), arrayList));
                map.put(snapshot.owner(), snapshot);
            }
            map.keySet().retainAll(hashMap.keySet());
        }
        Object object2 = iterator = list.isEmpty() ? null : list.getFirst();
        if (iterator != null) {
            for (Snapshot snapshot : this.states.values()) {
                Boolean bl = this.capeSent.get(snapshot.owner());
                if (bl != null && bl.booleanValue() == snapshot.hideCape()) continue;
                try {
                    ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                    object = new DataOutputStream(byteArrayOutputStream);
                    ((DataOutputStream)object).writeInt(2);
                    ((DataOutputStream)object).writeUTF(snapshot.owner().toString());
                    ((DataOutputStream)object).writeBoolean(snapshot.hideCape());
                    iterator.sendPluginMessage((Plugin)this.plugin, CHANNEL, byteArrayOutputStream.toByteArray());
                    this.capeSent.put(snapshot.owner(), snapshot.hideCape());
                }
                catch (IOException iOException) {
                    throw new UncheckedIOException(iOException);
                }
            }
        }
    }

    @EventHandler
    public void quit(PlayerQuitEvent playerQuitEvent) {
        UUID uUID = playerQuitEvent.getPlayer().getUniqueId();
        this.bedrock.remove(uUID);
        this.delivered.remove(uUID);
        this.capeSent.remove(uUID);
        this.states.remove(playerQuitEvent.getPlayer().getEntityId());
    }

    @EventHandler
    public void world(PlayerChangedWorldEvent playerChangedWorldEvent) {
        this.delivered.remove(playerChangedWorldEvent.getPlayer().getUniqueId());
        this.states.remove(playerChangedWorldEvent.getPlayer().getEntityId());
    }

    @EventHandler
    public void respawn(PlayerRespawnEvent playerRespawnEvent) {
        this.delivered.remove(playerRespawnEvent.getPlayer().getUniqueId());
    }

    @Override
    public void close() {
        this.open = false;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!this.isBedrock(player)) continue;
            for (Snapshot snapshot : this.states.values()) {
                Player player2 = Bukkit.getPlayer((UUID)snapshot.owner());
                if (player2 == null || player2.getWorld() != player.getWorld()) continue;
                ArrayList arrayList = new ArrayList();
                snapshot.originals().forEach((equipmentSlot, itemStack) -> arrayList.add(new Equipment(equipmentSlot, itemStack)));
                PacketEvents.getAPI().getPlayerManager().sendPacketSilently((Object)player, (PacketWrapper)new WrapperPlayServerEntityEquipment(snapshot.entity(), arrayList));
            }
        }
        PacketEvents.getAPI().getEventManager().unregisterListener((PacketListenerCommon)this);
        HandlerList.unregisterAll((Listener)this);
        Bukkit.getMessenger().unregisterIncomingPluginChannel((Plugin)this.plugin, CHANNEL, (PluginMessageListener)this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel((Plugin)this.plugin, CHANNEL);
        this.states.clear();
        this.bedrock.clear();
        this.delivered.clear();
        this.capeSent.clear();
    }

    record Snapshot(UUID owner, int entity, UUID world, Map<EquipmentSlot, String> models, Map<EquipmentSlot, com.github.retrooper.packetevents.protocol.item.ItemStack> originals, boolean hideCape) {
        Snapshot {
            map = Map.copyOf(map);
            map2 = Map.copyOf(map2);
        }
    }
}

