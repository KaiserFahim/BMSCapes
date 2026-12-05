package net.bms.capes;

import dev.lone.itemsadder.api.CustomStack;
import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;
import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.profile.PlayerTextures;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/** One nonpersistent back display per wearer, plus cape-bit visibility control. */
public final class BMSCapes extends JavaPlugin implements Listener {
    private record Spec(String chestplate, String cape, float scale, float height, float crouchHeight, float back, boolean sway, WingPose.Settings reference) {}

    private static final class Active {
        final Spec spec;
        final ItemDisplay display;
        final Set<UUID> viewers = new HashSet<>();
        Location last;
        float lastBodyYaw;
        CapeLogic.Motion motion;
        float anchorHeight;
        org.joml.Matrix4f referenceTransform;
        Active(Spec spec, ItemDisplay display, Location last, float yaw) {
            this.spec = spec; this.display = display; this.last = last; this.lastBodyYaw = yaw;
        }
    }

    private final Map<String, Spec> specs = new LinkedHashMap<>();
    private final Map<UUID, Active> active = new HashMap<>();
    private final Map<UUID, Spec> equipped = new HashMap<>();
    private final Set<UUID> physicalWings = new HashSet<>();
    private final Map<UUID, ItemStack> checkedChest = new HashMap<>();
    private final Map<String, ItemStack> capeItems = new HashMap<>();
    private final Set<String> warnedMissing = new HashSet<>();
    private NamespacedKey ownerKey;
    private boolean enabled;
    private boolean animate;
    private boolean showToOwner;
    private boolean bodyYaw;
    private int equipmentInterval;
    private int visibilityInterval;
    private int motionInterval;
    private float range;
    private float maxSwing;
    private float yawOffset;
    private long ticks;
    private Wardrobe wardrobe;
    private NativeCapeVisibility nativeCapes;
    private ClientBackAttachments attachments;
    private float backAdjustment;

    @Override public void onEnable() {
        ownerKey = new NamespacedKey(this, "cape_owner");
        saveDefaultConfig();
        readSettings();
        wardrobe = new Wardrobe(this);
        try {nativeCapes=new NativeCapeVisibility(this);}
        catch(ReflectiveOperationException|RuntimeException|LinkageError problem) {getLogger().log(Level.SEVERE,"Native cape control could not start. Custom displays remain available; check Paper 26.2 / PacketEvents 2.13+.",problem);}
        wardrobe.nativeCapeReady(nativeCapes!=null);
        attachments=new ClientBackAttachments();
        for (World world : Bukkit.getWorlds()) cleanup(world.getEntities());
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
        getLogger().info("BMSCapes 2.3.1 ready: cape mappings plus permission-based armor wardrobe for Java 26.2.");
    }

    @Override public void onDisable() {
        if (wardrobe != null) wardrobe.close();
        for (UUID id : new ArrayList<>(active.keySet())) remove(id);
        if(attachments!=null)attachments.close();
        if(nativeCapes!=null)nativeCapes.close();
        equipped.clear(); checkedChest.clear(); capeItems.clear();physicalWings.clear();
    }

    private double number(ConfigurationSection section, String key, double fallback, double min, double max) {
        return CapeLogic.bounded(section.getDouble(key, fallback), fallback, min, max);
    }

    private void readSettings() {
        enabled = getConfig().getBoolean("enabled", true);
        animate = getConfig().getBoolean("movement.enabled", true);
        showToOwner = getConfig().getBoolean("show-to-owner", true);
        bodyYaw = getConfig().getBoolean("follow-body-yaw", true);
        equipmentInterval = (int) number(getConfig(), "equipment-check-interval-ticks", 5, 1, 40);
        visibilityInterval = (int) number(getConfig(), "visibility-check-interval-ticks", 5, 1, 40);
        motionInterval = (int) number(getConfig(), "movement.interval-ticks", 2, 1, 10);
        range = (float) number(getConfig(), "view-distance-blocks", 48, 8, 96);
        maxSwing = (float) number(getConfig(), "movement.max-swing-degrees", 32, 0, 45);
        yawOffset = (float) number(getConfig(), "yaw-offset-degrees", 0, -180, 180);
        backAdjustment=(float)number(getConfig(),"attachments.back-offset-adjustment",-.06,-.5,.5);
        specs.clear();
        ConfigurationSection section = getConfig().getConfigurationSection("sets");
        if (section != null) for (String name : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(name);
            if (entry == null) continue;
            String chest = entry.getString("chestplate", "");
            String cape = entry.getString("cape-item", "");
            if (!chest.matches("[a-z0-9_]+:[a-z0-9_]+") || !cape.matches("[a-z0-9_]+:[a-z0-9_]+")) {
                getLogger().warning("Skipping invalid namespaced item mapping: " + name); continue;
            }
            if (specs.containsKey(chest)) {
                getLogger().warning("Skipping duplicate chestplate mapping: " + chest); continue;
            }
            specs.put(chest, new Spec(chest, cape,
                    (float) number(entry, "scale", 1.25, .1, 3),
                    (float) number(entry, "standing-anchor-height", 1.50, .2, 2.5),
                    (float) number(entry, "crouching-anchor-height", 1.25, .2, 2.5),
                    adjustedBack((float) number(entry, "back-offset", .20, 0, 1)),
                    entry.getBoolean("sway",getConfig().getBoolean("attachments.armor-capes-sway",false)),null));
        }
    }

    private void tick() {
        ticks++;
        boolean inspectEquipment = ticks % equipmentInterval == 0;
        boolean inspectViewers = ticks % visibilityInterval == 0;
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        for (Player player : online) {
            UUID id = player.getUniqueId();
            try {
                if (inspectEquipment || !checkedChest.containsKey(id)) {wardrobe.tick(player);inspect(player);}
                CapeLogic.Status status = new CapeLogic.Status(player.isOnline(), player.isDead(),
                        player.isInvisible(), player.getGameMode() == GameMode.SPECTATOR,
                        player.isSleeping(), player.isSwimming(), player.isGliding(),
                        player.isRiptiding(), player.isInsideVehicle());
                Spec spec = equipped.get(id);
                if (!enabled || spec == null || !CapeLogic.eligible(status)) { remove(id); continue; }
                Active current = active.get(id);
                if (current != null && (!current.spec.equals(spec) || !current.display.isValid()
                        || current.display.getWorld() != player.getWorld())) { remove(id); current = null; }
                if (current == null) {
                    ItemStack item = capeItem(spec);
                    if (item == null) continue;
                    current = spawn(player, spec, item);
                    active.put(id, current);
                    viewers(player, current, online);
                }
                move(player, current);
                if (!current.display.isValid()) continue;
                if (inspectViewers) viewers(player, current, online);
                attachments.update(player,current.display.getEntityId(),current.viewers);
            } catch (RuntimeException exception) {
                remove(id);
                if (warnedMissing.add("error:" + id))
                    getLogger().log(Level.WARNING, "Cape update failed for " + player.getName()
                            + "; hidden for this tick. Use /bmscapes reload after fixing the cause.", exception);
            }
        }
        for (UUID id : new ArrayList<>(active.keySet()))
            if (Bukkit.getPlayer(id) == null) remove(id);
        if(nativeCapes!=null)for(Player player:online)nativeCapes.update(player,active.containsKey(player.getUniqueId()) || physicalWings.contains(player.getUniqueId()),wardrobe.minecraftCape(player));
    }

    private void inspect(Player player) {
        UUID id = player.getUniqueId();
        ItemStack chest = player.getInventory().getChestplate();
        checkedChest.put(id, chest == null ? null : chest.clone());
        CustomStack custom = chest == null || chest.getType().isAir() ? null : CustomStack.byItemStack(chest);
        Spec wanted = custom == null ? null : specs.get(custom.getNamespacedID());
        if(!wardrobe.armorCapes(player))wanted=null;
        Wardrobe.Back selectedBack = wardrobe.back(player);
        if (selectedBack != null) wanted = new Spec("wardrobe", selectedBack.item(),selectedBack.scale(),selectedBack.height(),selectedBack.crouch(),adjustedBack(selectedBack.offset()),selectedBack.sway(),selectedBack.reference());
        String physical=wardrobe.physicalOffhandWing(player);
        if(physical==null)physicalWings.remove(id);else physicalWings.add(id);
        if(WingPose.duplicate(physical,wanted==null?null:wanted.cape))wanted=null;
        if (wanted == null) equipped.remove(id); else equipped.put(id, wanted);
        Active old = active.get(id);
        if (old != null && !old.spec.equals(wanted)) remove(id);
    }

    private ItemStack capeItem(Spec spec) {
        ItemStack cached = capeItems.get(spec.cape);
        if (cached != null) return cached;
        CustomStack custom = CustomStack.getInstance(spec.cape);
        if (custom == null) {
            if (warnedMissing.add(spec.cape)) getLogger().warning("Cape item not registered: " + spec.cape
            + ". Install the configured content, reload ItemsAdder, then /bmscapes reload.");
            return null;
        }
        ItemStack item = custom.getItemStack().clone();
        item.setAmount(1); capeItems.put(spec.cape, item); return item;
    }

    private float yaw(Player player) {
        float yaw = bodyYaw ? player.getBodyYaw() : player.getLocation().getYaw();
        return (Float.isFinite(yaw) ? yaw : player.getLocation().getYaw()) + yawOffset;
    }

    private Active spawn(Player player, Spec spec, ItemStack item) {
        float anchor=(float)player.getHeight();
        Location where = player.getLocation().add(0,anchor,0);where.setYaw(yaw(player));where.setPitch(0);
        CapeLogic.Motion rest = motion(player,spec,0,0);
        ItemDisplay display = player.getWorld().spawn(where, ItemDisplay.class, entity -> {
            entity.setVisibleByDefault(false);
            entity.setPersistent(false);
            entity.setGravity(false);
            entity.setNoPhysics(true);
            entity.setInvulnerable(true);
            entity.setSilent(true);
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setItemDisplayTransform(spec.reference==null?ItemDisplay.ItemDisplayTransform.NONE:ItemDisplay.ItemDisplayTransform.THIRDPERSON_LEFTHAND);
            entity.setItemStack(item.clone());
            entity.setViewRange(range / 64f);
            // Original offhand wing transforms are wider than the old NONE
            // preview. Keep their full silhouette inside the culling bounds.
            entity.setDisplayWidth(spec.reference==null?2.5f:8f*spec.reference.scale());
            entity.setDisplayHeight(spec.reference==null?3f:8f*spec.reference.scale());
            entity.setShadowRadius(0);entity.setShadowStrength(0);
            entity.setTeleportDuration(spec.sway?1:0);
            entity.setInterpolationDuration(0);
            if(spec.reference==null)entity.setTransformation(transform(spec,rest,anchor));
            else entity.setTransformationMatrix(wingTransform(player,spec,anchor));
            entity.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, player.getUniqueId().toString());
        });
        Active result = new Active(spec, display, where.clone(), where.getYaw());
        result.motion = rest;result.anchorHeight=anchor;
        if(spec.reference!=null)result.referenceTransform=wingTransform(player,spec,anchor);
        return result;
    }

    private Transformation transform(Spec spec, CapeLogic.Motion motion,float anchorHeight) {
        // Native ItemDisplay applies a 180-degree Y rotation. Positive X swing
        // here kicks the hem backward. The model pivot is the cape's top edge.
        return new Transformation(new Vector3f(0, motion.neckHeight()-anchorHeight, -motion.backOffset()),
                new Quaternionf().rotateX((float) Math.toRadians(motion.swing()))
                        .rotateZ((float) Math.toRadians(motion.side())),
                new Vector3f(spec.scale), new Quaternionf());
    }
    private float adjustedBack(float offset){return Math.max(0,Math.min(1,offset+backAdjustment));}
    private org.joml.Matrix4f wingTransform(Player player,Spec spec,float anchor) {
        boolean slim=player.getPlayerProfile().getTextures().getSkinModel()==PlayerTextures.SkinModel.SLIM;
        return WingPose.local(anchor,player.isSneaking(),slim,spec.reference);
    }
    private CapeLogic.Motion motion(Player player,Spec spec,double speed,float turn) {
        return spec.sway?CapeLogic.motion(speed,turn,ticks,player.isSneaking(),animate,spec.height,spec.crouchHeight,spec.back,maxSwing)
                :BackLogic.attached(player.isSneaking(),spec.height,spec.crouchHeight,spec.back);
    }

    private void move(Player player, Active current) {
        float anchor=(float)player.getHeight();
        Location where = player.getLocation().add(0,anchor,0);where.setYaw(yaw(player));where.setPitch(0);
        double dx = where.getX() - current.last.getX(), dz = where.getZ() - current.last.getZ();
        double distanceSquared = where.distanceSquared(current.last);
        float turn = CapeLogic.wrappedDelta(where.getYaw(), current.lastBodyYaw);
        if (distanceSquared > 64) { remove(player.getUniqueId()); return; }
        if (distanceSquared > .000001 || Math.abs(turn) > .05f) current.display.teleport(where);
        if(current.spec.reference!=null) {
            var wanted=wingTransform(player,current.spec,anchor);
            if(WingPose.requiresUpdate(current.referenceTransform,wanted)) {
                current.display.setInterpolationDelay(0);
                // Pose transitions must not interpolate through an unrelated
                // decomposed rotation. Travel/yaw still follow the wearer.
                current.display.setInterpolationDuration(0);
                current.display.setTransformationMatrix(wanted);
                current.referenceTransform=new org.joml.Matrix4f(wanted);
                current.anchorHeight=anchor;
            }
            current.last=where.clone();current.lastBodyYaw=where.getYaw();return;
        }
        if (ticks % motionInterval == 0 || current.anchorHeight!=anchor || current.motion.neckHeight() != (player.isSneaking() ? current.spec.crouchHeight : current.spec.height)) {
            CapeLogic.Motion wanted = motion(player,current.spec,Math.hypot(dx,dz),turn);
            if (!wanted.equals(current.motion) || current.anchorHeight!=anchor) {
                current.display.setInterpolationDelay(0);
                current.display.setInterpolationDuration(current.spec.sway?motionInterval:0);
                current.display.setTransformation(transform(current.spec, wanted,anchor));
                current.motion = wanted;
                current.anchorHeight=anchor;
            }
        }
        current.last = where.clone();current.lastBodyYaw = where.getYaw();
    }

    private void viewers(Player owner, Active current, List<Player> online) {
        Set<UUID> wanted = new HashSet<>();
        for (Player viewer : online) {
            boolean sameWorld = viewer.getWorld() == owner.getWorld();
            double distance = sameWorld ? viewer.getLocation().distanceSquared(owner.getLocation()) : Double.POSITIVE_INFINITY;
            if (CapeLogic.visible(sameWorld, viewer.canSee(owner) && (viewer==owner || owner.isTrackedBy(viewer)), viewer == owner, showToOwner, distance, range)) {
                UUID id = viewer.getUniqueId();wanted.add(id);
                if (current.viewers.add(id)) viewer.showEntity(this, current.display);
            }
        }
        for (UUID id : new HashSet<>(current.viewers)) if (!wanted.contains(id)) {
            Player viewer = Bukkit.getPlayer(id);
            if (viewer != null) viewer.hideEntity(this, current.display);
            current.viewers.remove(id);
        }
    }

    private void remove(UUID owner) {
        if(attachments!=null)attachments.detach(owner);
        Active current = active.remove(owner);
        if (current != null) current.display.remove();
    }

    private boolean ours(Entity entity) {
        return entity instanceof ItemDisplay && entity.getPersistentDataContainer().has(ownerKey, PersistentDataType.STRING);
    }

    private void cleanup(Collection<? extends Entity> entities) {
        for (Entity entity : entities) if (ours(entity)) {
            boolean known = active.values().stream().anyMatch(a -> a.display.getUniqueId().equals(entity.getUniqueId()));
            if (!known) entity.remove();
        }
    }

    private void refreshNextTick(Player player) {
        checkedChest.remove(player.getUniqueId());
        Bukkit.getScheduler().runTask(this, () -> { if (player.isOnline()) {wardrobe.tick(player);inspect(player);} });
    }

    @EventHandler(priority = EventPriority.MONITOR) public void equipment(EntityEquipmentChangedEvent event) {
        if (event.getEntity() instanceof Player player && (event.getEquipmentChanges().containsKey(EquipmentSlot.CHEST) || event.getEquipmentChanges().containsKey(EquipmentSlot.OFF_HAND))) refreshNextTick(player);
    }
    @EventHandler(priority = EventPriority.MONITOR) public void join(PlayerJoinEvent event) { refreshNextTick(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void quit(PlayerQuitEvent event) {
        if(attachments!=null)attachments.quit(event.getPlayer());
        if(nativeCapes!=null)nativeCapes.forget(event.getPlayer());
        UUID id = event.getPlayer().getUniqueId();remove(id);equipped.remove(id);checkedChest.remove(id);physicalWings.remove(id);
        for (Active value : active.values()) value.viewers.remove(id);
    }
    @EventHandler(priority = EventPriority.MONITOR) public void death(PlayerDeathEvent event) { remove(event.getEntity().getUniqueId()); }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true) public void teleport(PlayerTeleportEvent event) {
        remove(event.getPlayer().getUniqueId());refreshNextTick(event.getPlayer());
    }
    @EventHandler(priority = EventPriority.MONITOR) public void changedWorld(PlayerChangedWorldEvent event) {
        remove(event.getPlayer().getUniqueId());refreshNextTick(event.getPlayer());
    }
    @EventHandler public void entitiesLoaded(EntitiesLoadEvent event) { cleanup(event.getEntities()); }
    @EventHandler public void entitiesUnloaded(EntitiesUnloadEvent event) {
        Set<UUID> unloaded = new HashSet<>();
        for (Entity entity : event.getEntities()) if (ours(entity)) unloaded.add(entity.getUniqueId());
        for (Map.Entry<UUID, Active> entry : new HashMap<>(active).entrySet())
            if (unloaded.contains(entry.getValue().display.getUniqueId())) remove(entry.getKey());
    }
    @EventHandler public void itemsLoaded(ItemsAdderLoadDataEvent event) {
        // IA may fire this during asynchronous content loading. Only touch Bukkit
        // state after returning to its main thread.
        Bukkit.getScheduler().runTask(this, this::reset);
    }

    private void reset() {
        for (UUID id : new ArrayList<>(active.keySet())) remove(id);
        equipped.clear();checkedChest.clear();capeItems.clear();warnedMissing.clear();physicalWings.clear();
        if (wardrobe != null) wardrobe.reload();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("bmscosmetics")) return wardrobe.command(sender,args);
        if((args.length==0 || args.length==1 && args[0].equalsIgnoreCase("menu")) && sender instanceof Player player){wardrobe.capeMenu(player);return true;}
        if(args.length==2)return wardrobe.capeControl(sender,args[0],args[1]);
        if(args.length==1 && List.of("on","off","toggle").contains(args[0].toLowerCase(java.util.Locale.ROOT))) return wardrobe.backCommand(sender,args[0]);
        if (!sender.hasPermission("bms.capes.admin")) { sender.sendMessage("You do not have permission.");return true; }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();reset();readSettings();sender.sendMessage("BMSCapes reloaded. Matching equipped chestplates will refresh automatically.");return true;
        }
        sender.sendMessage("BMSCapes 2.3.1 | Enabled: " + enabled + " | Active back cosmetics: " + active.size());
        sender.sendMessage("Minecraft cape visibility adapter: "+(nativeCapes!=null?"ready":"unavailable; see startup errors"));
        for (Spec spec : specs.values()) sender.sendMessage(spec.chestplate + " -> " + spec.cape);
        sender.sendMessage("/bmscapes reload — reload settings and refresh cape item models.");
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if(command.getName().equalsIgnoreCase("bmscosmetics")) return args.length==1 ? (sender.hasPermission("bms.cosmetics.admin") ? List.of("clear","reload","selftest") : List.of("clear")) : List.of();
        if(args.length==2 && sender.hasPermission("bms.capes.toggle"))return args[0].equalsIgnoreCase("minecraft")?List.of("auto","on","off"):List.of("on","off","toggle");
        if(args.length!=1)return List.of();
        var result=new ArrayList<String>();
        if(sender.hasPermission("bms.capes.toggle"))result.addAll(List.of("menu","on","off","toggle","armor","cosmetics","minecraft"));
        if(sender.hasPermission("bms.capes.admin"))result.addAll(List.of("status","reload"));
        return result;
    }
}
