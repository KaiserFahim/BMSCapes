package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.Predicate;

/** Inert, marked menu art. No equipment/template gameplay data enters the UI. */
public final class MenuPreviews implements Listener,AutoCloseable {
    private final JavaPlugin plugin;
    private final NamespacedKey marker;
    private final Predicate<Inventory> menu;
    public MenuPreviews(JavaPlugin plugin,Predicate<Inventory> menu) {
        this.plugin=plugin;this.menu=menu;marker=new NamespacedKey(plugin,"menu_preview");
        Bukkit.getPluginManager().registerEvents(this,plugin);
    }
    public ItemStack icon(Material fallback,ItemStack template,String name,List<String> lore) {
        return icon(marker,fallback,template,name,lore);
    }
    static ItemStack icon(NamespacedKey marker,Material fallback,ItemStack template,String name,List<String> lore) {
        // PAPER has no armor, weapon, equip, enchantment or durability behavior.
        // Never clone the old ItemsAdder item: copy its ITEM_MODEL only.
        ItemStack result=new ItemStack(Material.PAPER);
        Key model=template==null?null:template.getData(DataComponentTypes.ITEM_MODEL);
        result.setData(DataComponentTypes.ITEM_MODEL,model==null?Key.key(fallback.getKey().toString()):model);
        result.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,false);
        var meta=result.getItemMeta();meta.setDisplayName(name);meta.setLore(lore);
        meta.getPersistentDataContainer().set(marker,PersistentDataType.BYTE,(byte)1);
        result.setItemMeta(meta);
        return result;
    }
    public boolean marked(ItemStack item) {return marked(item,marker);}
    static boolean marked(ItemStack item,NamespacedKey marker) {
        return item!=null && !item.getType().isAir() && item.getPersistentDataContainer().has(marker,PersistentDataType.BYTE);
    }
    public void scrub(Inventory inventory) {
        if(inventory==null || menu.test(inventory))return;
        for(int slot=0;slot<inventory.getSize();slot++)if(marked(inventory.getItem(slot)))inventory.setItem(slot,null);
    }
    public void scrub(Player player) {
        scrub(player.getInventory());scrub(player.getOpenInventory().getTopInventory());
        if(marked(player.getItemOnCursor()))player.setItemOnCursor(null);
    }
    private void refresh(Player player) {
        if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{
            if(plugin.isEnabled() && player.isOnline()){scrub(player);player.updateInventory();}
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent event) {
        // Also covers InventoryCreativeEvent (it inherits this event's handler
        // list); its proposed client stack is exposed as the cursor item.
        boolean blocked=menu.test(event.getView().getTopInventory()) || marked(event.getCurrentItem()) || marked(event.getCursor());
        if(event.getWhoClicked() instanceof Player player) {
            if(event.getHotbarButton()>=0)blocked|=marked(player.getInventory().getItem(event.getHotbarButton()));
            if(event.getClick()==ClickType.SWAP_OFFHAND)blocked|=marked(player.getInventory().getItemInOffHand());
            if(blocked){event.setCancelled(true);refresh(player);}
        }else if(blocked)event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void drag(InventoryDragEvent event) {
        if(menu.test(event.getView().getTopInventory()) || marked(event.getOldCursor()) || event.getNewItems().values().stream().anyMatch(this::marked)) {
            event.setCancelled(true);if(event.getWhoClicked() instanceof Player player)refresh(player);
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void open(InventoryOpenEvent event) {
        scrub(event.getInventory());if(event.getPlayer() instanceof Player player)scrub(player);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void close(InventoryCloseEvent event) {
        if(event.getPlayer() instanceof Player player){scrub(player);refresh(player);}
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void drop(PlayerDropItemEvent event) {
        if(marked(event.getItemDrop().getItemStack())){event.setCancelled(true);refresh(event.getPlayer());}
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void spawned(ItemSpawnEvent event) {
        if(marked(event.getEntity().getItemStack()))event.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void pickup(EntityPickupItemEvent event) {
        if(marked(event.getItem().getItemStack())){event.setCancelled(true);event.getItem().remove();}
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void move(InventoryMoveItemEvent event) {
        if(marked(event.getItem())) {
            event.setCancelled(true);
            if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{scrub(event.getSource());scrub(event.getDestination());});
        }
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void inventoryPickup(InventoryPickupItemEvent event) {
        if(marked(event.getItem().getItemStack())){event.setCancelled(true);event.getItem().remove();}
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void death(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::marked);scrub(event.getEntity());
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void join(PlayerJoinEvent event) {scrub(event.getPlayer());}
    @EventHandler(priority=EventPriority.HIGHEST) public void quit(PlayerQuitEvent event) {scrub(event.getPlayer());}
    @Override public void close() {
        HandlerList.unregisterAll(this);for(Player player:Bukkit.getOnlinePlayers())scrub(player);
    }
}
