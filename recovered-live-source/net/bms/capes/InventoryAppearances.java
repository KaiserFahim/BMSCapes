/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.HashedComponentPatchMap;
import com.github.retrooper.packetevents.protocol.component.PatchableComponentMap;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.protocol.item.HashedStack;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCreativeInventoryAction;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetCursorItem;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPlayerInventory;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowItems;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import net.bms.capes.InventoryVisualLogic;
import net.bms.capes.NativeInventoryHash;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class InventoryAppearances
extends PacketListenerAbstract
implements AutoCloseable {
    private final JavaPlugin plugin;
    private final NativeInventoryHash hashes;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<UUID, Session>();
    private final AtomicBoolean warned = new AtomicBoolean();
    private volatile boolean enabled = true;
    private volatile boolean open = true;

    public InventoryAppearances(JavaPlugin javaPlugin) throws ReflectiveOperationException {
        super(PacketListenerPriority.HIGHEST);
        this.plugin = javaPlugin;
        this.hashes = new NativeInventoryHash();
        javaPlugin.getLogger().info(this.selftest());
        PacketEvents.getAPI().getEventManager().registerListener((PacketListenerCommon)this);
    }

    public void enabled(boolean bl) {
        this.enabled = bl;
    }

    public boolean enabled() {
        return this.enabled;
    }

    public boolean publish(Player player, Map<String, ItemModel> map) {
        Rules rules;
        Session session = this.sessions.computeIfAbsent(player.getUniqueId(), uUID -> new Session());
        Rules rules2 = session.rules;
        session.rules = rules = new Rules(this.enabled, map, rules2.excludedTop);
        return rules2.enabled != rules.enabled || !rules2.models.equals(rules.models);
    }

    public void context(UUID uUID2, int n) {
        Session session = this.sessions.computeIfAbsent(uUID2, uUID -> new Session());
        Rules rules = session.rules;
        session.rules = new Rules(rules.enabled, rules.models, n);
    }

    public void forget(UUID uUID) {
        this.sessions.remove(uUID);
    }

    private static String material(com.github.retrooper.packetevents.protocol.item.ItemStack itemStack) {
        String string = itemStack.getType().getName().toString();
        return string.substring(string.indexOf(58) + 1).toUpperCase(Locale.ROOT);
    }

    private static InventoryVisualLogic.ModelPatch patch(com.github.retrooper.packetevents.protocol.item.ItemStack itemStack) {
        Optional optional = (Optional)itemStack.getComponents().getPatches().get(ComponentTypes.ITEM_MODEL);
        return new InventoryVisualLogic.ModelPatch(optional != null, optional == null || optional.isEmpty() ? null : ((ItemModel)optional.get()).getModelLocation().toString());
    }

    private com.github.retrooper.packetevents.protocol.item.ItemStack view(Session session, com.github.retrooper.packetevents.protocol.item.ItemStack itemStack) {
        ItemModel itemModel;
        block7: {
            block6: {
                if (itemStack == null || itemStack.isEmpty()) {
                    return itemStack;
                }
                String string = InventoryVisualLogic.part(InventoryAppearances.material(itemStack));
                if (string == null) {
                    return itemStack;
                }
                Rules rules = session.rules;
                ItemModel itemModel2 = itemModel = this.enabled && rules.enabled ? rules.models.get(string) : null;
                if (itemModel == null) break block6;
                if (!itemStack.getComponent(ComponentTypes.ITEM_MODEL).filter(arg_0 -> ((ItemModel)itemModel).equals(arg_0)).isPresent()) break block7;
            }
            if (session.history.size() > 0 && itemStack.hasComponent(ComponentTypes.ITEM_MODEL)) {
                InventoryVisualLogic.Fingerprint fingerprint = this.hashes.fingerprint(itemStack);
                session.history.remember(fingerprint, fingerprint, InventoryAppearances.patch(itemStack));
            }
            return itemStack;
        }
        com.github.retrooper.packetevents.protocol.item.ItemStack itemStack2 = itemStack.copy();
        itemStack2.setComponent(ComponentTypes.ITEM_MODEL, (Object)new ItemModel(itemModel.getModelLocation()));
        InventoryVisualLogic.Fingerprint fingerprint = this.hashes.fingerprint(itemStack);
        InventoryVisualLogic.Fingerprint fingerprint2 = this.hashes.fingerprint(itemStack2);
        session.history.remember(fingerprint2, fingerprint, InventoryAppearances.patch(itemStack));
        return itemStack2;
    }

    private HashedStack canonical(Session session, HashedStack hashedStack) {
        if (hashedStack == null) {
            return null;
        }
        InventoryVisualLogic.Mapping mapping = session.history.find(NativeInventoryHash.fingerprint(hashedStack));
        if (mapping == null) {
            return hashedStack;
        }
        HashMap hashMap = new HashMap();
        HashSet hashSet = new HashSet();
        mapping.original().added().forEach((string, n) -> hashMap.put(ComponentTypes.getByName((String)string), n));
        mapping.original().removed().forEach(string -> hashSet.add(ComponentTypes.getByName((String)string)));
        return new HashedStack(hashedStack.getItem(), hashedStack.getCount(), new HashedComponentPatchMap(hashMap, hashSet));
    }

    private com.github.retrooper.packetevents.protocol.item.ItemStack canonicalCreative(Session session, com.github.retrooper.packetevents.protocol.item.ItemStack itemStack) {
        if (itemStack == null || itemStack.isEmpty()) {
            return itemStack;
        }
        InventoryVisualLogic.Mapping mapping = session.history.find(this.hashes.fingerprint(itemStack));
        if (mapping == null) {
            return itemStack;
        }
        com.github.retrooper.packetevents.protocol.item.ItemStack itemStack2 = itemStack.copy();
        InventoryVisualLogic.ModelPatch modelPatch = mapping.model();
        PatchableComponentMap patchableComponentMap = itemStack2.getComponents().copy();
        if (!modelPatch.patched()) {
            patchableComponentMap.getPatches().remove(ComponentTypes.ITEM_MODEL);
        } else {
            patchableComponentMap.getPatches().put(ComponentTypes.ITEM_MODEL, modelPatch.value() == null ? Optional.empty() : Optional.of(new ItemModel(new ResourceLocation(modelPatch.value()))));
        }
        itemStack2.setComponents(patchableComponentMap);
        return itemStack2;
    }

    public void onPacketSend(PacketSendEvent packetSendEvent) {
        if (!this.open || packetSendEvent.getUser() == null) {
            return;
        }
        UUID uUID = packetSendEvent.getUser().getUUID();
        if (uUID == null) {
            return;
        }
        Session session = this.sessions.get(uUID);
        if (session == null) {
            return;
        }
        try {
            PacketTypeCommon packetTypeCommon = packetSendEvent.getPacketType();
            if (packetTypeCommon == PacketType.Play.Server.WINDOW_ITEMS) {
                WrapperPlayServerWindowItems wrapperPlayServerWindowItems = new WrapperPlayServerWindowItems(packetSendEvent);
                ArrayList<com.github.retrooper.packetevents.protocol.item.ItemStack> arrayList = new ArrayList<com.github.retrooper.packetevents.protocol.item.ItemStack>(wrapperPlayServerWindowItems.getItems());
                for (int i = 0; i < arrayList.size(); ++i) {
                    if (wrapperPlayServerWindowItems.getWindowId() > 0 && i < session.rules.excludedTop) continue;
                    arrayList.set(i, this.view(session, (com.github.retrooper.packetevents.protocol.item.ItemStack)arrayList.get(i)));
                }
                wrapperPlayServerWindowItems.setItems(arrayList);
                wrapperPlayServerWindowItems.getCarriedItem().ifPresent(itemStack -> wrapperPlayServerWindowItems.setCarriedItem(this.view(session, (com.github.retrooper.packetevents.protocol.item.ItemStack)itemStack)));
                packetSendEvent.markForReEncode(true);
            } else if (packetTypeCommon == PacketType.Play.Server.SET_SLOT) {
                WrapperPlayServerSetSlot wrapperPlayServerSetSlot = new WrapperPlayServerSetSlot(packetSendEvent);
                if (wrapperPlayServerSetSlot.getWindowId() <= 0 || wrapperPlayServerSetSlot.getSlot() >= session.rules.excludedTop) {
                    wrapperPlayServerSetSlot.setItem(this.view(session, wrapperPlayServerSetSlot.getItem()));
                    packetSendEvent.markForReEncode(true);
                }
            } else if (packetTypeCommon == PacketType.Play.Server.SET_CURSOR_ITEM) {
                WrapperPlayServerSetCursorItem wrapperPlayServerSetCursorItem = new WrapperPlayServerSetCursorItem(packetSendEvent);
                wrapperPlayServerSetCursorItem.setStack(this.view(session, wrapperPlayServerSetCursorItem.getStack()));
                packetSendEvent.markForReEncode(true);
            } else if (packetTypeCommon == PacketType.Play.Server.SET_PLAYER_INVENTORY) {
                WrapperPlayServerSetPlayerInventory wrapperPlayServerSetPlayerInventory = new WrapperPlayServerSetPlayerInventory(packetSendEvent);
                wrapperPlayServerSetPlayerInventory.setStack(this.view(session, wrapperPlayServerSetPlayerInventory.getStack()));
                packetSendEvent.markForReEncode(true);
            }
        }
        catch (RuntimeException runtimeException) {
            this.warn(runtimeException);
        }
    }

    public void onPacketReceive(PacketReceiveEvent packetReceiveEvent) {
        if (!this.open || packetReceiveEvent.getUser() == null) {
            return;
        }
        UUID uUID = packetReceiveEvent.getUser().getUUID();
        if (uUID == null) {
            return;
        }
        Session session = this.sessions.get(uUID);
        if (session == null) {
            return;
        }
        try {
            if (packetReceiveEvent.getPacketType() == PacketType.Play.Client.CLICK_WINDOW) {
                WrapperPlayClientClickWindow wrapperPlayClientClickWindow = new WrapperPlayClientClickWindow(packetReceiveEvent);
                Map map = wrapperPlayClientClickWindow.getHashedSlots();
                if (map == null) {
                    return;
                }
                HashMap hashMap = new HashMap();
                map.forEach((n, optional) -> hashMap.put(n, optional.map(hashedStack -> this.canonical(session, (HashedStack)hashedStack))));
                wrapperPlayClientClickWindow.setHashedSlots(hashMap);
                wrapperPlayClientClickWindow.setCarriedHashedStack(wrapperPlayClientClickWindow.getCarriedHashedStack().map(hashedStack -> this.canonical(session, (HashedStack)hashedStack)));
                packetReceiveEvent.markForReEncode(true);
            } else if (packetReceiveEvent.getPacketType() == PacketType.Play.Client.CREATIVE_INVENTORY_ACTION) {
                WrapperPlayClientCreativeInventoryAction wrapperPlayClientCreativeInventoryAction = new WrapperPlayClientCreativeInventoryAction(packetReceiveEvent);
                wrapperPlayClientCreativeInventoryAction.setItemStack(this.canonicalCreative(session, wrapperPlayClientCreativeInventoryAction.getItemStack()));
                packetReceiveEvent.markForReEncode(true);
            }
        }
        catch (RuntimeException runtimeException) {
            this.warn(runtimeException);
        }
    }

    private void warn(RuntimeException runtimeException) {
        this.enabled = false;
        if (this.warned.compareAndSet(false, true)) {
            this.plugin.getLogger().log(Level.SEVERE, "Inventory cosmetic previews disabled after a packet error; native server inventory checks remain authoritative. Check Java26.2/PacketEvents2.13 compatibility.", runtimeException);
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                if (this.plugin.isEnabled()) {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        player.updateInventory();
                    }
                }
            });
        }
    }

    public String selftest() {
        com.github.retrooper.packetevents.protocol.item.ItemStack itemStack = SpigotConversionUtil.fromBukkitItemStack((ItemStack)new ItemStack(Material.NETHERITE_SWORD));
        com.github.retrooper.packetevents.protocol.item.ItemStack itemStack2 = itemStack.copy();
        itemStack2.setComponent(ComponentTypes.ITEM_MODEL, (Object)new ItemModel(new ResourceLocation("bms_test:inventory_preview")));
        InventoryVisualLogic.Fingerprint fingerprint = this.hashes.fingerprint(itemStack);
        InventoryVisualLogic.Fingerprint fingerprint2 = this.hashes.fingerprint(itemStack2);
        if (fingerprint.equals(fingerprint2) || !fingerprint2.added().containsKey("minecraft:item_model")) {
            throw new IllegalStateException("26.2 native model hash did not change");
        }
        HashMap<String, Integer> hashMap = new HashMap<String, Integer>(fingerprint.added());
        HashMap<String, Integer> hashMap2 = new HashMap<String, Integer>(fingerprint2.added());
        hashMap.remove("minecraft:item_model");
        hashMap2.remove("minecraft:item_model");
        if (!hashMap.equals(hashMap2)) {
            throw new IllegalStateException("Preview changed another component hash");
        }
        Session session = new Session();
        session.history.remember(fingerprint2, fingerprint, InventoryAppearances.patch(itemStack));
        HashedStack hashedStack = new HashedStack(itemStack2.getType(), 1, InventoryAppearances.toPatch(fingerprint2));
        if (!NativeInventoryHash.fingerprint(this.canonical(session, hashedStack)).equals(fingerprint)) {
            throw new IllegalStateException("Inventory click hash restoration failed");
        }
        if (!this.canonicalCreative(session, itemStack2).equals((Object)itemStack)) {
            throw new IllegalStateException("Creative inventory model restoration failed");
        }
        if (!itemStack.equals((Object)SpigotConversionUtil.fromBukkitItemStack((ItemStack)new ItemStack(Material.NETHERITE_SWORD)))) {
            throw new IllegalStateException("Original item mutated");
        }
        return "InventoryAppearances: native 26.2 preview/hash/creative restoration checks passed (synthetic items only).";
    }

    private static HashedComponentPatchMap toPatch(InventoryVisualLogic.Fingerprint fingerprint) {
        HashMap hashMap = new HashMap();
        HashSet hashSet = new HashSet();
        fingerprint.added().forEach((string, n) -> hashMap.put(ComponentTypes.getByName((String)string), n));
        fingerprint.removed().forEach(string -> hashSet.add(ComponentTypes.getByName((String)string)));
        return new HashedComponentPatchMap(hashMap, hashSet);
    }

    @Override
    public void close() {
        this.open = false;
        PacketEvents.getAPI().getEventManager().unregisterListener((PacketListenerCommon)this);
        this.sessions.clear();
    }

    private static final class Session {
        volatile Rules rules = new Rules(false, Map.of(), 0);
        final InventoryVisualLogic.Ledger history = new InventoryVisualLogic.Ledger(1024);

        private Session() {
        }
    }

    private record Rules(boolean enabled, Map<String, ItemModel> models, int excludedTop) {
        Rules {
            map = Map.copyOf(map);
        }
    }
}

