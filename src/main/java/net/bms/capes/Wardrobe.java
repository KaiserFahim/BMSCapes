package net.bms.capes;

import dev.lone.itemsadder.api.CustomStack;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemModel;
import com.github.retrooper.packetevents.protocol.component.ComponentTypes;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.permissions.*;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Level;

/** Configurable piece unlocks and persistent, reversible appearance selections. */
public final class Wardrobe implements Listener {
    record Skin(String id, String name, Map<String,String> items, Back back, String ornament) {}
    record Back(String item, float scale, float height, float crouch, float offset, boolean sway, WingPose.Settings reference) {}
    record Action(String kind, String set, String part, int page) {}
    private static final class Menu implements InventoryHolder {
        final UUID owner; final boolean capeControls; final Map<Integer,Action> actions=new HashMap<>(); Inventory inventory;
        Menu(UUID owner) {this(owner,false);}
        Menu(UUID owner,boolean capeControls) {this.owner=owner;this.capeControls=capeControls;}
        public Inventory getInventory() {return inventory;}
    }
    private final JavaPlugin plugin;
    private final VisualOverlay overlay;
    private final MenuPreviews previews;
    private final Map<String,Skin> skins=new LinkedHashMap<>();
    private final Map<UUID,Map<String,String>> selected=new HashMap<>();
    private final Map<UUID,Map<String,String>> effective=new HashMap<>();
    private final Map<UUID,BackLogic.Preferences> backSettings=new HashMap<>();
    private final Set<String> torsoOffhand=new HashSet<>();
    private final Map<String,String> companionItems=new HashMap<>();
    private final Set<String> companionToOwner=new HashSet<>();
    private final Set<String> elytraAssets=new HashSet<>();
    private final Map<String,ItemStack> templates=new HashMap<>();
    private final Map<String,ItemModel> inventoryModels=new HashMap<>();
    private final Set<String> warned=new HashSet<>();
    private final Set<String> registeredPermissions=new HashSet<>();
    private final Path playerFolder;
    private boolean enabled;
    private boolean nativeCapeReady;
    private InventoryAppearances inventoryAppearances;
    public Wardrobe(JavaPlugin plugin) {
        this.plugin=plugin;
        overlay=new VisualOverlay(new NamespacedKey(plugin,"skin_original"),new NamespacedKey(plugin,"skin_selection"),s->plugin.getLogger().warning(s));
        previews=new MenuPreviews(plugin,inventory->inventory.getHolder() instanceof Menu);
        playerFolder=plugin.getDataFolder().toPath().resolve("players");
        try {inventoryAppearances=new InventoryAppearances(plugin);}
        catch(ReflectiveOperationException|RuntimeException|LinkageError problem){plugin.getLogger().log(Level.SEVERE,"Inventory appearance previews unavailable; equipped cosmetics remain available. Check Java26.2/PacketEvents2.13.",problem);}
        plugin.getServer().getPluginManager().registerEvents(this,plugin);
        reload();
    }
    public void reload() {
        for(Player p:Bukkit.getOnlinePlayers())clean(p.getInventory());
        skins.clear();templates.clear();inventoryModels.clear();warned.clear();effective.clear();torsoOffhand.clear();companionItems.clear();companionToOwner.clear();
        Path file=plugin.getDataFolder().toPath().resolve("cosmetics.yml");
        if(!Files.exists(file))plugin.saveResource("cosmetics.yml",false);
        var config=YamlConfiguration.loadConfiguration(file.toFile());
        if(config.getInt("schema-version",1)<6) {
            try(var stream=plugin.getResource("cosmetics.yml")) {
                if(stream!=null) {
                    var defaults=YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8));
                    if(CosmeticsConfigMigration.apply(config,defaults))config.save(file.toFile());
                }
            }catch(IOException problem){plugin.getLogger().log(Level.WARNING,"Could not save expanded cosmetics definitions",problem);}
        }
        elytraAssets.clear();
        for(String asset:config.getStringList("elytra-assets"))if(asset.matches("[a-z0-9_]+:[a-z0-9_]+"))elytraAssets.add(asset);
        enabled=config.getBoolean("enabled",true);
        if(inventoryAppearances!=null)inventoryAppearances.enabled(plugin.getConfig().getBoolean("inventory-appearance.enabled",true));
        var sets=config.getConfigurationSection("sets");
        if(sets!=null)for(String id:sets.getKeys(false)) {
            var entry=sets.getConfigurationSection(id);
            if(entry==null || !entry.getBoolean("enabled",true) || !WardrobeLogic.validId(id))continue;
            Map<String,String> pieces=new LinkedHashMap<>();
            for(String part:WardrobeLogic.PARTS) {
                String item=entry.getString("items."+part,"");
                if(item.matches("[a-z0-9_]+:[a-z0-9_]+"))pieces.put(part,item);
            }
            if(pieces.isEmpty())continue;
            var back=entry.getConfigurationSection("back");
            String attachment=back==null?"offhand":back.getString("attachment","offhand");
            // "torso": a physical offhand item that BMSCapes draws on the torso
            // (metal-cape pose), instead of leaving it on the vanilla left arm.
            boolean torso=attachment.equalsIgnoreCase("torso");
            Back b=pieces.containsKey("wings")?new Back(pieces.get("wings"),num(back,"scale",1,.1,3),
                    num(back,"height",1.4,.2,2.5),num(back,"crouching-height",1.15,.2,2.5),num(back,"back-offset",.2,0,1),back!=null && back.getBoolean("sway",false),
                    attachment.equalsIgnoreCase("fixed") || torso?null:
                    new WingPose.Settings(num(back,"reference.scale",1,.1,3),num(back,"reference.offset-x",0,-2,2),num(back,"reference.offset-y",0,-2,2),num(back,"reference.offset-z",0,-2,2))):null;
            if(b!=null && torso) {
                torsoOffhand.add(b.item);
                // Optional rigid companion (e.g. pauldrons beside a swaying cape), same anchor.
                String companion=back.getString("companion-item","");
                if(companion.matches("[a-z0-9_]+:[a-z0-9_]+"))companionItems.put(b.item,companion);
                if(back.getBoolean("companion-show-to-owner",false))companionToOwner.add(b.item);
            }
            String ornament=entry.getString("ornament-model", "");
            if(!ornament.matches("[a-z0-9_]+:[a-z0-9_]+"))ornament=null;
            skins.put(id,new Skin(id,entry.getString("name",id),Map.copyOf(pieces),b,ornament));
            Map<String,Boolean> children=new LinkedHashMap<>();
            for(String part:pieces.keySet()) {
                String permission=WardrobeLogic.permission(id,part);register(permission,Map.of());children.put(permission,true);
            }
            register("bms.cosmetics."+id+".all",children);
            register("bms.cosmetics."+id+".*",children);
        }
        Map<String,Boolean> all=new LinkedHashMap<>();
        for(Skin skin:skins.values())for(String part:skin.items.keySet())all.put(WardrobeLogic.permission(skin.id,part),true);
        register("bms.cosmetics.*",all);
        for(Player p:Bukkit.getOnlinePlayers())p.recalculatePermissions();
        if(enabled) {
            try {plugin.getLogger().info(VisualOverlayChecks.run(overlay));plugin.getLogger().info(MenuPreviewChecks.run());}
            catch(RuntimeException|AssertionError|LinkageError problem) {
                enabled=false;
                plugin.getLogger().log(Level.SEVERE,"Armor wardrobe disabled: 26.2 visual-component self-test failed. Original cape mappings remain available.",problem);
            }
        }
        for(Player p:Bukkit.getOnlinePlayers()){tick(p);p.updateInventory();}
    }
    private void register(String name,Map<String,Boolean> children) {
        var manager=Bukkit.getPluginManager();
        Permission existing=manager.getPermission(name);
        if(existing==null){manager.addPermission(new Permission(name,PermissionDefault.FALSE,children));registeredPermissions.add(name);}
        else if(registeredPermissions.contains(name)){existing.getChildren().clear();existing.getChildren().putAll(children);existing.recalculatePermissibles();}
    }
    private float num(ConfigurationSection c,String name,double fallback,double min,double max) {
        return (float)CapeLogic.bounded(c==null?fallback:c.getDouble(name,fallback),fallback,min,max);
    }
    private Map<String,String> preferences(Player p) {
        return selected.computeIfAbsent(p.getUniqueId(),id->{
            var file=YamlConfiguration.loadConfiguration(playerFolder.resolve(id+".yml").toFile());
            boolean legacy=file.getBoolean("show-back-cosmetics",true);
            backSettings.put(id,new BackLogic.Preferences(file.getBoolean("back.armor-capes",legacy),file.getBoolean("back.cosmetic-wings",legacy),BackLogic.NativeMode.parse(file.getString("back.minecraft-cape","AUTO"))));
            Map<String,String> result=new LinkedHashMap<>();
            for(String part:WardrobeLogic.PARTS){String set=file.getString("selected."+part);if(WardrobeLogic.validId(set))result.put(part,set);}
            return result;
        });
    }
    private void save(Player p) {
        var file=new YamlConfiguration();preferences(p).forEach((part,set)->file.set("selected."+part,set));
        var back=backPreferences(p);
        file.set("back.armor-capes",back.armor());file.set("back.cosmetic-wings",back.cosmetic());file.set("back.minecraft-cape",back.minecraft().name());
        Path target=playerFolder.resolve(p.getUniqueId()+".yml"),temp=playerFolder.resolve(p.getUniqueId()+".tmp");
        try {
            Files.createDirectories(playerFolder);
            Files.writeString(temp,file.saveToString());
            try{Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING);}
        }catch(IOException ex){plugin.getLogger().log(Level.SEVERE,"Could not save cosmetic selections for "+p.getUniqueId(),ex);p.sendMessage(ChatColor.RED+"Could not save your selection. Tell a server admin.");}
    }
    private ItemStack template(String id) {
        if(id==null)return null;
        var cached=templates.get(id);if(cached!=null)return cached;
        if(elytraAssets.contains(id)) {
            var result=new ItemStack(Material.ELYTRA);
            result.setData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE,
                result.getData(io.papermc.paper.datacomponent.DataComponentTypes.EQUIPPABLE).toBuilder().assetId(net.kyori.adventure.key.Key.key(id)).build());
            result.setData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL,net.kyori.adventure.key.Key.key(id));
            templates.put(id,result);return result;
        }
        CustomStack custom=CustomStack.getInstance(id);
        if(custom==null){if(warned.add(id))plugin.getLogger().warning("Cosmetic item not registered: "+id);return null;}
        var result=custom.getItemStack().clone();result.setAmount(1);templates.put(id,result);return result;
    }
    private boolean visible(Player p) {
        return enabled && p.isOnline() && !p.isDead() && !p.isInvisible() && p.getGameMode()!=GameMode.SPECTATOR;
    }
    private ItemModel inventoryModel(String itemId) {
        if(itemId==null)return null;
        ItemModel cached=inventoryModels.get(itemId);if(cached!=null)return cached;
        ItemStack sample=template(itemId);if(sample==null)return null;
        ItemModel model=SpigotConversionUtil.fromBukkitItemStack(sample).getComponent(ComponentTypes.ITEM_MODEL).orElse(null);
        if(model!=null)inventoryModels.put(itemId,new ItemModel(model.getModelLocation()));
        return model;
    }
    public void tick(Player p) {
        previews.scrub(p);
        Map<String,String> unlocked=enabled && p.isOnline()?WardrobeLogic.allowed(preferences(p),skins.keySet(),p::hasPermission):Map.of();
        Map<String,String> allowed=visible(p)?unlocked:Map.of();
        effective.put(p.getUniqueId(),allowed);
        if(inventoryAppearances!=null) {
            Map<String,ItemModel> models=new LinkedHashMap<>();
            for(var entry:unlocked.entrySet()) {
                Skin skin=skins.get(entry.getValue());if(skin==null || entry.getKey().equals("wings"))continue;
                ItemModel model=inventoryModel(skin.items.get(entry.getKey()));
                if(model!=null)models.put(entry.getKey(),model);
            }
            inventoryAppearances.context(p.getUniqueId(),p.getOpenInventory().getTopInventory().getHolder() instanceof Menu?p.getOpenInventory().getTopInventory().getSize():0);
            if(inventoryAppearances.publish(p,models))p.updateInventory();
        }
        // Clean unequipped items every inspection. No cosmetic unlock travels
        // with an item to another inventory/player, and normal item stats survive.
        var inv=p.getInventory();
        for(int i=0;i<inv.getSize();i++) {
            var slot=slotAt(i);var before=inv.getItem(i);ItemStack after;
            String part=slot==EquipmentSlot.CHEST && before!=null && before.getType()==Material.ELYTRA?"elytra":partFor(slot);
            boolean held=i==inv.getHeldItemSlot() || i==40;
            if(part==null && held && before!=null)part=WardrobeLogic.heldKind(before.getType().name());
            String skinId=part==null?null:allowed.get(part);
            Skin skin=skins.get(skinId);
            if(skin!=null)after=held
                    ?overlay.applyHeld(before,template(skin.items.get(part)),part,skinId+":"+part)
                    :overlay.apply(before,template(skin.items.get(part)),slot,skinId+":"+part);
            else after=overlay.restore(before);
            if(!Objects.equals(before,after))inv.setItem(i,after);
        }
        if(overlay.tagged(p.getItemOnCursor()))p.setItemOnCursor(overlay.restore(p.getItemOnCursor()));
    }
    static EquipmentSlot slotAt(int index) {
        return switch(index){case 39->EquipmentSlot.HEAD;case 38->EquipmentSlot.CHEST;case 37->EquipmentSlot.LEGS;case 36->EquipmentSlot.FEET;default->null;};
    }
    private String partFor(EquipmentSlot slot) {
        if(slot==null)return null;
        return switch(slot){case HEAD->"helmet";case CHEST->"chestplate";case LEGS->"leggings";case FEET->"boots";default->null;};
    }
    /** Raised body artwork is part of the selected chest skin, not a wing unlock. */
    public String ornament(Player p) {
        if(!visible(p))return null;
        var chest=p.getInventory().getChestplate();
        if(chest==null || !chest.getType().name().endsWith("_CHESTPLATE"))return null;
        var skin=skins.get(effective.getOrDefault(p.getUniqueId(),Map.of()).get("chestplate"));
        return skin==null?null:skin.ornament;
    }
    public Back back(Player p) {
        if(!backPreferences(p).cosmetic())return null;
        var active=effective.getOrDefault(p.getUniqueId(),Map.of());
        Skin skin=skins.get(active.get("wings"));
        return skin==null?null:skin.back;
    }
    /** Physical item ownership is independent of the menu unlock. Do not change
     * the item or its hand rendering: it is the user's appearance reference. */
    public String physicalOffhandWing(Player p) {
        ItemStack held=p.getInventory().getItemInOffHand();
        if(held.getType().isAir())return null;
        CustomStack custom=CustomStack.byItemStack(held);
        if(custom==null)return null;
        String id=custom.getNamespacedID();
        for(Skin skin:skins.values())if(skin.back!=null && skin.back.item.equals(id))return id;
        return null;
    }
    /** The back settings of a held offhand piece configured with attachment: torso,
     * or null. Follows the player's cosmetic back preference (/bmscapes off). */
    public Back physicalTorsoBack(Player p) {
        String id=physicalOffhandWing(p);
        if(id==null || !torsoOffhand.contains(id) || !backPreferences(p).cosmetic())return null;
        for(Skin skin:skins.values())if(skin.back!=null && skin.back.item.equals(id))return skin.back;
        return null;
    }
    /** Optional rigid companion item drawn with a torso offhand piece, or null. */
    public String companionItem(String item){return companionItems.get(item);}
    /** Whether the wearer also sees the companion (default false: keeps it out of the first-person view). */
    public boolean companionToOwner(String item){return companionToOwner.contains(item);}
    public boolean hasSelectedChest(Player p) {
        return effective.getOrDefault(p.getUniqueId(),Map.of()).containsKey("chestplate");
    }
    public BackLogic.Preferences backPreferences(Player p) {preferences(p);return backSettings.getOrDefault(p.getUniqueId(),new BackLogic.Preferences(true,true,BackLogic.NativeMode.AUTO));}
    public boolean armorCapes(Player p){return backPreferences(p).armor();}
    /** Effective, permission-checked appearance; consumed by the Bedrock bridge. */
    public String armorModel(Player p,String part) {
        Skin skin=skins.get(effective.getOrDefault(p.getUniqueId(),Map.of()).get(part));
        return skin==null?null:skin.items().get(part);
    }
    public BackLogic.NativeMode minecraftCape(Player p){return backPreferences(p).minecraft();}
    public void nativeCapeReady(boolean available){nativeCapeReady=available;}
    public boolean backCommand(CommandSender sender,String action) {
        if(!(sender instanceof Player p)){sender.sendMessage("Players: /bmscapes on, off or toggle.");return true;}
        if(!p.hasPermission("bms.capes.toggle")){p.sendMessage(ChatColor.RED+"You do not have permission to change cape visibility.");return true;}
        var previous=backPreferences(p);
        boolean visible=WardrobeLogic.backChoice(previous.armor() || previous.cosmetic(),action);
        backSettings.put(p.getUniqueId(),new BackLogic.Preferences(visible,visible,previous.minecraft()));save(p);
        p.sendMessage(ChatColor.GREEN+(visible?"Your BMS capes and wings are now shown.":"Your BMS capes and wings are now hidden. Your selections are saved."));
        return true;
    }
    public boolean capeControl(CommandSender sender,String type,String action) {
        if(!(sender instanceof Player p)){sender.sendMessage("Players: /bmscapes [armor|cosmetics|minecraft] [on|off|toggle|auto]");return true;}
        if(!p.hasPermission("bms.capes.toggle")){p.sendMessage(ChatColor.RED+"You do not have permission to change your capes.");return true;}
        if(type.equalsIgnoreCase("minecraft") && !nativeCapeReady){p.sendMessage(ChatColor.RED+"Minecraft cape control is unavailable. Ask staff to check /bmscapes status and the startup log.");return true;}
        var before=backPreferences(p);BackLogic.Preferences next;
        try {
            next=switch(type.toLowerCase(Locale.ROOT)) {
                case "armor"->new BackLogic.Preferences(WardrobeLogic.backChoice(before.armor(),action),before.cosmetic(),before.minecraft());
                case "cosmetics"->new BackLogic.Preferences(before.armor(),WardrobeLogic.backChoice(before.cosmetic(),action),before.minecraft());
                case "minecraft"->{if(!List.of("auto","on","off").contains(action.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException();yield new BackLogic.Preferences(before.armor(),before.cosmetic(),BackLogic.NativeMode.parse(action));}
                default->throw new IllegalArgumentException();
            };
        }catch(IllegalArgumentException problem){p.sendMessage("/bmscapes armor|cosmetics on|off|toggle; /bmscapes minecraft auto|on|off");return true;}
        backSettings.put(p.getUniqueId(),next);save(p);
        p.sendMessage(ChatColor.GREEN+"Cape preference saved. Custom back pieces take priority over your Minecraft cape.");return true;
    }
    public void close() {
        enabled=false;
        if(inventoryAppearances!=null){inventoryAppearances.close();inventoryAppearances=null;}
        for(Player p:Bukkit.getOnlinePlayers()){clean(p.getInventory());if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu)p.closeInventory();}
        for(Player p:Bukkit.getOnlinePlayers())p.updateInventory();
        previews.close();
        effective.clear();templates.clear();inventoryModels.clear();
        for(String permission:registeredPermissions)Bukkit.getPluginManager().removePermission(permission);
        registeredPermissions.clear();
    }
    private void clean(Inventory inv) {
        for(int i=0;i<inv.getSize();i++){var item=inv.getItem(i);if(overlay.tagged(item))inv.setItem(i,overlay.restore(item));}
    }
    private void refresh(Player p) {if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{if(plugin.isEnabled() && p.isOnline())tick(p);});}
    private void set(Player p,String skinId,String part) {
        Skin skin=skins.get(skinId);
        if(skin==null || !skin.items.containsKey(part) || !WardrobeLogic.canWear(skinId,part,p::hasPermission)) {
            p.sendMessage(ChatColor.RED+"You have not unlocked that cosmetic piece.");return;
        }
        if(template(skin.items.get(part))==null){p.sendMessage(ChatColor.RED+"That cosmetic is unavailable. Ask staff to check ItemsAdder content.");return;}
        var choice=preferences(p);if(skinId.equals(choice.get(part)))choice.remove(part);else choice.put(part,skinId);
        save(p);tick(p);
    }
    public boolean command(CommandSender sender,String[] args) {
        if(args.length==1 && args[0].equalsIgnoreCase("reload")) {
            if(!sender.hasPermission("bms.cosmetics.admin")){sender.sendMessage("You do not have permission.");return true;}
            reload();sender.sendMessage("BMS cosmetics reloaded; selections and unlocks refresh automatically.");return true;
        }
        if(args.length==1 && args[0].equalsIgnoreCase("selftest")) {
            if(!sender.hasPermission("bms.cosmetics.admin")){sender.sendMessage("You do not have permission.");return true;}
            try{sender.sendMessage(VisualOverlayChecks.run(overlay));sender.sendMessage(MenuPreviewChecks.run());if(inventoryAppearances!=null)sender.sendMessage(inventoryAppearances.selftest());else sender.sendMessage("Inventory appearance previews unavailable; see startup errors.");}catch(RuntimeException|AssertionError ex){plugin.getLogger().log(Level.SEVERE,"Cosmetic self-test failed",ex);sender.sendMessage("Cosmetic self-test FAILED; see console.");}return true;
        }
        if(!(sender instanceof Player p)){sender.sendMessage("Players: /bmscosmetics. Admin: /bmscosmetics reload or selftest.");return true;}
        if(!p.hasPermission("bms.cosmetics.menu")){p.sendMessage(ChatColor.RED+"You do not have permission to open cosmetics.");return true;}
        if(args.length==1 && args[0].equalsIgnoreCase("clear")){preferences(p).clear();save(p);tick(p);p.sendMessage(ChatColor.GREEN+"Cosmetics removed. Your unlocks remain.");return true;}
        if(!enabled){p.sendMessage(ChatColor.RED+"Cosmetics are unavailable. Ask staff to check the console.");return true;}
        main(p,0);return true;
    }
    private ItemStack icon(Material fallback,String id,String name,List<String> lore) {
        return previews.icon(fallback,template(id),name,lore);
    }
    private Menu menu(Player p,String title) {var holder=new Menu(p.getUniqueId());holder.inventory=Bukkit.createInventory(holder,54,title);return holder;}
    private void button(Menu menu,int slot,ItemStack icon,Action action) {menu.inventory.setItem(slot,icon);menu.actions.put(slot,action);}
    private void backButton(Player p,Menu menu,String set,int page) {
        button(menu,47,icon(Material.LEVER,null,ChatColor.AQUA+"Cape and wing settings",
                List.of(ChatColor.GRAY+"Choose armor capes, cosmetic wings,",ChatColor.GRAY+"and Minecraft cape visibility.")),new Action("visibility",set,"",page));
    }
    public void capeMenu(Player p) {
        if(!p.hasPermission("bms.capes.toggle")){p.sendMessage(ChatColor.RED+"You do not have permission to change your capes.");return;}
        var holder=new Menu(p.getUniqueId(),true);holder.inventory=Bukkit.createInventory(holder,27,"BMS Cape Settings");
        var prefs=backPreferences(p);
        button(holder,10,icon(Material.NETHERITE_CHESTPLATE,null,(prefs.armor()?ChatColor.GREEN:ChatColor.RED)+"Armor capes: "+(prefs.armor()?"ON":"OFF"),List.of(ChatColor.GRAY+"Dragonslayer, Dark Lord and Hero",ChatColor.YELLOW+"Click to toggle")),new Action("armor-toggle","","",0));
        button(holder,13,icon(Material.FEATHER,null,(prefs.cosmetic()?ChatColor.GREEN:ChatColor.RED)+"Cosmetic wings: "+(prefs.cosmetic()?"ON":"OFF"),List.of(ChatColor.GRAY+"Shows your selected, unlocked wings.",ChatColor.YELLOW+"Click to toggle")),new Action("cosmetic-toggle","","",0));
        button(holder,16,icon(Material.LEATHER_CHESTPLATE,null,(nativeCapeReady?ChatColor.AQUA:ChatColor.RED)+"Minecraft cape: "+(nativeCapeReady?prefs.minecraft():"UNAVAILABLE"),List.of(ChatColor.GRAY+"AUTO: your normal cape when no custom",ChatColor.GRAY+"back piece is actually visible.",ChatColor.GRAY+"ON: allow normal cape; OFF: hide it.",ChatColor.GRAY+"Custom wings/capes always take priority.",ChatColor.YELLOW+"Click to cycle AUTO / ON / OFF")),new Action("minecraft-cycle","","",0));
        button(holder,22,icon(Material.BARRIER,null,ChatColor.RED+"Close",List.of()),new Action("close","","",0));
        p.openInventory(holder.inventory);
    }
    public void main(Player p,int requested) {
        var list=new ArrayList<>(skins.values());int page=WardrobeLogic.page(requested,list.size(),36);
        var menu=menu(p,"BMS Cosmetics | "+(page+1));
        menu.inventory.setItem(4,icon(Material.NETHERITE_CHESTPLATE,null,ChatColor.AQUA+"Your cosmetics",List.of(ChatColor.GRAY+"Unlock pieces from crates, then select them.",ChatColor.GRAY+"Appearance only; your real gear keeps its stats.")));
        for(int i=page*36;i<Math.min(list.size(),(page+1)*36);i++) {
            var skin=list.get(i);long owned=skin.items.keySet().stream().filter(part->WardrobeLogic.canWear(skin.id,part,p::hasPermission)).count();
            button(menu,9+i%36,icon(skin.items.containsKey("elytra")?Material.ELYTRA:Material.LEATHER_CHESTPLATE,skin.items.getOrDefault("chestplate",skin.items.get("elytra")),ChatColor.GOLD+skin.name,
                    List.of(ChatColor.GRAY+"Unlocked: "+owned+"/"+skin.items.size(),ChatColor.YELLOW+"Click to select individual pieces")),new Action("set",skin.id,"",0));
        }
        if(page>0)button(menu,45,icon(Material.ARROW,null,"Previous",List.of()),new Action("main","","",page-1));
        button(menu,49,icon(Material.BARRIER,null,ChatColor.RED+"Remove all cosmetics",List.of(ChatColor.GRAY+"You keep all your unlocks.")),new Action("clear","","",0));
        if((page+1)*36<list.size())button(menu,53,icon(Material.ARROW,null,"Next",List.of()),new Action("main","","",page+1));
        backButton(p,menu,"",page);
        p.openInventory(menu.inventory);
    }
    private void details(Player p,String id) {
        Skin skin=skins.get(id);if(skin==null){main(p,0);return;}
        var menu=menu(p,"BMS | "+skin.name);int i=0;
        for(String part:WardrobeLogic.PARTS) {
            int position=9+i++;if(!skin.items.containsKey(part))continue;
            boolean owned=WardrobeLogic.canWear(id,part,p::hasPermission),wearing=id.equals(preferences(p).get(part));
            var lore=new ArrayList<String>();lore.add(owned?ChatColor.GREEN+"Unlocked":ChatColor.RED+"Locked — unlock from a crate");
            if(wearing)lore.add(ChatColor.AQUA+"Selected");
            if(owned)lore.add(ChatColor.YELLOW+(wearing?"Click to remove":"Click to select"));
            lore.add(ChatColor.DARK_GRAY+"Appearance only; no stats or enchantments.");
            if(!part.equals("wings"))lore.add(ChatColor.GRAY+(inventoryAppearances!=null && inventoryAppearances.enabled()?"Shown on matching inventory/container items.":Set.of("helmet","chestplate","leggings","boots").contains(part)?"Appears while wearing armor in this slot.":"Appears while holding a matching item."));
            String title=part.equals("fishingrod")?"Fishing Rod":part.substring(0,1).toUpperCase()+part.substring(1);
            button(menu,position,icon(Material.PAPER,skin.items.get(part),(owned?ChatColor.GREEN:ChatColor.RED)+title,lore),new Action("piece",id,part,0));
        }
        button(menu,31,icon(Material.ARMOR_STAND,null,ChatColor.AQUA+"Equip unlocked pieces",List.of(ChatColor.GRAY+"Only pieces you own will be selected.")),new Action("owned",id,"",0));
        button(menu,45,icon(Material.ARROW,null,"All sets",List.of()),new Action("main","","",0));
        button(menu,49,icon(Material.BARRIER,null,ChatColor.RED+"Remove all cosmetics",List.of()),new Action("clear","","",0));
        backButton(p,menu,id,0);
        p.openInventory(menu.inventory);
    }
    @EventHandler(priority=EventPriority.LOWEST) public void click(InventoryClickEvent e) {
        if(!(e.getWhoClicked() instanceof Player p))return;
        if(e.getView().getTopInventory().getHolder() instanceof Menu menu) {
            e.setCancelled(true);if(!menu.owner.equals(p.getUniqueId()))return;
            Action action=menu.actions.get(e.getRawSlot());if(action==null)return;
            Bukkit.getScheduler().runTask(plugin,()->{
                if(!p.isOnline() || p.getOpenInventory().getTopInventory()!=menu.inventory)return;
                if(menu.capeControls ? !p.hasPermission("bms.capes.toggle") : (!enabled || !p.hasPermission("bms.cosmetics.menu")))return;
                switch(action.kind) {
                    case "set"->details(p,action.set);
                    case "main"->main(p,action.page);
                    case "piece"->{set(p,action.set,action.part);details(p,action.set);}
                    case "owned"->{Skin skin=skins.get(action.set);if(skin!=null)for(String part:skin.items.keySet())if(WardrobeLogic.canWear(skin.id,part,p::hasPermission)&&template(skin.items.get(part))!=null)preferences(p).put(part,skin.id);save(p);tick(p);details(p,action.set);}
                    case "clear"->{preferences(p).clear();save(p);tick(p);main(p,0);}
                    case "visibility"->capeMenu(p);
                    case "armor-toggle"->{capeControl(p,"armor","toggle");capeMenu(p);}
                    case "cosmetic-toggle"->{capeControl(p,"cosmetics","toggle");capeMenu(p);}
                    case "minecraft-cycle"->{capeControl(p,"minecraft",backPreferences(p).minecraft().next().name());capeMenu(p);}
                    case "close"->p.closeInventory();
                }
            });return;
        }
        afterTransfer(p,e.getView().getTopInventory());
    }
    @EventHandler(priority=EventPriority.LOWEST) public void drag(InventoryDragEvent e) {
        if(e.getView().getTopInventory().getHolder() instanceof Menu){e.setCancelled(true);return;}
        if(e.getWhoClicked() instanceof Player p)afterTransfer(p,e.getView().getTopInventory());
    }
    @EventHandler(priority=EventPriority.LOWEST) public void open(InventoryOpenEvent e) {
        if(inventoryAppearances!=null && e.getPlayer() instanceof Player p)inventoryAppearances.context(p.getUniqueId(),e.getInventory().getHolder() instanceof Menu?e.getInventory().getSize():0);
        if(e.getInventory().getHolder() instanceof Menu)return;
        if(!(e.getInventory() instanceof PlayerInventory))clean(e.getInventory());
    }
    @EventHandler(priority=EventPriority.MONITOR) public void closeMenu(InventoryCloseEvent e) {
        if(e.getPlayer() instanceof Player p)afterTransfer(p,e.getInventory());
    }
    @EventHandler(priority=EventPriority.LOWEST) public void drop(PlayerDropItemEvent e) {var entity=e.getItemDrop();if(overlay.tagged(entity.getItemStack()))entity.setItemStack(overlay.restore(entity.getItemStack()));refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.LOWEST) public void spawned(ItemSpawnEvent e) {var entity=e.getEntity();if(overlay.tagged(entity.getItemStack()))entity.setItemStack(overlay.restore(entity.getItemStack()));}
    @EventHandler(priority=EventPriority.LOWEST) public void pickup(EntityPickupItemEvent e) {var entity=e.getItem();if(overlay.tagged(entity.getItemStack()))entity.setItemStack(overlay.restore(entity.getItemStack()));}
    @EventHandler(priority=EventPriority.LOWEST) public void move(InventoryMoveItemEvent e) {if(overlay.tagged(e.getItem()))e.setItem(overlay.restore(e.getItem()));}
    @EventHandler(priority=EventPriority.LOWEST) public void death(PlayerDeathEvent e) {e.getDrops().replaceAll(overlay::restore);clean(e.getEntity().getInventory());}
    @EventHandler(priority=EventPriority.MONITOR) public void join(PlayerJoinEvent e) {clean(e.getPlayer().getInventory());refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.LOWEST) public void quit(PlayerQuitEvent e) {clean(e.getPlayer().getInventory());if(inventoryAppearances!=null)inventoryAppearances.forget(e.getPlayer().getUniqueId());selected.remove(e.getPlayer().getUniqueId());effective.remove(e.getPlayer().getUniqueId());backSettings.remove(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR) public void respawn(PlayerRespawnEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void swap(PlayerSwapHandItemsEvent e){refresh(e.getPlayer());}
    private void afterTransfer(Player p,Inventory destination) {
        if(plugin.isEnabled())Bukkit.getScheduler().runTask(plugin,()->{
            if(!plugin.isEnabled())return;
            if(!(destination instanceof PlayerInventory))clean(destination);
            if(p.isOnline())tick(p);
        });
    }
    public String inventoryAppearanceStatus(){return inventoryAppearances==null?"unavailable; see startup errors":inventoryAppearances.enabled()?"enabled: personal inventory/container previews":"disabled: held/worn cosmetics only";}
}
