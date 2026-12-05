package net.bms.capes;

import dev.lone.itemsadder.api.CustomStack;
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
    record Skin(String id, String name, Map<String,String> items, Back back) {}
    record Back(String item, float scale, float height, float crouch, float offset) {}
    record Action(String kind, String set, String part, int page) {}
    private static final class Menu implements InventoryHolder {
        final UUID owner; final Map<Integer,Action> actions=new HashMap<>(); Inventory inventory;
        Menu(UUID owner) {this.owner=owner;}
        public Inventory getInventory() {return inventory;}
    }
    private final JavaPlugin plugin;
    private final VisualOverlay overlay;
    private final Map<String,Skin> skins=new LinkedHashMap<>();
    private final Map<UUID,Map<String,String>> selected=new HashMap<>();
    private final Map<UUID,Map<String,String>> effective=new HashMap<>();
    private final Map<UUID,Boolean> showBack=new HashMap<>();
    private final Map<String,ItemStack> templates=new HashMap<>();
    private final Set<String> warned=new HashSet<>();
    private final Set<String> registeredPermissions=new HashSet<>();
    private final Path playerFolder;
    private boolean enabled;
    public Wardrobe(JavaPlugin plugin) {
        this.plugin=plugin;
        overlay=new VisualOverlay(new NamespacedKey(plugin,"skin_original"),new NamespacedKey(plugin,"skin_selection"),s->plugin.getLogger().warning(s));
        playerFolder=plugin.getDataFolder().toPath().resolve("players");
        plugin.getServer().getPluginManager().registerEvents(this,plugin);
        reload();
    }
    public void reload() {
        for(Player p:Bukkit.getOnlinePlayers())clean(p.getInventory());
        skins.clear();templates.clear();warned.clear();effective.clear();
        Path file=plugin.getDataFolder().toPath().resolve("cosmetics.yml");
        if(!Files.exists(file))plugin.saveResource("cosmetics.yml",false);
        var config=YamlConfiguration.loadConfiguration(file.toFile());
        if(config.getInt("schema-version",1)<2) {
            try(var stream=plugin.getResource("cosmetics.yml")) {
                if(stream!=null) {
                    var defaults=YamlConfiguration.loadConfiguration(new java.io.InputStreamReader(stream,java.nio.charset.StandardCharsets.UTF_8));
                    for(String id:List.of("soul_skull","cursed_archivist")) {
                        if(!config.isConfigurationSection("sets."+id))continue;
                        for(String part:WardrobeLogic.PARTS) {
                            String path="sets."+id+".items."+part;
                            if(!config.contains(path) && defaults.contains(path))config.set(path,defaults.getString(path));
                        }
                    }
                    config.set("schema-version",2);config.save(file.toFile());
                }
            }catch(IOException problem){plugin.getLogger().log(Level.WARNING,"Could not save expanded cosmetics definitions",problem);}
        }
        enabled=config.getBoolean("enabled",true);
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
            Back b=pieces.containsKey("wings")?new Back(pieces.get("wings"),num(back,"scale",1,.1,3),
                    num(back,"height",1.4,.2,2.5),num(back,"crouching-height",1.15,.2,2.5),num(back,"back-offset",.2,0,1)):null;
            skins.put(id,new Skin(id,entry.getString("name",id),Map.copyOf(pieces),b));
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
            try {plugin.getLogger().info(VisualOverlayChecks.run(overlay));}
            catch(RuntimeException|AssertionError|LinkageError problem) {
                enabled=false;
                plugin.getLogger().log(Level.SEVERE,"Armor wardrobe disabled: 26.2 visual-component self-test failed. Original cape mappings remain available.",problem);
            }
        }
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
            showBack.put(id,file.getBoolean("show-back-cosmetics",true));
            Map<String,String> result=new LinkedHashMap<>();
            for(String part:WardrobeLogic.PARTS){String set=file.getString("selected."+part);if(WardrobeLogic.validId(set))result.put(part,set);}
            return result;
        });
    }
    private void save(Player p) {
        var file=new YamlConfiguration();preferences(p).forEach((part,set)->file.set("selected."+part,set));
        file.set("show-back-cosmetics",showBack.getOrDefault(p.getUniqueId(),true));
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
        CustomStack custom=CustomStack.getInstance(id);
        if(custom==null){if(warned.add(id))plugin.getLogger().warning("Cosmetic item not registered: "+id);return null;}
        var result=custom.getItemStack().clone();result.setAmount(1);templates.put(id,result);return result;
    }
    private boolean visible(Player p) {
        return enabled && p.isOnline() && !p.isDead() && !p.isInvisible() && p.getGameMode()!=GameMode.SPECTATOR;
    }
    public void tick(Player p) {
        Map<String,String> allowed=visible(p)?WardrobeLogic.allowed(preferences(p),skins.keySet(),p::hasPermission):Map.of();
        effective.put(p.getUniqueId(),allowed);
        // Clean unequipped items every inspection. No cosmetic unlock travels
        // with an item to another inventory/player, and normal item stats survive.
        var inv=p.getInventory();
        for(int i=0;i<inv.getSize();i++) {
            var slot=slotAt(i);var before=inv.getItem(i);ItemStack after;
            String part=partFor(slot);
            boolean held=i==inv.getHeldItemSlot() || i==40;
            if(part==null && held && before!=null)part=WardrobeLogic.heldKind(before.getType().name());
            String skinId=part==null?null:allowed.get(part);
            Skin skin=skins.get(skinId);
            if(skin!=null && !externalInventory(p))after=held
                    ?overlay.applyHeld(before,template(skin.items.get(part)),part,skinId+":"+part)
                    :overlay.apply(before,template(skin.items.get(part)),slot,skinId+":"+part);
            else after=overlay.restore(before);
            if(!Objects.equals(before,after))inv.setItem(i,after);
        }
    }
    private boolean externalInventory(Player p) {
        var type=p.getOpenInventory().getTopInventory().getType();
        return type!=InventoryType.CRAFTING && type!=InventoryType.CREATIVE && !(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu);
    }
    static EquipmentSlot slotAt(int index) {
        return switch(index){case 39->EquipmentSlot.HEAD;case 38->EquipmentSlot.CHEST;case 37->EquipmentSlot.LEGS;case 36->EquipmentSlot.FEET;default->null;};
    }
    private String partFor(EquipmentSlot slot) {
        if(slot==null)return null;
        return switch(slot){case HEAD->"helmet";case CHEST->"chestplate";case LEGS->"leggings";case FEET->"boots";default->null;};
    }
    public Back back(Player p) {
        var active=effective.getOrDefault(p.getUniqueId(),Map.of());
        Skin skin=skins.get(active.get("wings"));
        return skin==null?null:skin.back;
    }
    public boolean hasSelectedChest(Player p) {
        return effective.getOrDefault(p.getUniqueId(),Map.of()).containsKey("chestplate");
    }
    public boolean backVisible(Player p) {preferences(p);return showBack.getOrDefault(p.getUniqueId(),true);}
    public boolean backCommand(CommandSender sender,String action) {
        if(!(sender instanceof Player p)){sender.sendMessage("Players: /bmscapes on, off or toggle.");return true;}
        if(!p.hasPermission("bms.capes.toggle")){p.sendMessage(ChatColor.RED+"You do not have permission to change cape visibility.");return true;}
        boolean visible=WardrobeLogic.backChoice(backVisible(p),action);
        showBack.put(p.getUniqueId(),visible);save(p);
        p.sendMessage(ChatColor.GREEN+(visible?"Your BMS capes and wings are now shown.":"Your BMS capes and wings are now hidden. Your selections are saved."));
        return true;
    }
    public void close() {
        enabled=false;
        for(Player p:Bukkit.getOnlinePlayers()){clean(p.getInventory());if(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu)p.closeInventory();}
        effective.clear();templates.clear();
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
            try{sender.sendMessage(VisualOverlayChecks.run(overlay));}catch(RuntimeException|AssertionError ex){plugin.getLogger().log(Level.SEVERE,"Cosmetic self-test failed",ex);sender.sendMessage("Cosmetic self-test FAILED; see console.");}return true;
        }
        if(!(sender instanceof Player p)){sender.sendMessage("Players: /bmscosmetics. Admin: /bmscosmetics reload or selftest.");return true;}
        if(!p.hasPermission("bms.cosmetics.menu")){p.sendMessage(ChatColor.RED+"You do not have permission to open cosmetics.");return true;}
        if(args.length==1 && args[0].equalsIgnoreCase("clear")){preferences(p).clear();save(p);tick(p);p.sendMessage(ChatColor.GREEN+"Cosmetics removed. Your unlocks remain.");return true;}
        if(!enabled){p.sendMessage(ChatColor.RED+"Cosmetics are unavailable. Ask staff to check the console.");return true;}
        main(p,0);return true;
    }
    private ItemStack icon(Material fallback,String id,String name,List<String> lore) {
        ItemStack found=template(id);var item=found==null?new ItemStack(fallback):found.clone();
        var meta=item.getItemMeta();meta.setDisplayName(name);meta.setLore(lore);item.setItemMeta(meta);return item;
    }
    private Menu menu(Player p,String title) {var holder=new Menu(p.getUniqueId());holder.inventory=Bukkit.createInventory(holder,54,title);return holder;}
    private void button(Menu menu,int slot,ItemStack icon,Action action) {menu.inventory.setItem(slot,icon);menu.actions.put(slot,action);}
    private void backButton(Player p,Menu menu,String set,int page) {
        boolean visible=backVisible(p);
        button(menu,47,icon(Material.LEVER,null,(visible?ChatColor.GREEN:ChatColor.RED)+"Capes / wings: "+(visible?"ON":"OFF"),
                List.of(ChatColor.GRAY+"Click to show or hide your back cosmetics.",ChatColor.GRAY+"Includes progression armor capes.",ChatColor.GRAY+"Your selected skins stay saved.")),new Action("visibility",set,"",page));
    }
    public void main(Player p,int requested) {
        var list=new ArrayList<>(skins.values());int page=WardrobeLogic.page(requested,list.size(),36);
        var menu=menu(p,"BMS Cosmetics | "+(page+1));
        menu.inventory.setItem(4,icon(Material.NETHERITE_CHESTPLATE,null,ChatColor.AQUA+"Your cosmetics",List.of(ChatColor.GRAY+"Unlock pieces from crates, then select them.",ChatColor.GRAY+"Appearance only; real armor keeps its stats.")));
        for(int i=page*36;i<Math.min(list.size(),(page+1)*36);i++) {
            var skin=list.get(i);long owned=skin.items.keySet().stream().filter(part->WardrobeLogic.canWear(skin.id,part,p::hasPermission)).count();
            button(menu,9+i%36,icon(Material.LEATHER_CHESTPLATE,skin.items.get("chestplate"),ChatColor.GOLD+skin.name,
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
            if(!part.equals("wings"))lore.add(ChatColor.GRAY+(Set.of("helmet","chestplate","leggings","boots").contains(part)?"Appears while wearing armor in this slot.":"Appears while holding a matching item."));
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
                if(!enabled || !p.isOnline() || p.getOpenInventory().getTopInventory()!=menu.inventory || !p.hasPermission("bms.cosmetics.menu"))return;
                switch(action.kind) {
                    case "set"->details(p,action.set);
                    case "main"->main(p,action.page);
                    case "piece"->{set(p,action.set,action.part);details(p,action.set);}
                    case "owned"->{Skin skin=skins.get(action.set);if(skin!=null)for(String part:skin.items.keySet())if(WardrobeLogic.canWear(skin.id,part,p::hasPermission)&&template(skin.items.get(part))!=null)preferences(p).put(part,skin.id);save(p);tick(p);details(p,action.set);}
                    case "clear"->{preferences(p).clear();save(p);tick(p);main(p,0);}
                    case "visibility"->{backCommand(p,"toggle");if(action.set.isEmpty())main(p,action.page);else details(p,action.set);}
                }
            });return;
        }
        clean(p.getInventory());clean(e.getView().getTopInventory());
        if(overlay.tagged(e.getCursor()))e.setCursor(overlay.restore(e.getCursor()));
        refresh(p);
    }
    @EventHandler(priority=EventPriority.LOWEST) public void drag(InventoryDragEvent e) {
        if(e.getView().getTopInventory().getHolder() instanceof Menu){e.setCancelled(true);return;}
        // A cosmetic backup must not be embedded in a drag's cloned old cursor.
        if(overlay.tagged(e.getOldCursor())){e.setCancelled(true);if(e.getWhoClicked() instanceof Player p){clean(p.getInventory());p.setItemOnCursor(overlay.restore(e.getOldCursor()));refresh(p);}}
    }
    @EventHandler(priority=EventPriority.LOWEST) public void open(InventoryOpenEvent e) {
        if(e.getInventory().getHolder() instanceof Menu)return;
        clean(e.getInventory());if(e.getPlayer() instanceof Player p)clean(p.getInventory());
    }
    @EventHandler(priority=EventPriority.MONITOR) public void closeMenu(InventoryCloseEvent e) {
        clean(e.getInventory());if(e.getPlayer() instanceof Player p){clean(p.getInventory());refresh(p);}
    }
    @EventHandler(priority=EventPriority.LOWEST) public void drop(PlayerDropItemEvent e) {var entity=e.getItemDrop();if(overlay.tagged(entity.getItemStack()))entity.setItemStack(overlay.restore(entity.getItemStack()));refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.LOWEST) public void spawned(ItemSpawnEvent e) {var entity=e.getEntity();if(overlay.tagged(entity.getItemStack()))entity.setItemStack(overlay.restore(entity.getItemStack()));}
    @EventHandler(priority=EventPriority.LOWEST) public void pickup(EntityPickupItemEvent e) {var entity=e.getItem();if(overlay.tagged(entity.getItemStack()))entity.setItemStack(overlay.restore(entity.getItemStack()));}
    @EventHandler(priority=EventPriority.LOWEST) public void move(InventoryMoveItemEvent e) {if(overlay.tagged(e.getItem()))e.setItem(overlay.restore(e.getItem()));}
    @EventHandler(priority=EventPriority.LOWEST) public void death(PlayerDeathEvent e) {e.getDrops().replaceAll(overlay::restore);clean(e.getEntity().getInventory());}
    @EventHandler(priority=EventPriority.MONITOR) public void join(PlayerJoinEvent e) {clean(e.getPlayer().getInventory());refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.LOWEST) public void quit(PlayerQuitEvent e) {clean(e.getPlayer().getInventory());selected.remove(e.getPlayer().getUniqueId());effective.remove(e.getPlayer().getUniqueId());showBack.remove(e.getPlayer().getUniqueId());}
    @EventHandler(priority=EventPriority.MONITOR) public void respawn(PlayerRespawnEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void held(PlayerItemHeldEvent e){refresh(e.getPlayer());}
    @EventHandler(priority=EventPriority.LOWEST) public void swap(PlayerSwapHandItemsEvent e){e.setMainHandItem(overlay.restore(e.getMainHandItem()));e.setOffHandItem(overlay.restore(e.getOffHandItem()));refresh(e.getPlayer());}
}
