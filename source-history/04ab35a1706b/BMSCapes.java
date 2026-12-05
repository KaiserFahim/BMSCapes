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

/** One nonpersistent display per wearer; no passengers, packets or NMS hooks. */
public final class BMSCapes extends JavaPlugin implements Listener {
    private record Spec(String chestplate, String cape, float scale, float height, float crouchHeight, float back) {}

    private static final class Active {
        final Spec spec;
        final ItemDisplay display;
        final Set<UUID> viewers = new HashSet<>();
        Location last;
        float lastBodyYaw;
        CapeLogic.Motion motion;
        Active(Spec spec, ItemDisplay display, Location last, float yaw) {
            this.spec = spec; this.display = display; this.last = last; this.lastBodyYaw = yaw;
        }
    }

    private final Map<String, Spec> specs = new LinkedHashMap<>();
    private final Map<UUID, Active> active = new HashMap<>();
    private final Map<UUID, Spec> equipped = new HashMap<>();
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

    @Override public void onEnable() {
        ownerKey = new NamespacedKey(this, "cape_owner");
        saveDefaultConfig();
        readSettings();
        wardrobe = new Wardrobe(this);
        for (World world : Bukkit.getWorlds()) cleanup(world.getEntities());
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
        getLogger().info("BMSCapes 2.1.0 ready: cape mappings plus permission-based armor wardrobe for Java 26.2.");
    }

    @Override public void onDisable() {
        if (wardrobe != null) wardrobe.close();
        for (UUID id : new ArrayList<>(active.keySet())) remove(id);
        equipped.clear(); checkedChest.clear(); capeItems.clear();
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
                    (float) number(entry, "back-offset", .20, 0, 1)));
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
                if (!enabled || spec == null || !CapeLogic.eligible(status) || !wardrobe.backVisible(player)) { remove(id); continue; }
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
            } catch (RuntimeException exception) {
                remove(id);
                if (warnedMissing.add("error:" + id))
                    getLogger().log(Level.WARNING, "Cape update failed for " + player.getName()
                            + "; hidden for this tick. Use /bmscapes reload after fixing the cause.", exception);
            }
        }
        for (UUID id : new ArrayList<>(active.keySet()))
            if (Bukkit.getPlayer(id) == null) remove(id);
    }

    private void inspect(Player player) {
        UUID id = player.getUniqueId();
        ItemStack chest = player.getInventory().getChestplate();
        ItemStack previous = checkedChest.get(id);
        checkedChest.put(id, chest == null ? null : chest.clone());
        CustomStack custom = chest == null || chest.getType().isAir() ? null : CustomStack.byItemStack(chest);
        Spec wanted = custom == null ? null : specs.get(custom.getNamespacedID());
        Wardrobe.Back selectedBack = wardrobe.back(player);
        if (selectedBack != null) wanted = new Spec("wardrobe", selectedBack.item(),selectedBack.scale(),selectedBack.height(),selectedBack.crouch(),selectedBack.offset());
        else if (wardrobe.hasSelectedChest(player)) wanted = null;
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
        Location where = player.getLocation();where.setYaw(yaw(player));where.setPitch(0);
        CapeLogic.Motion rest = CapeLogic.motion(0, 0, ticks, player.isSneaking(), animate,
                spec.height, spec.crouchHeight, spec.back, maxSwing);
        ItemDisplay display = player.getWorld().spawn(where, ItemDisplay.class, entity -> {
            entity.setVisibleByDefault(false);
            entity.setPersistent(false);
            entity.setGravity(false);
            entity.setNoPhysics(true);
            entity.setInvulnerable(true);
            entity.setSilent(true);
            entity.setBillboard(Display.Billboard.FIXED);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setItemStack(item.clone());
            entity.setViewRange(range / 64f);
            entity.setDisplayWidth(2.5f);entity.setDisplayHeight(3f);
            entity.setShadowRadius(0);entity.setShadowStrength(0);
            entity.setTeleportDuration(1);
            entity.setInterpolationDuration(0);
            entity.setTransformation(transform(spec, rest));
            entity.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, player.getUniqueId().toString());
        });
        Active result = new Active(spec, display, where.clone(), where.getYaw());
        result.motion = rest; return result;
    }

    private Transformation transform(Spec spec, CapeLogic.Motion motion) {
        // Native ItemDisplay applies a 180-degree Y rotation. Positive X swing
        // here kicks the hem backward. The model pivot is the cape's top edge.
        return new Transformation(new Vector3f(0, motion.neckHeight(), -motion.backOffset()),
                new Quaternionf().rotateX((float) Math.toRadians(motion.swing()))
                        .rotateZ((float) Math.toRadians(motion.side())),
                new Vector3f(spec.scale), new Quaternionf());
    }

    private void move(Player player, Active current) {
        Location where = player.getLocation();where.setYaw(yaw(player));where.setPitch(0);
        double dx = where.getX() - current.last.getX(), dz = where.getZ() - current.last.getZ();
        double distanceSquared = where.distanceSquared(current.last);
        float turn = CapeLogic.wrappedDelta(where.getYaw(), current.lastBodyYaw);
        if (distanceSquared > 64) { remove(player.getUniqueId()); return; }
        if (distanceSquared > .000001 || Math.abs(turn) > .05f) current.display.teleport(where);
        if (ticks % motionInterval == 0 || current.motion.neckHeight() != (player.isSneaking() ? current.spec.crouchHeight : current.spec.height)) {
            CapeLogic.Motion wanted = CapeLogic.motion(Math.hypot(dx, dz), turn, ticks,
                    player.isSneaking(), animate, current.spec.height, current.spec.crouchHeight,
                    current.spec.back, maxSwing);
            if (!wanted.equals(current.motion)) {
                current.display.setInterpolationDelay(0);
                current.display.setInterpolationDuration(motionInterval);
                current.display.setTransformation(transform(current.spec, wanted));
                current.motion = wanted;
            }
        }
        current.last = where.clone();current.lastBodyYaw = where.getYaw();
    }

    private void viewers(Player owner, Active current, List<Player> online) {
        Set<UUID> wanted = new HashSet<>();
        for (Player viewer : online) {
            boolean sameWorld = viewer.getWorld() == owner.getWorld();
            double distance = sameWorld ? viewer.getLocation().distanceSquared(owner.getLocation()) : Double.POSITIVE_INFINITY;
            if (CapeLogic.visible(sameWorld, viewer.canSee(owner), viewer == owner, showToOwner, distance, range)) {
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
        if (event.getEntity() instanceof Player player && event.getEquipmentChanges().containsKey(EquipmentSlot.CHEST)) refreshNextTick(player);
    }
    @EventHandler(priority = EventPriority.MONITOR) public void join(PlayerJoinEvent event) { refreshNextTick(event.getPlayer()); }
    @EventHandler(priority = EventPriority.MONITOR) public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();remove(id);equipped.remove(id);checkedChest.remove(id);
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
        equipped.clear();checkedChest.clear();capeItems.clear();warnedMissing.clear();
        if (wardrobe != null) wardrobe.reload();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("bmscosmetics")) return wardrobe.command(sender,args);
        if(args.length==1 && List.of("on","off","toggle").contains(args[0].toLowerCase(java.util.Locale.ROOT))) return wardrobe.backCommand(sender,args[0]);
        if (!sender.hasPermission("bms.capes.admin")) { sender.sendMessage("You do not have permission.");return true; }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();reset();readSettings();sender.sendMessage("BMSCapes reloaded. Matching equipped chestplates will refresh automatically.");return true;
        }
        sender.sendMessage("BMSCapes 2.1.0 | Enabled: " + enabled + " | Active back cosmetics: " + active.size());
        for (Spec spec : specs.values()) sender.sendMessage(spec.chestplate + " -> " + spec.cape);
        sender.sendMessage("/bmscapes reload — reload settings and refresh cape item models.");
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if(command.getName().equalsIgnoreCase("bmscosmetics")) return args.length==1 ? (sender.hasPermission("bms.cosmetics.admin") ? List.of("clear","reload","selftest") : List.of("clear")) : List.of();
        if(args.length!=1)return List.of();
        var result=new ArrayList<String>();
        if(sender.hasPermission("bms.capes.toggle"))result.addAll(List.of("on","off","toggle"));
        if(sender.hasPermission("bms.capes.admin"))result.addAll(List.of("status","reload"));
        return result;
    }
}
