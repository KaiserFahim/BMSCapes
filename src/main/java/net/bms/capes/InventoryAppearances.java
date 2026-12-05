package net.bms.capes;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.*;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.item.*;
import com.github.retrooper.packetevents.protocol.component.*;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.*;
import com.github.retrooper.packetevents.wrapper.play.client.*;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/** Per-viewer inventory ITEM_MODEL previews. Shared storage is never changed.
 * Rules/templates are captured on the main thread; packet callbacks never query
 * player inventories, permissions, ItemsAdder, or live world state.
 */
public final class InventoryAppearances extends PacketListenerAbstract implements AutoCloseable {
    private record Rules(boolean enabled,Map<String,ItemModel> models,int excludedTop) {
        Rules {models=Map.copyOf(models);}
    }
    private static final class Session {
        volatile Rules rules=new Rules(false,Map.of(),0);
        final InventoryVisualLogic.Ledger history=new InventoryVisualLogic.Ledger(1024);
    }
    private final JavaPlugin plugin;
    private final NativeInventoryHash hashes;
    private final Map<UUID,Session> sessions=new ConcurrentHashMap<>();
    private final AtomicBoolean warned=new AtomicBoolean();
    private volatile boolean enabled=true,open=true;
    public InventoryAppearances(JavaPlugin plugin) throws ReflectiveOperationException {
        super(PacketListenerPriority.HIGHEST);this.plugin=plugin;
        hashes=new NativeInventoryHash();
        plugin.getLogger().info(selftest());
        PacketEvents.getAPI().getEventManager().registerListener(this);
    }
    public void enabled(boolean value){enabled=value;}
    public boolean enabled(){return enabled;}
    public boolean publish(Player player,Map<String,ItemModel> models) {
        Session session=sessions.computeIfAbsent(player.getUniqueId(),id->new Session());
        Rules old=session.rules;Rules next=new Rules(enabled,models,old.excludedTop);
        session.rules=next;
        return old.enabled!=next.enabled || !old.models.equals(next.models);
    }
    public void context(UUID id,int excludedTop) {
        Session session=sessions.computeIfAbsent(id,key->new Session());Rules old=session.rules;
        session.rules=new Rules(old.enabled,old.models,excludedTop);
    }
    public void forget(UUID id){sessions.remove(id);}

    private static String material(ItemStack item) {
        String name=item.getType().getName().toString();return name.substring(name.indexOf(':')+1).toUpperCase(Locale.ROOT);
    }
    private static InventoryVisualLogic.ModelPatch patch(ItemStack item) {
        var value=item.getComponents().getPatches().get(ComponentTypes.ITEM_MODEL);
        return new InventoryVisualLogic.ModelPatch(value!=null,value==null || value.isEmpty()?null:((ItemModel)value.get()).getModelLocation().toString());
    }
    private ItemStack view(Session session,ItemStack source) {
        if(source==null || source.isEmpty())return source;
        String part=InventoryVisualLogic.part(material(source));if(part==null)return source;
        Rules rules=session.rules;
        ItemModel target=enabled && rules.enabled?rules.models.get(part):null;
        if(target==null || source.getComponent(ComponentTypes.ITEM_MODEL).filter(target::equals).isPresent()) {
            // A genuine item with the same appearance as a previous preview is
            // ambiguous. Register that identity instead of guessing its origin.
            if(session.history.size()>0 && source.hasComponent(ComponentTypes.ITEM_MODEL)) {
                var key=hashes.fingerprint(source);session.history.remember(key,key,patch(source));
            }
            return source;
        }
        ItemStack shown=source.copy();shown.setComponent(ComponentTypes.ITEM_MODEL,new ItemModel(target.getModelLocation()));
        var original=hashes.fingerprint(source);var visual=hashes.fingerprint(shown);
        session.history.remember(visual,original,patch(source));
        return shown;
    }
    private HashedStack canonical(Session session,HashedStack shown) {
        if(shown==null)return null;
        var mapping=session.history.find(NativeInventoryHash.fingerprint(shown));
        if(mapping==null)return shown;
        Map<ComponentType<?>,Integer> added=new HashMap<>();Set<ComponentType<?>> removed=new HashSet<>();
        mapping.original().added().forEach((key,value)->added.put(ComponentTypes.getByName(key),value));
        mapping.original().removed().forEach(key->removed.add(ComponentTypes.getByName(key)));
        // Keep actual click intent, item type and count. Only remote prediction
        // hashes change; the server still performs every inventory transaction.
        return new HashedStack(shown.getItem(),shown.getCount(),new HashedComponentPatchMap(added,removed));
    }
    private ItemStack canonicalCreative(Session session,ItemStack shown) {
        if(shown==null || shown.isEmpty())return shown;
        var mapping=session.history.find(hashes.fingerprint(shown));if(mapping==null)return shown;
        ItemStack result=shown.copy();var old=mapping.model();
        // Do not reset damage, names, enchantments, counts or custom identity.
        // Restore only the exact source ITEM_MODEL patch state.
        var components=result.getComponents().copy();
        if(!old.patched())components.getPatches().remove(ComponentTypes.ITEM_MODEL);
        else components.getPatches().put(ComponentTypes.ITEM_MODEL,old.value()==null?Optional.empty():Optional.of(new ItemModel(new ResourceLocation(old.value()))));
        result.setComponents(components);return result;
    }
    @Override public void onPacketSend(PacketSendEvent event) {
        if(!open || event.getUser()==null)return;
        UUID id=event.getUser().getUUID();if(id==null)return;
        Session session=sessions.get(id);if(session==null)return;
        try {
            var type=event.getPacketType();
            if(type==PacketType.Play.Server.WINDOW_ITEMS) {
                var packet=new WrapperPlayServerWindowItems(event);var items=new ArrayList<>(packet.getItems());
                for(int i=0;i<items.size();i++)if(packet.getWindowId()<=0 || i>=session.rules.excludedTop)items.set(i,view(session,items.get(i)));
                packet.setItems(items);packet.getCarriedItem().ifPresent(item->packet.setCarriedItem(view(session,item)));event.markForReEncode(true);
            } else if(type==PacketType.Play.Server.SET_SLOT) {
                var packet=new WrapperPlayServerSetSlot(event);
                if(packet.getWindowId()<=0 || packet.getSlot()>=session.rules.excludedTop){packet.setItem(view(session,packet.getItem()));event.markForReEncode(true);}
            } else if(type==PacketType.Play.Server.SET_CURSOR_ITEM) {
                var packet=new WrapperPlayServerSetCursorItem(event);packet.setStack(view(session,packet.getStack()));event.markForReEncode(true);
            } else if(type==PacketType.Play.Server.SET_PLAYER_INVENTORY) {
                var packet=new WrapperPlayServerSetPlayerInventory(event);packet.setStack(view(session,packet.getStack()));event.markForReEncode(true);
            }
        }catch(RuntimeException problem){warn(problem);}
    }
    @Override public void onPacketReceive(PacketReceiveEvent event) {
        if(!open || event.getUser()==null)return;
        UUID id=event.getUser().getUUID();if(id==null)return;
        Session session=sessions.get(id);if(session==null)return;
        try {
            if(event.getPacketType()==PacketType.Play.Client.CLICK_WINDOW) {
                var packet=new WrapperPlayClientClickWindow(event);
                var source=packet.getHashedSlots();if(source==null)return;
                Map<Integer,Optional<HashedStack>> fixed=new HashMap<>();
                source.forEach((slot,item)->fixed.put(slot,item.map(value->canonical(session,value))));
                packet.setHashedSlots(fixed);packet.setCarriedHashedStack(packet.getCarriedHashedStack().map(item->canonical(session,item)));event.markForReEncode(true);
            } else if(event.getPacketType()==PacketType.Play.Client.CREATIVE_INVENTORY_ACTION) {
                var packet=new WrapperPlayClientCreativeInventoryAction(event);packet.setItemStack(canonicalCreative(session,packet.getItemStack()));event.markForReEncode(true);
            }
        }catch(RuntimeException problem){warn(problem);}
    }
    private void warn(RuntimeException problem) {
        enabled=false;
        if(warned.compareAndSet(false,true)) {
            plugin.getLogger().log(Level.SEVERE,"Inventory cosmetic previews disabled after a packet error; native server inventory checks remain authoritative. Check Java26.2/PacketEvents2.13 compatibility.",problem);
            org.bukkit.Bukkit.getScheduler().runTask(plugin,()->{
                if(plugin.isEnabled())for(Player player:org.bukkit.Bukkit.getOnlinePlayers())player.updateInventory();
            });
        }
    }
    public String selftest() {
        var real=SpigotConversionUtil.fromBukkitItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.NETHERITE_SWORD));
        var copy=real.copy();copy.setComponent(ComponentTypes.ITEM_MODEL,new ItemModel(new ResourceLocation("bms_test:inventory_preview")));
        var a=hashes.fingerprint(real);var b=hashes.fingerprint(copy);
        if(a.equals(b) || !b.added().containsKey("minecraft:item_model"))throw new IllegalStateException("26.2 native model hash did not change");
        var originalOther=new HashMap<>(a.added());var viewOther=new HashMap<>(b.added());
        originalOther.remove("minecraft:item_model");viewOther.remove("minecraft:item_model");
        if(!originalOther.equals(viewOther))throw new IllegalStateException("Preview changed another component hash");
        var session=new Session();session.history.remember(b,a,patch(real));
        var held=new HashedStack(copy.getType(),1,toPatch(b));
        if(!NativeInventoryHash.fingerprint(canonical(session,held)).equals(a))throw new IllegalStateException("Inventory click hash restoration failed");
        if(!canonicalCreative(session,copy).equals(real))throw new IllegalStateException("Creative inventory model restoration failed");
        if(!real.equals(SpigotConversionUtil.fromBukkitItemStack(new org.bukkit.inventory.ItemStack(org.bukkit.Material.NETHERITE_SWORD))))throw new IllegalStateException("Original item mutated");
        return "InventoryAppearances: native 26.2 preview/hash/creative restoration checks passed (synthetic items only).";
    }
    private static HashedComponentPatchMap toPatch(InventoryVisualLogic.Fingerprint key) {
        Map<ComponentType<?>,Integer> a=new HashMap<>();Set<ComponentType<?>> r=new HashSet<>();
        key.added().forEach((name,value)->a.put(ComponentTypes.getByName(name),value));key.removed().forEach(name->r.add(ComponentTypes.getByName(name)));
        return new HashedComponentPatchMap(a,r);
    }
    @Override public void close(){open=false;PacketEvents.getAPI().getEventManager().unregisterListener(this);sessions.clear();}
}
