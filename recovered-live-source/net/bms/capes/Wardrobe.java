/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import dev.lone.itemsadder.api.CustomStack;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileAttribute;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import net.bms.capes.BackLogic;
import net.bms.capes.CapeLogic;
import net.bms.capes.CosmeticsConfigMigration;
import net.bms.capes.InventoryAppearances;
import net.bms.capes.MenuPreviewChecks;
import net.bms.capes.MenuPreviews;
import net.bms.capes.VisualOverlay;
import net.bms.capes.VisualOverlayChecks;
import net.bms.capes.WardrobeLogic;
import net.bms.capes.WingPose;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

public final class Wardrobe
implements Listener {
    private final JavaPlugin plugin;
    private final VisualOverlay overlay;
    private final MenuPreviews previews;
    private final Map<String, Skin> skins = new LinkedHashMap<String, Skin>();
    private final Map<UUID, Map<String, String>> selected = new HashMap<UUID, Map<String, String>>();
    private final Map<UUID, Map<String, String>> effective = new HashMap<UUID, Map<String, String>>();
    private final Map<UUID, BackLogic.Preferences> backSettings = new HashMap<UUID, BackLogic.Preferences>();
    private final Set<String> torsoOffhand = new HashSet<String>();
    private final Map<String, String> companionItems = new HashMap<String, String>();
    private final Set<String> companionToOwner = new HashSet<String>();
    private final Set<String> elytraAssets = new HashSet<String>();
    private final Map<String, ItemStack> templates = new HashMap<String, ItemStack>();
    private final Map<String, ItemModel> inventoryModels = new HashMap<String, ItemModel>();
    private final Set<String> warned = new HashSet<String>();
    private final Set<String> registeredPermissions = new HashSet<String>();
    private final Path playerFolder;
    private boolean enabled;
    private boolean nativeCapeReady;
    private InventoryAppearances inventoryAppearances;

    public Wardrobe(JavaPlugin javaPlugin) {
        this.plugin = javaPlugin;
        this.overlay = new VisualOverlay(new NamespacedKey((Plugin)javaPlugin, "skin_original"), new NamespacedKey((Plugin)javaPlugin, "skin_selection"), string -> javaPlugin.getLogger().warning((String)string));
        this.previews = new MenuPreviews(javaPlugin, inventory -> inventory.getHolder() instanceof Menu);
        this.playerFolder = javaPlugin.getDataFolder().toPath().resolve("players");
        try {
            this.inventoryAppearances = new InventoryAppearances(javaPlugin);
        }
        catch (LinkageError | ReflectiveOperationException | RuntimeException throwable) {
            javaPlugin.getLogger().log(Level.SEVERE, "Inventory appearance previews unavailable; equipped cosmetics remain available. Check Java26.2/PacketEvents2.13.", throwable);
        }
        javaPlugin.getServer().getPluginManager().registerEvents((Listener)this, (Plugin)javaPlugin);
        this.reload();
    }

    public void reload() {
        Object object;
        Object object2;
        Player player22;
        for (Player player22 : Bukkit.getOnlinePlayers()) {
            this.clean((Inventory)player22.getInventory());
        }
        this.skins.clear();
        this.templates.clear();
        this.inventoryModels.clear();
        this.warned.clear();
        this.effective.clear();
        this.torsoOffhand.clear();
        this.companionItems.clear();
        this.companionToOwner.clear();
        Path path = this.plugin.getDataFolder().toPath().resolve("cosmetics.yml");
        if (!Files.exists(path, new LinkOption[0])) {
            this.plugin.saveResource("cosmetics.yml", false);
        }
        if ((player22 = YamlConfiguration.loadConfiguration((File)path.toFile())).getInt("schema-version", 1) < 6) {
            try {
                object2 = this.plugin.getResource("cosmetics.yml");
                try {
                    if (object2 != null && CosmeticsConfigMigration.apply((YamlConfiguration)player22, (YamlConfiguration)(object = YamlConfiguration.loadConfiguration((Reader)new InputStreamReader((InputStream)object2, StandardCharsets.UTF_8))))) {
                        player22.save(path.toFile());
                    }
                }
                finally {
                    if (object2 != null) {
                        ((InputStream)object2).close();
                    }
                }
            }
            catch (IOException iOException) {
                this.plugin.getLogger().log(Level.WARNING, "Could not save expanded cosmetics definitions", iOException);
            }
        }
        this.elytraAssets.clear();
        object2 = player22.getStringList("elytra-assets").iterator();
        while (object2.hasNext()) {
            object = (String)object2.next();
            if (!((String)object).matches("[a-z0-9_]+:[a-z0-9_]+")) continue;
            this.elytraAssets.add((String)object);
        }
        this.enabled = player22.getBoolean("enabled", true);
        if (this.inventoryAppearances != null) {
            this.inventoryAppearances.enabled(this.plugin.getConfig().getBoolean("inventory-appearance.enabled", true));
        }
        if ((object2 = player22.getConfigurationSection("sets")) != null) {
            for (Object object3 : object2.getKeys(false)) {
                String string;
                Back back;
                String string22;
                ConfigurationSection object4 = object2.getConfigurationSection((String)object3);
                if (object4 == null || !object4.getBoolean("enabled", true) || !WardrobeLogic.validId(object3)) continue;
                LinkedHashMap linkedHashMap = new LinkedHashMap();
                for (String string22 : WardrobeLogic.PARTS) {
                    String string3 = object4.getString("items." + string22, "");
                    if (!string3.matches("[a-z0-9_]+:[a-z0-9_]+")) continue;
                    linkedHashMap.put(string22, string3);
                }
                if (linkedHashMap.isEmpty()) continue;
                ConfigurationSection configurationSection = object4.getConfigurationSection("back");
                string22 = configurationSection == null ? "offhand" : configurationSection.getString("attachment", "offhand");
                boolean bl = string22.equalsIgnoreCase("torso");
                Back back2 = linkedHashMap.containsKey("wings") ? new Back((String)linkedHashMap.get("wings"), this.num(configurationSection, "scale", 1.0, 0.1, 3.0), this.num(configurationSection, "height", 1.4, 0.2, 2.5), this.num(configurationSection, "crouching-height", 1.15, 0.2, 2.5), this.num(configurationSection, "back-offset", 0.2, 0.0, 1.0), configurationSection != null && configurationSection.getBoolean("sway", false), string22.equalsIgnoreCase("fixed") || bl ? null : new WingPose.Settings(this.num(configurationSection, "reference.scale", 1.0, 0.1, 3.0), this.num(configurationSection, "reference.offset-x", 0.0, -2.0, 2.0), this.num(configurationSection, "reference.offset-y", 0.0, -2.0, 2.0), this.num(configurationSection, "reference.offset-z", 0.0, -2.0, 2.0))) : (back = null);
                if (back != null && bl) {
                    this.torsoOffhand.add(back.item);
                    string = configurationSection.getString("companion-item", "");
                    if (string.matches("[a-z0-9_]+:[a-z0-9_]+")) {
                        this.companionItems.put(back.item, string);
                    }
                    if (configurationSection.getBoolean("companion-show-to-owner", false)) {
                        this.companionToOwner.add(back.item);
                    }
                }
                if (!(string = object4.getString("ornament-model", "")).matches("[a-z0-9_]+:[a-z0-9_]+")) {
                    string = null;
                }
                this.skins.put((String)object3, new Skin((String)object3, object4.getString("name", object3), Map.copyOf(linkedHashMap), back, string));
                LinkedHashMap<String, Boolean> linkedHashMap2 = new LinkedHashMap<String, Boolean>();
                for (String string4 : linkedHashMap.keySet()) {
                    String string5 = WardrobeLogic.permission(object3, string4);
                    this.register(string5, Map.of());
                    linkedHashMap2.put(string5, true);
                }
                this.register("bms.cosmetics." + object3 + ".all", linkedHashMap2);
                this.register("bms.cosmetics." + object3 + ".*", linkedHashMap2);
            }
        }
        object = new LinkedHashMap();
        for (Skin skin : this.skins.values()) {
            for (String string : skin.items.keySet()) {
                object.put(WardrobeLogic.permission(skin.id, string), true);
            }
        }
        this.register("bms.cosmetics.*", (Map<String, Boolean>)object);
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.recalculatePermissions();
        }
        if (this.enabled) {
            try {
                this.plugin.getLogger().info(VisualOverlayChecks.run(this.overlay));
                this.plugin.getLogger().info(MenuPreviewChecks.run());
            }
            catch (AssertionError | LinkageError | RuntimeException object6) {
                this.enabled = false;
                this.plugin.getLogger().log(Level.SEVERE, "Armor wardrobe disabled: 26.2 visual-component self-test failed. Original cape mappings remain available.", (Throwable)object6);
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            this.tick(player);
            player.updateInventory();
        }
    }

    private void register(String string, Map<String, Boolean> map) {
        PluginManager pluginManager = Bukkit.getPluginManager();
        Permission permission = pluginManager.getPermission(string);
        if (permission == null) {
            pluginManager.addPermission(new Permission(string, PermissionDefault.FALSE, map));
            this.registeredPermissions.add(string);
        } else if (this.registeredPermissions.contains(string)) {
            permission.getChildren().clear();
            permission.getChildren().putAll(map);
            permission.recalculatePermissibles();
        }
    }

    private float num(ConfigurationSection configurationSection, String string, double d, double d2, double d3) {
        return (float)CapeLogic.bounded(configurationSection == null ? d : configurationSection.getDouble(string, d), d, d2, d3);
    }

    private Map<String, String> preferences(Player player) {
        return this.selected.computeIfAbsent(player.getUniqueId(), uUID -> {
            YamlConfiguration yamlConfiguration = YamlConfiguration.loadConfiguration((File)this.playerFolder.resolve(String.valueOf(uUID) + ".yml").toFile());
            boolean bl = yamlConfiguration.getBoolean("show-back-cosmetics", true);
            this.backSettings.put((UUID)uUID, new BackLogic.Preferences(yamlConfiguration.getBoolean("back.armor-capes", bl), yamlConfiguration.getBoolean("back.cosmetic-wings", bl), BackLogic.NativeMode.parse(yamlConfiguration.getString("back.minecraft-cape", "AUTO"))));
            LinkedHashMap<String, String> linkedHashMap = new LinkedHashMap<String, String>();
            for (String string : WardrobeLogic.PARTS) {
                String string2 = yamlConfiguration.getString("selected." + string);
                if (!WardrobeLogic.validId(string2)) continue;
                linkedHashMap.put(string, string2);
            }
            return linkedHashMap;
        });
    }

    private void save(Player player) {
        YamlConfiguration yamlConfiguration = new YamlConfiguration();
        this.preferences(player).forEach((string, string2) -> yamlConfiguration.set("selected." + string, string2));
        BackLogic.Preferences preferences = this.backPreferences(player);
        yamlConfiguration.set("back.armor-capes", (Object)preferences.armor());
        yamlConfiguration.set("back.cosmetic-wings", (Object)preferences.cosmetic());
        yamlConfiguration.set("back.minecraft-cape", (Object)preferences.minecraft().name());
        Path path = this.playerFolder.resolve(String.valueOf(player.getUniqueId()) + ".yml");
        Path path2 = this.playerFolder.resolve(String.valueOf(player.getUniqueId()) + ".tmp");
        try {
            Files.createDirectories(this.playerFolder, new FileAttribute[0]);
            Files.writeString(path2, (CharSequence)yamlConfiguration.saveToString(), new OpenOption[0]);
            try {
                Files.move(path2, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
            catch (AtomicMoveNotSupportedException atomicMoveNotSupportedException) {
                Files.move(path2, path, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        catch (IOException iOException) {
            this.plugin.getLogger().log(Level.SEVERE, "Could not save cosmetic selections for " + String.valueOf(player.getUniqueId()), iOException);
            player.sendMessage(String.valueOf(ChatColor.RED) + "Could not save your selection. Tell a server admin.");
        }
    }

    private ItemStack template(String string) {
        if (string == null) {
            return null;
        }
        ItemStack itemStack = this.templates.get(string);
        if (itemStack != null) {
            return itemStack;
        }
        if (this.elytraAssets.contains(string)) {
            ItemStack itemStack2 = new ItemStack(Material.ELYTRA);
            itemStack2.setData(DataComponentTypes.EQUIPPABLE, (Object)((Equippable)((Equippable.Builder)((Equippable)itemStack2.getData(DataComponentTypes.EQUIPPABLE)).toBuilder()).assetId(Key.key((String)string)).build()));
            itemStack2.setData(DataComponentTypes.ITEM_MODEL, (Object)Key.key((String)string));
            this.templates.put(string, itemStack2);
            return itemStack2;
        }
        CustomStack customStack = CustomStack.getInstance((String)string);
        if (customStack == null) {
            if (this.warned.add(string)) {
                this.plugin.getLogger().warning("Cosmetic item not registered: " + string);
            }
            return null;
        }
        ItemStack itemStack3 = customStack.getItemStack().clone();
        itemStack3.setAmount(1);
        this.templates.put(string, itemStack3);
        return itemStack3;
    }

    private boolean visible(Player player) {
        return this.enabled && player.isOnline() && !player.isDead() && !player.isInvisible() && player.getGameMode() != GameMode.SPECTATOR;
    }

    private ItemModel inventoryModel(String string) {
        if (string == null) {
            return null;
        }
        ItemModel itemModel = this.inventoryModels.get(string);
        if (itemModel != null) {
            return itemModel;
        }
        ItemStack itemStack = this.template(string);
        if (itemStack == null) {
            return null;
        }
        ItemModel itemModel2 = SpigotConversionUtil.fromBukkitItemStack((ItemStack)itemStack).getComponent(ComponentTypes.ITEM_MODEL).orElse(null);
        if (itemModel2 != null) {
            this.inventoryModels.put(string, new ItemModel(itemModel2.getModelLocation()));
        }
        return itemModel2;
    }

    public void tick(Player player) {
        ItemModel itemModel;
        Object object;
        Object object2;
        this.previews.scrub(player);
        Map map = this.enabled && player.isOnline() ? WardrobeLogic.allowed(this.preferences(player), this.skins.keySet(), arg_0 -> ((Player)player).hasPermission(arg_0)) : Map.of();
        Map map2 = this.visible(player) ? map : Map.of();
        this.effective.put(player.getUniqueId(), map2);
        if (this.inventoryAppearances != null) {
            object2 = new LinkedHashMap();
            for (Map.Entry object3 : map.entrySet()) {
                object = this.skins.get(object3.getValue());
                if (object == null || ((String)object3.getKey()).equals("wings") || (itemModel = this.inventoryModel(object.items.get(object3.getKey()))) == null) continue;
                object2.put((String)object3.getKey(), itemModel);
            }
            this.inventoryAppearances.context(player.getUniqueId(), player.getOpenInventory().getTopInventory().getHolder() instanceof Menu ? player.getOpenInventory().getTopInventory().getSize() : 0);
            if (this.inventoryAppearances.publish(player, (Map<String, ItemModel>)object2)) {
                player.updateInventory();
            }
        }
        object2 = player.getInventory();
        for (int i = 0; i < object2.getSize(); ++i) {
            String string;
            Skin skin;
            boolean bl;
            EquipmentSlot equipmentSlot = Wardrobe.slotAt(i);
            object = object2.getItem(i);
            String string2 = equipmentSlot == EquipmentSlot.CHEST && object != null && object.getType() == Material.ELYTRA ? "elytra" : this.partFor(equipmentSlot);
            boolean bl2 = bl = i == object2.getHeldItemSlot() || i == 40;
            if (string2 == null && bl && object != null) {
                string2 = WardrobeLogic.heldKind(object.getType().name());
            }
            if (Objects.equals(object, itemModel = (skin = this.skins.get(string = string2 == null ? null : (String)map2.get(string2))) != null ? (bl ? this.overlay.applyHeld((ItemStack)object, this.template(skin.items.get(string2)), string2, string + ":" + string2) : this.overlay.apply((ItemStack)object, this.template(skin.items.get(string2)), equipmentSlot, string + ":" + string2)) : this.overlay.restore((ItemStack)object))) continue;
            object2.setItem(i, (ItemStack)itemModel);
        }
        if (this.overlay.tagged(player.getItemOnCursor())) {
            player.setItemOnCursor(this.overlay.restore(player.getItemOnCursor()));
        }
    }

    static EquipmentSlot slotAt(int n) {
        return switch (n) {
            case 39 -> EquipmentSlot.HEAD;
            case 38 -> EquipmentSlot.CHEST;
            case 37 -> EquipmentSlot.LEGS;
            case 36 -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    private String partFor(EquipmentSlot equipmentSlot) {
        if (equipmentSlot == null) {
            return null;
        }
        return switch (equipmentSlot) {
            case EquipmentSlot.HEAD -> "helmet";
            case EquipmentSlot.CHEST -> "chestplate";
            case EquipmentSlot.LEGS -> "leggings";
            case EquipmentSlot.FEET -> "boots";
            default -> null;
        };
    }

    public String ornament(Player player) {
        if (!this.visible(player)) {
            return null;
        }
        ItemStack itemStack = player.getInventory().getChestplate();
        if (itemStack == null || !itemStack.getType().name().endsWith("_CHESTPLATE")) {
            return null;
        }
        Skin skin = this.skins.get(this.effective.getOrDefault(player.getUniqueId(), Map.of()).get("chestplate"));
        return skin == null ? null : skin.ornament;
    }

    public Back back(Player player) {
        if (!this.backPreferences(player).cosmetic()) {
            return null;
        }
        Map map = this.effective.getOrDefault(player.getUniqueId(), Map.of());
        Skin skin = this.skins.get(map.get("wings"));
        return skin == null ? null : skin.back;
    }

    public String physicalOffhandWing(Player player) {
        ItemStack itemStack = player.getInventory().getItemInOffHand();
        if (itemStack.getType().isAir()) {
            return null;
        }
        CustomStack customStack = CustomStack.byItemStack((ItemStack)itemStack);
        if (customStack == null) {
            return null;
        }
        String string = customStack.getNamespacedID();
        for (Skin skin : this.skins.values()) {
            if (skin.back == null || !skin.back.item.equals(string)) continue;
            return string;
        }
        return null;
    }

    public Back physicalTorsoBack(Player player) {
        String string = this.physicalOffhandWing(player);
        if (string == null || !this.torsoOffhand.contains(string) || !this.backPreferences(player).cosmetic()) {
            return null;
        }
        for (Skin skin : this.skins.values()) {
            if (skin.back == null || !skin.back.item.equals(string)) continue;
            return skin.back;
        }
        return null;
    }

    public String companionItem(String string) {
        return this.companionItems.get(string);
    }

    public boolean companionToOwner(String string) {
        return this.companionToOwner.contains(string);
    }

    public boolean hasSelectedChest(Player player) {
        return this.effective.getOrDefault(player.getUniqueId(), Map.of()).containsKey("chestplate");
    }

    public BackLogic.Preferences backPreferences(Player player) {
        this.preferences(player);
        return this.backSettings.getOrDefault(player.getUniqueId(), new BackLogic.Preferences(true, true, BackLogic.NativeMode.AUTO));
    }

    public boolean armorCapes(Player player) {
        return this.backPreferences(player).armor();
    }

    public String armorModel(Player player, String string) {
        Skin skin = this.skins.get(this.effective.getOrDefault(player.getUniqueId(), Map.of()).get(string));
        return skin == null ? null : skin.items().get(string);
    }

    public BackLogic.NativeMode minecraftCape(Player player) {
        return this.backPreferences(player).minecraft();
    }

    public void nativeCapeReady(boolean bl) {
        this.nativeCapeReady = bl;
    }

    public boolean backCommand(CommandSender commandSender, String string) {
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Players: /bmscapes on, off or toggle.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!player.hasPermission("bms.capes.toggle")) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "You do not have permission to change cape visibility.");
            return true;
        }
        BackLogic.Preferences preferences = this.backPreferences(player);
        boolean bl = WardrobeLogic.backChoice(preferences.armor() || preferences.cosmetic(), string);
        this.backSettings.put(player.getUniqueId(), new BackLogic.Preferences(bl, bl, preferences.minecraft()));
        this.save(player);
        player.sendMessage(String.valueOf(ChatColor.GREEN) + (bl ? "Your BMS capes and wings are now shown." : "Your BMS capes and wings are now hidden. Your selections are saved."));
        return true;
    }

    public boolean capeControl(CommandSender commandSender, String string, String string2) {
        BackLogic.Preferences preferences;
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Players: /bmscapes [armor|cosmetics|minecraft] [on|off|toggle|auto]");
            return true;
        }
        Player player = (Player)commandSender;
        if (!player.hasPermission("bms.capes.toggle")) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "You do not have permission to change your capes.");
            return true;
        }
        if (string.equalsIgnoreCase("minecraft") && !this.nativeCapeReady) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "Minecraft cape control is unavailable. Ask staff to check /bmscapes status and the startup log.");
            return true;
        }
        BackLogic.Preferences preferences2 = this.backPreferences(player);
        try {
            preferences = switch (string.toLowerCase(Locale.ROOT)) {
                case "armor" -> new BackLogic.Preferences(WardrobeLogic.backChoice(preferences2.armor(), string2), preferences2.cosmetic(), preferences2.minecraft());
                case "cosmetics" -> new BackLogic.Preferences(preferences2.armor(), WardrobeLogic.backChoice(preferences2.cosmetic(), string2), preferences2.minecraft());
                case "minecraft" -> {
                    if (!List.of("auto", "on", "off").contains(string2.toLowerCase(Locale.ROOT))) {
                        throw new IllegalArgumentException();
                    }
                    yield new BackLogic.Preferences(preferences2.armor(), preferences2.cosmetic(), BackLogic.NativeMode.parse(string2));
                }
                default -> throw new IllegalArgumentException();
            };
        }
        catch (IllegalArgumentException illegalArgumentException) {
            player.sendMessage("/bmscapes armor|cosmetics on|off|toggle; /bmscapes minecraft auto|on|off");
            return true;
        }
        this.backSettings.put(player.getUniqueId(), preferences);
        this.save(player);
        player.sendMessage(String.valueOf(ChatColor.GREEN) + "Cape preference saved. Custom back pieces take priority over your Minecraft cape.");
        return true;
    }

    public void close() {
        this.enabled = false;
        if (this.inventoryAppearances != null) {
            this.inventoryAppearances.close();
            this.inventoryAppearances = null;
        }
        for (Player object : Bukkit.getOnlinePlayers()) {
            this.clean((Inventory)object.getInventory());
            if (!(object.getOpenInventory().getTopInventory().getHolder() instanceof Menu)) continue;
            object.closeInventory();
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.updateInventory();
        }
        this.previews.close();
        this.effective.clear();
        this.templates.clear();
        this.inventoryModels.clear();
        for (String string : this.registeredPermissions) {
            Bukkit.getPluginManager().removePermission(string);
        }
        this.registeredPermissions.clear();
    }

    private void clean(Inventory inventory) {
        for (int i = 0; i < inventory.getSize(); ++i) {
            ItemStack itemStack = inventory.getItem(i);
            if (!this.overlay.tagged(itemStack)) continue;
            inventory.setItem(i, this.overlay.restore(itemStack));
        }
    }

    private void refresh(Player player) {
        if (this.plugin.isEnabled()) {
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                if (this.plugin.isEnabled() && player.isOnline()) {
                    this.tick(player);
                }
            });
        }
    }

    private void set(Player player, String string, String string2) {
        Skin skin;
        block7: {
            block6: {
                skin = this.skins.get(string);
                if (skin == null || !skin.items.containsKey(string2)) break block6;
                if (WardrobeLogic.canWear(string, string2, arg_0 -> ((Player)player).hasPermission(arg_0))) break block7;
            }
            player.sendMessage(String.valueOf(ChatColor.RED) + "You have not unlocked that cosmetic piece.");
            return;
        }
        if (this.template(skin.items.get(string2)) == null) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "That cosmetic is unavailable. Ask staff to check ItemsAdder content.");
            return;
        }
        Map<String, String> map = this.preferences(player);
        if (string.equals(map.get(string2))) {
            map.remove(string2);
        } else {
            map.put(string2, string);
        }
        this.save(player);
        this.tick(player);
    }

    public boolean command(CommandSender commandSender, String[] stringArray) {
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("reload")) {
            if (!commandSender.hasPermission("bms.cosmetics.admin")) {
                commandSender.sendMessage("You do not have permission.");
                return true;
            }
            this.reload();
            commandSender.sendMessage("BMS cosmetics reloaded; selections and unlocks refresh automatically.");
            return true;
        }
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("selftest")) {
            if (!commandSender.hasPermission("bms.cosmetics.admin")) {
                commandSender.sendMessage("You do not have permission.");
                return true;
            }
            try {
                commandSender.sendMessage(VisualOverlayChecks.run(this.overlay));
                commandSender.sendMessage(MenuPreviewChecks.run());
                if (this.inventoryAppearances != null) {
                    commandSender.sendMessage(this.inventoryAppearances.selftest());
                } else {
                    commandSender.sendMessage("Inventory appearance previews unavailable; see startup errors.");
                }
            }
            catch (AssertionError | RuntimeException object) {
                this.plugin.getLogger().log(Level.SEVERE, "Cosmetic self-test failed", (Throwable)object);
                commandSender.sendMessage("Cosmetic self-test FAILED; see console.");
            }
            return true;
        }
        if (!(commandSender instanceof Player)) {
            commandSender.sendMessage("Players: /bmscosmetics. Admin: /bmscosmetics reload or selftest.");
            return true;
        }
        Player player = (Player)commandSender;
        if (!player.hasPermission("bms.cosmetics.menu")) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "You do not have permission to open cosmetics.");
            return true;
        }
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("clear")) {
            this.preferences(player).clear();
            this.save(player);
            this.tick(player);
            player.sendMessage(String.valueOf(ChatColor.GREEN) + "Cosmetics removed. Your unlocks remain.");
            return true;
        }
        if (!this.enabled) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "Cosmetics are unavailable. Ask staff to check the console.");
            return true;
        }
        this.main(player, 0);
        return true;
    }

    private ItemStack icon(Material material, String string, String string2, List<String> list) {
        return this.previews.icon(material, this.template(string), string2, list);
    }

    private Menu menu(Player player, String string) {
        Menu menu = new Menu(player.getUniqueId());
        menu.inventory = Bukkit.createInventory((InventoryHolder)menu, (int)54, (String)string);
        return menu;
    }

    private void button(Menu menu, int n, ItemStack itemStack, Action action) {
        menu.inventory.setItem(n, itemStack);
        menu.actions.put(n, action);
    }

    private void backButton(Player player, Menu menu, String string, int n) {
        this.button(menu, 47, this.icon(Material.LEVER, null, String.valueOf(ChatColor.AQUA) + "Cape and wing settings", List.of(String.valueOf(ChatColor.GRAY) + "Choose armor capes, cosmetic wings,", String.valueOf(ChatColor.GRAY) + "and Minecraft cape visibility.")), new Action("visibility", string, "", n));
    }

    public void capeMenu(Player player) {
        if (!player.hasPermission("bms.capes.toggle")) {
            player.sendMessage(String.valueOf(ChatColor.RED) + "You do not have permission to change your capes.");
            return;
        }
        Menu menu = new Menu(player.getUniqueId(), true);
        menu.inventory = Bukkit.createInventory((InventoryHolder)menu, (int)27, (String)"BMS Cape Settings");
        BackLogic.Preferences preferences = this.backPreferences(player);
        this.button(menu, 10, this.icon(Material.NETHERITE_CHESTPLATE, null, String.valueOf(preferences.armor() ? ChatColor.GREEN : ChatColor.RED) + "Armor capes: " + (preferences.armor() ? "ON" : "OFF"), List.of(String.valueOf(ChatColor.GRAY) + "Dragonslayer, Dark Lord and Hero", String.valueOf(ChatColor.YELLOW) + "Click to toggle")), new Action("armor-toggle", "", "", 0));
        this.button(menu, 13, this.icon(Material.FEATHER, null, String.valueOf(preferences.cosmetic() ? ChatColor.GREEN : ChatColor.RED) + "Cosmetic wings: " + (preferences.cosmetic() ? "ON" : "OFF"), List.of(String.valueOf(ChatColor.GRAY) + "Shows your selected, unlocked wings.", String.valueOf(ChatColor.YELLOW) + "Click to toggle")), new Action("cosmetic-toggle", "", "", 0));
        this.button(menu, 16, this.icon(Material.LEATHER_CHESTPLATE, null, String.valueOf(this.nativeCapeReady ? ChatColor.AQUA : ChatColor.RED) + "Minecraft cape: " + String.valueOf(this.nativeCapeReady ? preferences.minecraft() : "UNAVAILABLE"), List.of(String.valueOf(ChatColor.GRAY) + "AUTO: your normal cape when no custom", String.valueOf(ChatColor.GRAY) + "back piece is actually visible.", String.valueOf(ChatColor.GRAY) + "ON: allow normal cape; OFF: hide it.", String.valueOf(ChatColor.GRAY) + "Custom wings/capes always take priority.", String.valueOf(ChatColor.YELLOW) + "Click to cycle AUTO / ON / OFF")), new Action("minecraft-cycle", "", "", 0));
        this.button(menu, 22, this.icon(Material.BARRIER, null, String.valueOf(ChatColor.RED) + "Close", List.of()), new Action("close", "", "", 0));
        player.openInventory(menu.inventory);
    }

    public void main(Player player, int n) {
        ArrayList<Skin> arrayList = new ArrayList<Skin>(this.skins.values());
        int n2 = WardrobeLogic.page(n, arrayList.size(), 36);
        Menu menu = this.menu(player, "BMS Cosmetics | " + (n2 + 1));
        menu.inventory.setItem(4, this.icon(Material.NETHERITE_CHESTPLATE, null, String.valueOf(ChatColor.AQUA) + "Your cosmetics", List.of(String.valueOf(ChatColor.GRAY) + "Unlock pieces from crates, then select them.", String.valueOf(ChatColor.GRAY) + "Appearance only; your real gear keeps its stats.")));
        for (int i = n2 * 36; i < Math.min(arrayList.size(), (n2 + 1) * 36); ++i) {
            Skin skin = arrayList.get(i);
            long l = skin.items.keySet().stream().filter(string -> WardrobeLogic.canWear(skin.id, string, arg_0 -> ((Player)player).hasPermission(arg_0))).count();
            this.button(menu, 9 + i % 36, this.icon(skin.items.containsKey("elytra") ? Material.ELYTRA : Material.LEATHER_CHESTPLATE, skin.items.getOrDefault("chestplate", skin.items.get("elytra")), String.valueOf(ChatColor.GOLD) + skin.name, List.of(String.valueOf(ChatColor.GRAY) + "Unlocked: " + l + "/" + skin.items.size(), String.valueOf(ChatColor.YELLOW) + "Click to select individual pieces")), new Action("set", skin.id, "", 0));
        }
        if (n2 > 0) {
            this.button(menu, 45, this.icon(Material.ARROW, null, "Previous", List.of()), new Action("main", "", "", n2 - 1));
        }
        this.button(menu, 49, this.icon(Material.BARRIER, null, String.valueOf(ChatColor.RED) + "Remove all cosmetics", List.of(String.valueOf(ChatColor.GRAY) + "You keep all your unlocks.")), new Action("clear", "", "", 0));
        if ((n2 + 1) * 36 < arrayList.size()) {
            this.button(menu, 53, this.icon(Material.ARROW, null, "Next", List.of()), new Action("main", "", "", n2 + 1));
        }
        this.backButton(player, menu, "", n2);
        player.openInventory(menu.inventory);
    }

    private void details(Player player, String string) {
        Skin skin = this.skins.get(string);
        if (skin == null) {
            this.main(player, 0);
            return;
        }
        Menu menu = this.menu(player, "BMS | " + skin.name);
        int n = 0;
        for (String string2 : WardrobeLogic.PARTS) {
            int n2 = 9 + n++;
            if (!skin.items.containsKey(string2)) continue;
            boolean bl = WardrobeLogic.canWear(string, string2, arg_0 -> ((Player)player).hasPermission(arg_0));
            boolean bl2 = string.equals(this.preferences(player).get(string2));
            ArrayList<String> arrayList = new ArrayList<String>();
            arrayList.add(bl ? String.valueOf(ChatColor.GREEN) + "Unlocked" : String.valueOf(ChatColor.RED) + "Locked \u2014 unlock from a crate");
            if (bl2) {
                arrayList.add(String.valueOf(ChatColor.AQUA) + "Selected");
            }
            if (bl) {
                arrayList.add(String.valueOf(ChatColor.YELLOW) + (bl2 ? "Click to remove" : "Click to select"));
            }
            arrayList.add(String.valueOf(ChatColor.DARK_GRAY) + "Appearance only; no stats or enchantments.");
            if (!string2.equals("wings")) {
                arrayList.add(String.valueOf(ChatColor.GRAY) + (this.inventoryAppearances != null && this.inventoryAppearances.enabled() ? "Shown on matching inventory/container items." : (Set.of("helmet", "chestplate", "leggings", "boots").contains(string2) ? "Appears while wearing armor in this slot." : "Appears while holding a matching item.")));
            }
            String string3 = string2.equals("fishingrod") ? "Fishing Rod" : string2.substring(0, 1).toUpperCase() + string2.substring(1);
            this.button(menu, n2, this.icon(Material.PAPER, skin.items.get(string2), String.valueOf(bl ? ChatColor.GREEN : ChatColor.RED) + string3, arrayList), new Action("piece", string, string2, 0));
        }
        this.button(menu, 31, this.icon(Material.ARMOR_STAND, null, String.valueOf(ChatColor.AQUA) + "Equip unlocked pieces", List.of(String.valueOf(ChatColor.GRAY) + "Only pieces you own will be selected.")), new Action("owned", string, "", 0));
        this.button(menu, 45, this.icon(Material.ARROW, null, "All sets", List.of()), new Action("main", "", "", 0));
        this.button(menu, 49, this.icon(Material.BARRIER, null, String.valueOf(ChatColor.RED) + "Remove all cosmetics", List.of()), new Action("clear", "", "", 0));
        this.backButton(player, menu, string, 0);
        player.openInventory(menu.inventory);
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void click(InventoryClickEvent inventoryClickEvent) {
        Object object = inventoryClickEvent.getWhoClicked();
        if (!(object instanceof Player)) {
            return;
        }
        Player player = (Player)object;
        Object object2 = inventoryClickEvent.getView().getTopInventory().getHolder();
        if (object2 instanceof Menu) {
            object = (Menu)object2;
            inventoryClickEvent.setCancelled(true);
            if (!object.owner.equals(player.getUniqueId())) {
                return;
            }
            object2 = object.actions.get(inventoryClickEvent.getRawSlot());
            if (object2 == null) {
                return;
            }
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> this.lambda$click$0(player, (Menu)object, (Action)object2));
            return;
        }
        this.afterTransfer(player, inventoryClickEvent.getView().getTopInventory());
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void drag(InventoryDragEvent inventoryDragEvent) {
        if (inventoryDragEvent.getView().getTopInventory().getHolder() instanceof Menu) {
            inventoryDragEvent.setCancelled(true);
            return;
        }
        HumanEntity humanEntity = inventoryDragEvent.getWhoClicked();
        if (humanEntity instanceof Player) {
            Player player = (Player)humanEntity;
            this.afterTransfer(player, inventoryDragEvent.getView().getTopInventory());
        }
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void open(InventoryOpenEvent inventoryOpenEvent) {
        HumanEntity humanEntity;
        if (this.inventoryAppearances != null && (humanEntity = inventoryOpenEvent.getPlayer()) instanceof Player) {
            Player player = (Player)humanEntity;
            this.inventoryAppearances.context(player.getUniqueId(), inventoryOpenEvent.getInventory().getHolder() instanceof Menu ? inventoryOpenEvent.getInventory().getSize() : 0);
        }
        if (inventoryOpenEvent.getInventory().getHolder() instanceof Menu) {
            return;
        }
        if (!(inventoryOpenEvent.getInventory() instanceof PlayerInventory)) {
            this.clean(inventoryOpenEvent.getInventory());
        }
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void closeMenu(InventoryCloseEvent inventoryCloseEvent) {
        HumanEntity humanEntity = inventoryCloseEvent.getPlayer();
        if (humanEntity instanceof Player) {
            Player player = (Player)humanEntity;
            this.afterTransfer(player, inventoryCloseEvent.getInventory());
        }
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void drop(PlayerDropItemEvent playerDropItemEvent) {
        Item item = playerDropItemEvent.getItemDrop();
        if (this.overlay.tagged(item.getItemStack())) {
            item.setItemStack(this.overlay.restore(item.getItemStack()));
        }
        this.refresh(playerDropItemEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void spawned(ItemSpawnEvent itemSpawnEvent) {
        Item item = itemSpawnEvent.getEntity();
        if (this.overlay.tagged(item.getItemStack())) {
            item.setItemStack(this.overlay.restore(item.getItemStack()));
        }
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void pickup(EntityPickupItemEvent entityPickupItemEvent) {
        Item item = entityPickupItemEvent.getItem();
        if (this.overlay.tagged(item.getItemStack())) {
            item.setItemStack(this.overlay.restore(item.getItemStack()));
        }
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void move(InventoryMoveItemEvent inventoryMoveItemEvent) {
        if (this.overlay.tagged(inventoryMoveItemEvent.getItem())) {
            inventoryMoveItemEvent.setItem(this.overlay.restore(inventoryMoveItemEvent.getItem()));
        }
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void death(PlayerDeathEvent playerDeathEvent) {
        playerDeathEvent.getDrops().replaceAll(this.overlay::restore);
        this.clean((Inventory)playerDeathEvent.getEntity().getInventory());
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.clean((Inventory)playerJoinEvent.getPlayer().getInventory());
        this.refresh(playerJoinEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.LOWEST)
    public void quit(PlayerQuitEvent playerQuitEvent) {
        this.clean((Inventory)playerQuitEvent.getPlayer().getInventory());
        if (this.inventoryAppearances != null) {
            this.inventoryAppearances.forget(playerQuitEvent.getPlayer().getUniqueId());
        }
        this.selected.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.effective.remove(playerQuitEvent.getPlayer().getUniqueId());
        this.backSettings.remove(playerQuitEvent.getPlayer().getUniqueId());
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void respawn(PlayerRespawnEvent playerRespawnEvent) {
        this.refresh(playerRespawnEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void held(PlayerItemHeldEvent playerItemHeldEvent) {
        this.refresh(playerItemHeldEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void swap(PlayerSwapHandItemsEvent playerSwapHandItemsEvent) {
        this.refresh(playerSwapHandItemsEvent.getPlayer());
    }

    private void afterTransfer(Player player, Inventory inventory) {
        if (this.plugin.isEnabled()) {
            Bukkit.getScheduler().runTask((Plugin)this.plugin, () -> {
                if (!this.plugin.isEnabled()) {
                    return;
                }
                if (!(inventory instanceof PlayerInventory)) {
                    this.clean(inventory);
                }
                if (player.isOnline()) {
                    this.tick(player);
                }
            });
        }
    }

    public String inventoryAppearanceStatus() {
        return this.inventoryAppearances == null ? "unavailable; see startup errors" : (this.inventoryAppearances.enabled() ? "enabled: personal inventory/container previews" : "disabled: held/worn cosmetics only");
    }

    private /* synthetic */ void lambda$click$0(Player player, Menu menu, Action action) {
        if (!player.isOnline() || player.getOpenInventory().getTopInventory() != menu.inventory) {
            return;
        }
        if (menu.capeControls ? !player.hasPermission("bms.capes.toggle") : !this.enabled || !player.hasPermission("bms.cosmetics.menu")) {
            return;
        }
        switch (action.kind) {
            case "set": {
                this.details(player, action.set);
                break;
            }
            case "main": {
                this.main(player, action.page);
                break;
            }
            case "piece": {
                this.set(player, action.set, action.part);
                this.details(player, action.set);
                break;
            }
            case "owned": {
                Skin skin = this.skins.get(action.set);
                if (skin != null) {
                    for (String string : skin.items.keySet()) {
                        if (!WardrobeLogic.canWear(skin.id, string, arg_0 -> ((Player)player).hasPermission(arg_0)) || this.template(skin.items.get(string)) == null) continue;
                        this.preferences(player).put(string, skin.id);
                    }
                }
                this.save(player);
                this.tick(player);
                this.details(player, action.set);
                break;
            }
            case "clear": {
                this.preferences(player).clear();
                this.save(player);
                this.tick(player);
                this.main(player, 0);
                break;
            }
            case "visibility": {
                this.capeMenu(player);
                break;
            }
            case "armor-toggle": {
                this.capeControl((CommandSender)player, "armor", "toggle");
                this.capeMenu(player);
                break;
            }
            case "cosmetic-toggle": {
                this.capeControl((CommandSender)player, "cosmetics", "toggle");
                this.capeMenu(player);
                break;
            }
            case "minecraft-cycle": {
                this.capeControl((CommandSender)player, "minecraft", this.backPreferences(player).minecraft().next().name());
                this.capeMenu(player);
                break;
            }
            case "close": {
                player.closeInventory();
            }
        }
    }

    record Back(String item, float scale, float height, float crouch, float offset, boolean sway, WingPose.Settings reference) {
    }

    record Skin(String id, String name, Map<String, String> items, Back back, String ornament) {
    }

    private static final class Menu
    implements InventoryHolder {
        final UUID owner;
        final boolean capeControls;
        final Map<Integer, Action> actions = new HashMap<Integer, Action>();
        Inventory inventory;

        Menu(UUID uUID) {
            this(uUID, false);
        }

        Menu(UUID uUID, boolean bl) {
            this.owner = uUID;
            this.capeControls = bl;
        }

        public Inventory getInventory() {
            return this.inventory;
        }
    }

    record Action(String kind, String set, String part, int page) {
    }
}

