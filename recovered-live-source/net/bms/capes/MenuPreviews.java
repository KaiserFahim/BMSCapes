/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import java.util.function.Predicate;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

public final class MenuPreviews
implements Listener,
AutoCloseable {
    private final JavaPlugin plugin;
    private final NamespacedKey marker;
    private final Predicate<Inventory> menu;

    public MenuPreviews(JavaPlugin javaPlugin, Predicate<Inventory> predicate) {
        this.plugin = javaPlugin;
        this.menu = predicate;
        this.marker = new NamespacedKey((Plugin)javaPlugin, "menu_preview");
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
    }

    public ItemStack icon(Material material, ItemStack itemStack, String string, List<String> list) {
        return MenuPreviews.icon(this.marker, material, itemStack, string, list);
    }

    static ItemStack icon(NamespacedKey namespacedKey, Material material, ItemStack itemStack, String string, List<String> list) {
        ItemStack itemStack2 = new ItemStack(Material.PAPER);
        Key key = itemStack == null ? null : (Key)itemStack.getData(DataComponentTypes.ITEM_MODEL);
        itemStack2.setData(DataComponentTypes.ITEM_MODEL, (Object)(key == null ? Key.key((String)material.getKey().toString()) : key));
        itemStack2.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, (Object)false);
        ItemMeta itemMeta = itemStack2.getItemMeta();
        itemMeta.setDisplayName(string);
        itemMeta.setLore(list);
        itemMeta.getPersistentDataContainer().set(namespacedKey, PersistentDataType.BYTE, (Object)1);
        itemStack2.setItemMeta(itemMeta);
        return itemStack2;
    }

    public boolean marked(ItemStack itemStack) {
        return MenuPreviews.marked(itemStack, this.marker);
    }

    static boolean marked(ItemStack itemStack, NamespacedKey namespacedKey) {
        return itemStack != null && !itemStack.getType().isAir() && itemStack.getPersistentDataContainer().has(namespacedKey, PersistentDataType.BYTE);
    }

    public void scrub(Inventory inventory) {
        if (inventory == null || this.menu.test(inventory)) {
            return;
        }
        for (int i = 0; i < inventory.getSize(); ++i) {
            if (!this.marked(inventory.getItem(i))) continue;
            inventory.setItem(i, null);
        }
    }

    public void scrub(Player player) {
        this.scrub((Inventory)player.getInventory());
        this.scrub(player.getOpenInventory().getTopInventory());
        if (this.marked(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        }
    }

    private void refresh(Player player) {
        if (this.plugin.isEnabled()) {
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                if (this.plugin.isEnabled() && player.isOnline()) {
                    this.scrub(player);
                    player.updateInventory();
                }
            });
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void click(InventoryClickEvent inventoryClickEvent) {
        boolean bl = this.menu.test(inventoryClickEvent.getView().getTopInventory()) || this.marked(inventoryClickEvent.getCurrentItem()) || this.marked(inventoryClickEvent.getCursor());
        HumanEntity humanEntity = inventoryClickEvent.getWhoClicked();
        if (humanEntity instanceof Player) {
            Player player = (Player)humanEntity;
            if (inventoryClickEvent.getHotbarButton() >= 0) {
                bl |= this.marked(player.getInventory().getItem(inventoryClickEvent.getHotbarButton()));
            }
            if (inventoryClickEvent.getClick() == ClickType.SWAP_OFFHAND) {
                bl |= this.marked(player.getInventory().getItemInOffHand());
            }
            if (bl) {
                inventoryClickEvent.setCancelled(true);
                this.refresh(player);
            }
        } else if (bl) {
            inventoryClickEvent.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent inventoryDragEvent) {
        if (this.menu.test(inventoryDragEvent.getView().getTopInventory()) || this.marked(inventoryDragEvent.getOldCursor()) || inventoryDragEvent.getNewItems().values().stream().anyMatch(this::marked)) {
            inventoryDragEvent.setCancelled(true);
            HumanEntity humanEntity = inventoryDragEvent.getWhoClicked();
            if (humanEntity instanceof Player) {
                Player player = (Player)humanEntity;
                this.refresh(player);
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void open(InventoryOpenEvent inventoryOpenEvent) {
        this.scrub(inventoryOpenEvent.getInventory());
        HumanEntity humanEntity = inventoryOpenEvent.getPlayer();
        if (humanEntity instanceof Player) {
            Player player = (Player)humanEntity;
            this.scrub(player);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void close(InventoryCloseEvent inventoryCloseEvent) {
        HumanEntity humanEntity = inventoryCloseEvent.getPlayer();
        if (humanEntity instanceof Player) {
            Player player = (Player)humanEntity;
            this.scrub(player);
            this.refresh(player);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void drop(PlayerDropItemEvent playerDropItemEvent) {
        if (this.marked(playerDropItemEvent.getItemDrop().getItemStack())) {
            playerDropItemEvent.setCancelled(true);
            this.refresh(playerDropItemEvent.getPlayer());
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void spawned(ItemSpawnEvent itemSpawnEvent) {
        if (this.marked(itemSpawnEvent.getEntity().getItemStack())) {
            itemSpawnEvent.setCancelled(true);
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void pickup(EntityPickupItemEvent entityPickupItemEvent) {
        if (this.marked(entityPickupItemEvent.getItem().getItemStack())) {
            entityPickupItemEvent.setCancelled(true);
            entityPickupItemEvent.getItem().remove();
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void move(InventoryMoveItemEvent inventoryMoveItemEvent) {
        if (this.marked(inventoryMoveItemEvent.getItem())) {
            inventoryMoveItemEvent.setCancelled(true);
            if (this.plugin.isEnabled()) {
                Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                    this.scrub(inventoryMoveItemEvent.getSource());
                    this.scrub(inventoryMoveItemEvent.getDestination());
                });
            }
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void inventoryPickup(InventoryPickupItemEvent inventoryPickupItemEvent) {
        if (this.marked(inventoryPickupItemEvent.getItem().getItemStack())) {
            inventoryPickupItemEvent.setCancelled(true);
            inventoryPickupItemEvent.getItem().remove();
        }
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void death(PlayerDeathEvent playerDeathEvent) {
        playerDeathEvent.getDrops().removeIf(this::marked);
        this.scrub(playerDeathEvent.getEntity());
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.scrub(playerJoinEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void quit(PlayerQuitEvent playerQuitEvent) {
        this.scrub(playerQuitEvent.getPlayer());
    }

    @Override
    public void close() {
        HandlerList.unregisterAll((Listener)this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.scrub(player);
        }
    }
}

