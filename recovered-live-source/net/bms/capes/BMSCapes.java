/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import dev.lone.itemsadder.api.CustomStack;
import dev.lone.itemsadder.api.Events.ItemsAdderLoadDataEvent;
import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.bms.capes.BackFacing;
import net.bms.capes.BackLogic;
import net.bms.capes.BackPose;
import net.bms.capes.BedrockVisuals;
import net.bms.capes.CapeLogic;
import net.bms.capes.CapeOwnerViewGuard;
import net.bms.capes.ClientAttachments;
import net.bms.capes.MetalCapePose;
import net.bms.capes.NativeCapeVisibility;
import net.bms.capes.TorsoPose;
import net.bms.capes.Wardrobe;
import net.bms.capes.WingPose;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Transformation;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class BMSCapes
extends JavaPlugin
implements Listener {
    private static final String OFFHAND_TORSO = "bms_metals:offhand_torso";
    private final Map<String, Spec> specs = new LinkedHashMap<String, Spec>();
    private final Map<UUID, Active> active = new HashMap<UUID, Active>();
    private final Map<UUID, Active> ornaments = new HashMap<UUID, Active>();
    private final Map<UUID, Active> ownerViews = new HashMap<UUID, Active>();
    private final Map<UUID, Spec> equipped = new HashMap<UUID, Spec>();
    private final Set<UUID> physicalWings = new HashSet<UUID>();
    private final Map<UUID, Facing> facing = new HashMap<UUID, Facing>();
    private final Map<UUID, Long> swingingUntil = new HashMap<UUID, Long>();
    private final Map<UUID, ItemStack> checkedChest = new HashMap<UUID, ItemStack>();
    private final Map<String, ItemStack> capeItems = new HashMap<String, ItemStack>();
    private final Set<String> warnedMissing = new HashSet<String>();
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
    private ClientAttachments attachments;
    private float backAdjustment;
    private int interpolationTicks;
    private float metalCapeClearance;
    private BedrockVisuals bedrockVisuals;
    private static final int VIEW_DEFAULT = 0;
    private static final int VIEW_OTHERS = 1;

    public void onEnable() {
        this.ownerKey = new NamespacedKey((Plugin)this, "cape_owner");
        this.saveDefaultConfig();
        this.readSettings();
        this.wardrobe = new Wardrobe(this);
        if (this.getConfig().getBoolean("bedrock.enabled", true)) {
            try {
                this.bedrockVisuals = new BedrockVisuals(this);
            }
            catch (IOException | LinkageError | RuntimeException throwable) {
                this.getLogger().log(Level.WARNING, "Bedrock bridge not started. Install bedrock-variants.properties from the Bedrock release, or set bedrock.enabled=false for a Java-only server.", throwable);
            }
        }
        try {
            this.nativeCapes = new NativeCapeVisibility(this);
        }
        catch (LinkageError | ReflectiveOperationException | RuntimeException throwable) {
            this.getLogger().log(Level.SEVERE, "Native cape control could not start. Custom displays remain available; check Paper 26.2 / PacketEvents 2.13+.", throwable);
        }
        this.wardrobe.nativeCapeReady(this.nativeCapes != null);
        this.attachments = new ClientAttachments();
        for (World world : Bukkit.getWorlds()) {
            this.cleanup(world.getEntities());
        }
        Bukkit.getPluginManager().registerEvents((Listener)this, (Plugin)this);
        Bukkit.getScheduler().runTaskTimer((Plugin)this, this::tick, 1L, 1L);
        this.getLogger().info("BMSCapes 2.8.1-torso1 ready: metal cape clearance fix; offhand torso back pieces; cosmetic movement preserved.");
    }

    public void onDisable() {
        if (this.bedrockVisuals != null) {
            this.bedrockVisuals.close();
        }
        if (this.wardrobe != null) {
            this.wardrobe.close();
        }
        for (UUID uUID : new ArrayList<UUID>(this.active.keySet())) {
            this.remove(uUID);
        }
        for (UUID uUID : new ArrayList<UUID>(this.ownerViews.keySet())) {
            this.removeOwnerView(uUID);
        }
        for (UUID uUID : new ArrayList<UUID>(this.ornaments.keySet())) {
            this.removeOrnament(uUID);
        }
        if (this.attachments != null) {
            this.attachments.close();
        }
        if (this.nativeCapes != null) {
            this.nativeCapes.close();
        }
        this.equipped.clear();
        this.checkedChest.clear();
        this.capeItems.clear();
        this.physicalWings.clear();
        this.facing.clear();
        this.swingingUntil.clear();
    }

    private double number(ConfigurationSection configurationSection, String string, double d, double d2, double d3) {
        return CapeLogic.bounded(configurationSection.getDouble(string, d), d, d2, d3);
    }

    private void readSettings() {
        this.enabled = this.getConfig().getBoolean("enabled", true);
        this.animate = this.getConfig().getBoolean("movement.enabled", true);
        this.showToOwner = this.getConfig().getBoolean("show-to-owner", true);
        this.bodyYaw = this.getConfig().getBoolean("follow-body-yaw", true);
        this.equipmentInterval = (int)this.number((ConfigurationSection)this.getConfig(), "equipment-check-interval-ticks", 5.0, 1.0, 40.0);
        this.visibilityInterval = (int)this.number((ConfigurationSection)this.getConfig(), "visibility-check-interval-ticks", 5.0, 1.0, 40.0);
        this.motionInterval = (int)this.number((ConfigurationSection)this.getConfig(), "movement.interval-ticks", 2.0, 1.0, 10.0);
        this.range = (float)this.number((ConfigurationSection)this.getConfig(), "view-distance-blocks", 48.0, 8.0, 96.0);
        this.maxSwing = (float)this.number((ConfigurationSection)this.getConfig(), "movement.max-swing-degrees", 32.0, 0.0, 45.0);
        this.yawOffset = (float)this.number((ConfigurationSection)this.getConfig(), "yaw-offset-degrees", 0.0, -180.0, 180.0);
        this.backAdjustment = (float)this.number((ConfigurationSection)this.getConfig(), "attachments.back-offset-adjustment", -0.06, -0.5, 0.5);
        this.interpolationTicks = BackPose.interpolationTicks(this.getConfig().getDouble("attachments.interpolation-ticks", 1.0));
        this.metalCapeClearance = (float)this.number((ConfigurationSection)this.getConfig(), "attachments.metal-capes.extra-back-clearance", 0.14f, 0.0, 0.5);
        this.specs.clear();
        ConfigurationSection configurationSection = this.getConfig().getConfigurationSection("sets");
        if (configurationSection != null) {
            for (String string : configurationSection.getKeys(false)) {
                ConfigurationSection configurationSection2 = configurationSection.getConfigurationSection(string);
                if (configurationSection2 == null) continue;
                String string2 = configurationSection2.getString("chestplate", "");
                String string3 = configurationSection2.getString("cape-item", "");
                if (!string2.matches("[a-z0-9_]+:[a-z0-9_]+") || !string3.matches("[a-z0-9_]+:[a-z0-9_]+")) {
                    this.getLogger().warning("Skipping invalid namespaced item mapping: " + string);
                    continue;
                }
                if (this.specs.containsKey(string2)) {
                    this.getLogger().warning("Skipping duplicate chestplate mapping: " + string2);
                    continue;
                }
                this.specs.put(string2, new Spec(string2, string3, (float)this.number(configurationSection2, "scale", 1.25, 0.1, 3.0), (float)this.number(configurationSection2, "standing-anchor-height", 1.5, 0.2, 2.5), (float)this.number(configurationSection2, "crouching-anchor-height", 1.25, 0.2, 2.5), this.adjustedBack((float)this.number(configurationSection2, "back-offset", 0.2, 0.0, 1.0)), configurationSection2.getBoolean("sway", this.getConfig().getBoolean("attachments.armor-capes-sway", false)), null));
            }
        }
    }

    private void tick() {
        ++this.ticks;
        boolean bl = this.ticks % (long)this.equipmentInterval == 0L;
        boolean bl2 = this.ticks % (long)this.visibilityInterval == 0L;
        ArrayList<Player> arrayList = new ArrayList<Player>(Bukkit.getOnlinePlayers());
        for (Player object : arrayList) {
            UUID uUID = object.getUniqueId();
            try {
                int n;
                Object object2;
                Spec spec;
                this.trackFacing(object);
                if (bl || !this.checkedChest.containsKey(uUID)) {
                    this.wardrobe.tick(object);
                    this.inspect(object);
                }
                CapeLogic.Status status = new CapeLogic.Status(object.isOnline(), object.isDead(), object.isInvisible(), object.getGameMode() == GameMode.SPECTATOR, object.isSleeping(), object.isSwimming(), object.isGliding(), object.isRiptiding(), object.isInsideVehicle());
                if (this.bedrockVisuals != null) {
                    spec = this.equipped.get(uUID);
                    object2 = this.physicalWings.contains(uUID) ? this.wardrobe.physicalOffhandWing(object) : (spec == null ? null : spec.cape);
                    n = this.enabled && CapeLogic.eligible(status) ? 1 : 0;
                    this.bedrockVisuals.publish(object, this.wardrobe, (String)(n != 0 ? object2 : null), n != 0);
                }
                this.updateOrnament(object, arrayList, this.enabled && CapeLogic.eligible(status), bl2);
                spec = this.equipped.get(uUID);
                if (!this.enabled || spec == null || !CapeLogic.eligible(status)) {
                    this.remove(uUID);
                    continue;
                }
                object2 = this.active.get(uUID);
                if (!(object2 == null || ((Active)object2).spec.equals(spec) && ((Active)object2).display.isValid() && ((Active)object2).display.getWorld() == object.getWorld())) {
                    this.remove(uUID);
                    object2 = null;
                }
                n = 0;
                if (object2 == null) {
                    ItemStack itemStack = this.capeItem(spec);
                    if (itemStack == null) continue;
                    object2 = this.spawn(object, spec, itemStack);
                    this.active.put(uUID, (Active)object2);
                    this.viewers(object, (Active)object2, arrayList, n);
                }
                this.move(object, (Active)object2);
                if (!((Active)object2).display.isValid()) continue;
                if (bl2) {
                    this.viewers(object, (Active)object2, arrayList, n);
                }
                this.attachments.update(object, ((Active)object2).display.getEntityId(), ((Active)object2).viewers);
                this.syncOwnerView(object, spec, arrayList, bl2);
            }
            catch (RuntimeException runtimeException) {
                this.remove(uUID);
                this.removeOrnament(uUID);
                if (!this.warnedMissing.add("error:" + String.valueOf(uUID))) continue;
                this.getLogger().log(Level.WARNING, "Cape update failed for " + object.getName() + "; hidden for this tick. Use /bmscapes reload after fixing the cause.", runtimeException);
            }
        }
        for (UUID uUID : new ArrayList<UUID>(this.active.keySet())) {
            if (Bukkit.getPlayer((UUID)uUID) != null) continue;
            this.remove(uUID);
        }
        for (UUID uUID : new ArrayList<UUID>(this.ornaments.keySet())) {
            if (Bukkit.getPlayer((UUID)uUID) != null) continue;
            this.removeOrnament(uUID);
        }
        if (this.nativeCapes != null) {
            Iterator<Object> iterator = arrayList.iterator();
            while (iterator.hasNext()) {
                Player player;
                this.nativeCapes.update(player, this.active.containsKey((player = (Player)iterator.next()).getUniqueId()) || this.physicalWings.contains(player.getUniqueId()), this.wardrobe.minecraftCape(player));
            }
        }
        if (this.bedrockVisuals != null && this.ticks % (long)this.equipmentInterval == 0L) {
            this.bedrockVisuals.flush(arrayList);
        }
    }

    private void updateOrnament(Player player, List<Player> list, boolean bl, boolean bl2) {
        UUID uUID = player.getUniqueId();
        String string = bl ? this.wardrobe.ornament(player) : null;
        Active active = this.ornaments.get(uUID);
        if (string == null) {
            this.removeOrnament(uUID);
            return;
        }
        Spec spec = new Spec("wardrobe-torso", string, 1.0f, 1.501f, 1.176f, 0.0f, false, null);
        if (!(active == null || active.spec.equals(spec) && active.display.isValid() && active.display.getWorld() == player.getWorld())) {
            this.removeOrnament(uUID);
            active = null;
        }
        if (active == null) {
            ItemStack itemStack = this.capeItem(spec);
            if (itemStack == null) {
                return;
            }
            active = this.spawn(player, spec, itemStack);
            this.ornaments.put(uUID, active);
            this.viewers(player, active, list);
        }
        this.move(player, active);
        if (!active.display.isValid()) {
            return;
        }
        if (bl2) {
            this.viewers(player, active, list);
        }
        this.attachments.update(player, active.display.getEntityId(), active.viewers);
    }

    private void removeOrnament(UUID uUID) {
        Active active = this.ornaments.remove(uUID);
        if (active != null) {
            if (this.attachments != null) {
                this.attachments.detachDisplay(uUID, active.display.getEntityId());
            }
            active.display.remove();
        }
    }

    private void inspect(Player player) {
        String string;
        Wardrobe.Back back;
        Spec spec;
        UUID uUID = player.getUniqueId();
        ItemStack itemStack = player.getInventory().getChestplate();
        this.checkedChest.put(uUID, itemStack == null ? null : itemStack.clone());
        CustomStack customStack = itemStack == null || itemStack.getType().isAir() ? null : CustomStack.byItemStack((ItemStack)itemStack);
        Spec spec2 = spec = customStack == null ? null : this.specs.get(customStack.getNamespacedID());
        if (!this.wardrobe.armorCapes(player)) {
            spec = null;
        }
        if ((back = this.wardrobe.back(player)) != null) {
            spec = new Spec("wardrobe", back.item(), back.scale(), back.height(), back.crouch(), this.adjustedBack(back.offset()), back.sway(), back.reference());
        }
        if ((string = this.wardrobe.physicalOffhandWing(player)) == null) {
            this.physicalWings.remove(uUID);
        } else {
            this.physicalWings.add(uUID);
        }
        Wardrobe.Back back2 = this.wardrobe.physicalTorsoBack(player);
        if (back2 != null) {
            spec = new Spec(OFFHAND_TORSO, back2.item(), back2.scale(), back2.height(), back2.crouch(), this.adjustedBack(back2.offset()), back2.sway(), null, this.wardrobe.companionItem(back2.item()), this.wardrobe.companionToOwner(back2.item()));
        } else if (WingPose.duplicate(string, spec == null ? null : spec.cape)) {
            spec = null;
        }
        if (spec == null) {
            this.equipped.remove(uUID);
        } else {
            this.equipped.put(uUID, spec);
        }
        Active active = this.active.get(uUID);
        if (active != null && !active.spec.equals(spec)) {
            this.remove(uUID);
        }
    }

    private ItemStack capeItem(Spec spec) {
        ItemStack itemStack = this.capeItems.get(spec.cape);
        if (itemStack != null) {
            return itemStack;
        }
        CustomStack customStack = CustomStack.getInstance((String)spec.cape);
        if (customStack == null) {
            if (this.warnedMissing.add(spec.cape)) {
                this.getLogger().warning("Cape item not registered: " + spec.cape + ". Install the configured content, reload ItemsAdder, then /bmscapes reload.");
            }
            return null;
        }
        ItemStack itemStack2 = customStack.getItemStack().clone();
        itemStack2.setAmount(1);
        this.capeItems.put(spec.cape, itemStack2);
        return itemStack2;
    }

    private float yaw(Player player) {
        Facing facing = this.facing.get(player.getUniqueId());
        float f = this.bodyYaw && facing != null ? facing.yaw : player.getLocation().getYaw();
        return BackFacing.wrap((Float.isFinite(f) ? f : 0.0f) + this.yawOffset);
    }

    private void trackFacing(Player player) {
        boolean bl;
        Location location = player.getLocation();
        UUID uUID = player.getUniqueId();
        Facing facing = this.facing.get(uUID);
        double d = facing == null ? 0.0 : location.getX() - facing.x;
        double d2 = facing == null ? 0.0 : location.getZ() - facing.z;
        boolean bl2 = bl = facing == null || !facing.world.equals(player.getWorld().getUID()) || d * d + d2 * d2 > 64.0;
        float f = bl ? BackFacing.wrap(location.getYaw()) : BackFacing.body(facing.yaw, location.getYaw(), d, d2, this.swingingUntil.getOrDefault(uUID, 0L) > this.ticks, player.isBlocking());
        this.facing.put(uUID, new Facing(player.getWorld().getUID(), location.getX(), location.getZ(), f));
    }

    private Active spawn(Player player, Spec spec, ItemStack itemStack) {
        float f = (float)player.getHeight();
        Location location = player.getLocation().add(0.0, (double)f, 0.0);
        location.setYaw(0.0f);
        location.setPitch(0.0f);
        CapeLogic.Motion motion = this.motion(player, spec, 0.0, 0.0f);
        float f2 = this.yaw(player);
        BackPose.Pose pose = this.displayPose(player, spec, motion, f, f2);
        ItemDisplay itemDisplay2 = (ItemDisplay)player.getWorld().spawn(location, ItemDisplay.class, itemDisplay -> {
            itemDisplay.setVisibleByDefault(false);
            itemDisplay.setPersistent(false);
            itemDisplay.setGravity(false);
            itemDisplay.setNoPhysics(true);
            itemDisplay.setInvulnerable(true);
            itemDisplay.setSilent(true);
            itemDisplay.setBillboard(Display.Billboard.FIXED);
            itemDisplay.setItemDisplayTransform(spec.reference == null ? ItemDisplay.ItemDisplayTransform.NONE : ItemDisplay.ItemDisplayTransform.THIRDPERSON_LEFTHAND);
            itemDisplay.setItemStack(itemStack.clone());
            itemDisplay.setViewRange(this.range / 64.0f);
            itemDisplay.setDisplayWidth(spec.reference == null ? 2.5f : 8.0f * spec.reference.scale());
            itemDisplay.setDisplayHeight(spec.reference == null ? 3.0f : 8.0f * spec.reference.scale());
            itemDisplay.setShadowRadius(0.0f);
            itemDisplay.setShadowStrength(0.0f);
            itemDisplay.setTeleportDuration(0);
            itemDisplay.setInterpolationDuration(this.interpolationTicks);
            itemDisplay.setTransformation(this.transformation(pose));
            itemDisplay.getPersistentDataContainer().set(this.ownerKey, PersistentDataType.STRING, (Object)player.getUniqueId().toString());
        });
        Active active = new Active(spec, itemDisplay2, location.clone(), f2);
        active.motion = motion;
        active.anchorHeight = f;
        active.renderedTransform = pose.matrix();
        active.renderedPose = pose;
        active.crouched = player.isSneaking();
        this.attachments.prepare(player, itemDisplay2.getEntityId());
        return active;
    }

    private Transformation transform(Spec spec, CapeLogic.Motion motion, float f) {
        return new Transformation(new Vector3f(0.0f, motion.neckHeight() - f, -motion.backOffset()), new Quaternionf().rotateX((float)Math.toRadians(motion.swing())).rotateZ((float)Math.toRadians(motion.side())), new Vector3f(spec.scale), new Quaternionf());
    }

    private float adjustedBack(float f) {
        return Math.max(0.0f, Math.min(1.0f, f + this.backAdjustment));
    }

    private Matrix4f wingTransform(Player player, Spec spec, float f) {
        boolean bl = player.getPlayerProfile().getTextures().getSkinModel() == PlayerTextures.SkinModel.SLIM;
        return WingPose.local(f, player.isSneaking(), bl, spec.reference);
    }

    private BackPose.Pose displayPose(Player player, Spec spec, CapeLogic.Motion motion, float f, float f2) {
        Matrix4f matrix4f;
        if (spec.chestplate.equals("wardrobe-torso")) {
            matrix4f = TorsoPose.local(f, player.isSneaking());
        } else if (spec.reference != null) {
            matrix4f = this.wingTransform(player, spec, f);
        } else if (spec.chestplate.startsWith("bms_metals:")) {
            matrix4f = MetalCapePose.local(f, player.isSneaking(), spec.scale, motion, this.metalCapeClearance);
        } else {
            Transformation transformation = this.transform(spec, motion, f);
            matrix4f = new Matrix4f().translation((Vector3fc)transformation.getTranslation()).rotate((Quaternionfc)transformation.getLeftRotation()).scale((Vector3fc)transformation.getScale()).rotate((Quaternionfc)transformation.getRightRotation());
        }
        return BackPose.orient((Matrix4fc)matrix4f, f2);
    }

    private Transformation transformation(BackPose.Pose pose) {
        return new Transformation(pose.translation(), pose.rotation(), new Vector3f(pose.scale()), new Quaternionf());
    }

    private CapeLogic.Motion motion(Player player, Spec spec, double d, float f) {
        return spec.sway ? CapeLogic.motion(d, f, this.ticks, player.isSneaking(), this.animate, spec.height, spec.crouchHeight, spec.back, this.maxSwing) : BackLogic.attached(player.isSneaking(), spec.height, spec.crouchHeight, spec.back);
    }

    private void move(Player player, Active active) {
        BackPose.Pose pose;
        Matrix4f matrix4f;
        float f = (float)player.getHeight();
        Location location = player.getLocation().add(0.0, (double)f, 0.0);
        location.setYaw(0.0f);
        location.setPitch(0.0f);
        double d = location.getX() - active.last.getX();
        double d2 = location.getZ() - active.last.getZ();
        double d3 = location.distanceSquared(active.last);
        float f2 = this.yaw(player);
        float f3 = CapeLogic.wrappedDelta(f2, active.lastBodyYaw);
        if (d3 > 64.0) {
            if (active.spec.chestplate.equals("wardrobe-torso")) {
                this.removeOrnament(player.getUniqueId());
            } else {
                this.remove(player.getUniqueId());
            }
            return;
        }
        if (d3 > 1.0E-6) {
            active.display.teleport(location);
        }
        if (active.spec.reference == null && (this.ticks % (long)this.motionInterval == 0L || active.anchorHeight != f || active.motion.neckHeight() != (player.isSneaking() ? active.spec.crouchHeight : active.spec.height))) {
            active.motion = this.motion(player, active.spec, Math.hypot(d, d2), f3);
        }
        if (WingPose.requiresUpdate((Matrix4fc)active.renderedTransform, (Matrix4fc)(matrix4f = (pose = this.displayPose(player, active.spec, active.motion, f, f2)).matrix()))) {
            active.display.setInterpolationDelay(0);
            active.display.setInterpolationDuration(BackPose.transitionTicks(active.renderedPose, pose, this.interpolationTicks, active.anchorHeight != f || active.crouched != player.isSneaking()));
            active.display.setTransformation(this.transformation(pose));
            active.renderedTransform = new Matrix4f((Matrix4fc)matrix4f);
            active.renderedPose = pose;
        }
        active.anchorHeight = f;
        active.crouched = player.isSneaking();
        active.last = location.clone();
        active.lastBodyYaw = f2;
    }

    private void viewers(Player player, Active active, List<Player> list) {
        this.viewers(player, active, list, 0);
    }

    private void viewers(Player player, Active active, List<Player> list, int n) {
        HashSet<UUID> hashSet = new HashSet<UUID>();
        for (Player object : list) {
            if (this.bedrockVisuals != null && this.bedrockVisuals.isBedrock(object) || n == 1 && object == player) continue;
            boolean bl = object.getWorld() == player.getWorld();
            double d = bl ? object.getLocation().distanceSquared(player.getLocation()) : Double.POSITIVE_INFINITY;
            if (!CapeOwnerViewGuard.allow(CapeLogic.visible(bl, object.canSee(player) && (object == player || player.isTrackedBy(object)), object == player, this.showToOwner, d, this.range), player, active, object)) continue;
            UUID uUID = object.getUniqueId();
            hashSet.add(uUID);
            if (!active.viewers.add(uUID)) continue;
            object.showEntity((Plugin)this, (Entity)active.display);
        }
        for (UUID uUID : new HashSet<UUID>(active.viewers)) {
            if (hashSet.contains(uUID)) continue;
            Player player2 = Bukkit.getPlayer((UUID)uUID);
            if (player2 != null) {
                player2.hideEntity((Plugin)this, (Entity)active.display);
            }
            active.viewers.remove(uUID);
        }
    }

    private void remove(UUID uUID) {
        Active active = this.active.remove(uUID);
        if (active != null) {
            if (this.attachments != null) {
                this.attachments.detachDisplay(uUID, active.display.getEntityId());
            }
            active.display.remove();
        }
        this.removeOwnerView(uUID);
    }

    private void removeOwnerView(UUID uUID) {
        Active active = this.ownerViews.remove(uUID);
        if (active != null) {
            if (this.attachments != null) {
                this.attachments.detachDisplay(uUID, active.display.getEntityId());
            }
            active.display.remove();
        }
    }

    private void syncOwnerView(Player player, Spec spec, List<Player> list, boolean bl) {
        UUID uUID = player.getUniqueId();
        if (spec.companion == null) {
            this.removeOwnerView(uUID);
            return;
        }
        Spec spec2 = spec.companionSpec();
        int n = spec.companionToOwner ? 0 : 1;
        Active active = this.ownerViews.get(uUID);
        if (!(active == null || active.spec.equals(spec2) && active.display.isValid() && active.display.getWorld() == player.getWorld())) {
            this.removeOwnerView(uUID);
            active = null;
        }
        if (active == null) {
            ItemStack itemStack = this.capeItem(spec2);
            if (itemStack == null) {
                return;
            }
            active = this.spawn(player, spec2, itemStack);
            this.ownerViews.put(uUID, active);
            this.viewers(player, active, list, n);
        }
        this.move(player, active);
        if (!active.display.isValid()) {
            return;
        }
        if (bl) {
            this.viewers(player, active, list, n);
        }
        this.attachments.update(player, active.display.getEntityId(), active.viewers);
    }

    private boolean ours(Entity entity) {
        return entity instanceof ItemDisplay && entity.getPersistentDataContainer().has(this.ownerKey, PersistentDataType.STRING);
    }

    private void cleanup(Collection<? extends Entity> collection) {
        for (Entity entity : collection) {
            boolean bl;
            if (!this.ours(entity) || (bl = Stream.of(this.active.values(), this.ornaments.values(), this.ownerViews.values()).flatMap(Collection::stream).anyMatch(active -> active.display.getUniqueId().equals(entity.getUniqueId())))) continue;
            entity.remove();
        }
    }

    private void refreshNextTick(Player player) {
        this.checkedChest.remove(player.getUniqueId());
        Bukkit.getScheduler().runTask((Plugin)this, () -> {
            if (player.isOnline()) {
                this.wardrobe.tick(player);
                this.inspect(player);
            }
        });
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void equipment(EntityEquipmentChangedEvent entityEquipmentChangedEvent) {
        LivingEntity livingEntity = entityEquipmentChangedEvent.getEntity();
        if (livingEntity instanceof Player) {
            Player player = (Player)livingEntity;
            if (entityEquipmentChangedEvent.getEquipmentChanges().containsKey(EquipmentSlot.CHEST) || entityEquipmentChangedEvent.getEquipmentChanges().containsKey(EquipmentSlot.OFF_HAND)) {
                this.refreshNextTick(player);
            }
        }
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void join(PlayerJoinEvent playerJoinEvent) {
        this.refreshNextTick(playerJoinEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void quit(PlayerQuitEvent playerQuitEvent) {
        if (this.attachments != null) {
            this.attachments.quit(playerQuitEvent.getPlayer());
        }
        if (this.nativeCapes != null) {
            this.nativeCapes.forget(playerQuitEvent.getPlayer());
        }
        UUID uUID = playerQuitEvent.getPlayer().getUniqueId();
        this.remove(uUID);
        this.removeOrnament(uUID);
        this.equipped.remove(uUID);
        this.checkedChest.remove(uUID);
        this.physicalWings.remove(uUID);
        this.facing.remove(uUID);
        this.swingingUntil.remove(uUID);
        for (Active active : this.active.values()) {
            active.viewers.remove(uUID);
        }
        for (Active active : this.ornaments.values()) {
            active.viewers.remove(uUID);
        }
        for (Active active : this.ownerViews.values()) {
            active.viewers.remove(uUID);
        }
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void death(PlayerDeathEvent playerDeathEvent) {
        this.remove(playerDeathEvent.getEntity().getUniqueId());
        this.removeOrnament(playerDeathEvent.getEntity().getUniqueId());
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void animation(PlayerAnimationEvent playerAnimationEvent) {
        this.swingingUntil.put(playerAnimationEvent.getPlayer().getUniqueId(), this.ticks + 6L);
    }

    @EventHandler(priority=EventPriority.MONITOR, ignoreCancelled=true)
    public void teleport(PlayerTeleportEvent playerTeleportEvent) {
        this.remove(playerTeleportEvent.getPlayer().getUniqueId());
        this.removeOrnament(playerTeleportEvent.getPlayer().getUniqueId());
        this.facing.remove(playerTeleportEvent.getPlayer().getUniqueId());
        this.swingingUntil.remove(playerTeleportEvent.getPlayer().getUniqueId());
        this.refreshNextTick(playerTeleportEvent.getPlayer());
    }

    @EventHandler(priority=EventPriority.MONITOR)
    public void changedWorld(PlayerChangedWorldEvent playerChangedWorldEvent) {
        this.remove(playerChangedWorldEvent.getPlayer().getUniqueId());
        this.removeOrnament(playerChangedWorldEvent.getPlayer().getUniqueId());
        this.facing.remove(playerChangedWorldEvent.getPlayer().getUniqueId());
        this.swingingUntil.remove(playerChangedWorldEvent.getPlayer().getUniqueId());
        this.refreshNextTick(playerChangedWorldEvent.getPlayer());
    }

    @EventHandler
    public void entitiesLoaded(EntitiesLoadEvent entitiesLoadEvent) {
        this.cleanup(entitiesLoadEvent.getEntities());
    }

    @EventHandler
    public void entitiesUnloaded(EntitiesUnloadEvent entitiesUnloadEvent) {
        HashSet<UUID> hashSet = new HashSet<UUID>();
        for (Entity object : entitiesUnloadEvent.getEntities()) {
            if (!this.ours(object)) continue;
            hashSet.add(object.getUniqueId());
        }
        for (Map.Entry entry : new HashMap<UUID, Active>(this.ornaments).entrySet()) {
            if (!hashSet.contains(((Active)entry.getValue()).display.getUniqueId())) continue;
            this.removeOrnament((UUID)entry.getKey());
        }
        for (Map.Entry entry : new HashMap<UUID, Active>(this.active).entrySet()) {
            if (!hashSet.contains(((Active)entry.getValue()).display.getUniqueId())) continue;
            this.remove((UUID)entry.getKey());
        }
        for (Map.Entry entry : new HashMap<UUID, Active>(this.ownerViews).entrySet()) {
            if (!hashSet.contains(((Active)entry.getValue()).display.getUniqueId())) continue;
            this.removeOwnerView((UUID)entry.getKey());
        }
    }

    @EventHandler
    public void itemsLoaded(ItemsAdderLoadDataEvent itemsAdderLoadDataEvent) {
        Bukkit.getScheduler().runTask((Plugin)this, this::reset);
    }

    private void reset() {
        for (UUID uUID : new ArrayList<UUID>(this.ornaments.keySet())) {
            this.removeOrnament(uUID);
        }
        for (UUID uUID : new ArrayList<UUID>(this.active.keySet())) {
            this.remove(uUID);
        }
        for (UUID uUID : new ArrayList<UUID>(this.ownerViews.keySet())) {
            this.removeOwnerView(uUID);
        }
        this.equipped.clear();
        this.checkedChest.clear();
        this.capeItems.clear();
        this.warnedMissing.clear();
        this.physicalWings.clear();
        this.facing.clear();
        this.swingingUntil.clear();
        if (this.wardrobe != null) {
            this.wardrobe.reload();
        }
    }

    public boolean onCommand(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (command.getName().equalsIgnoreCase("bmscosmetics")) {
            return this.wardrobe.command(commandSender, stringArray);
        }
        if ((stringArray.length == 0 || stringArray.length == 1 && stringArray[0].equalsIgnoreCase("menu")) && commandSender instanceof Player) {
            Player player = (Player)commandSender;
            this.wardrobe.capeMenu(player);
            return true;
        }
        if (stringArray.length == 2) {
            return this.wardrobe.capeControl(commandSender, stringArray[0], stringArray[1]);
        }
        if (stringArray.length == 1 && List.of("on", "off", "toggle").contains(stringArray[0].toLowerCase(Locale.ROOT))) {
            return this.wardrobe.backCommand(commandSender, stringArray[0]);
        }
        if (!commandSender.hasPermission("bms.capes.admin")) {
            commandSender.sendMessage("You do not have permission.");
            return true;
        }
        if (stringArray.length == 1 && stringArray[0].equalsIgnoreCase("reload")) {
            this.reloadConfig();
            this.reset();
            this.readSettings();
            commandSender.sendMessage("BMSCapes reloaded. Matching equipped chestplates will refresh automatically.");
            return true;
        }
        commandSender.sendMessage("BMSCapes 2.8.1-torso1 | Enabled: " + this.enabled + " | Active back cosmetics: " + this.active.size() + " | Companions: " + this.ownerViews.size());
        commandSender.sendMessage("Minecraft cape visibility adapter: " + (this.nativeCapes != null ? "ready" : "unavailable; see startup errors"));
        commandSender.sendMessage("Inventory appearances: " + this.wardrobe.inventoryAppearanceStatus());
        commandSender.sendMessage("Raised chest ornaments: " + this.ornaments.size());
        commandSender.sendMessage("Back rotation: stable pose metadata; neutral entity yaw; " + (this.bodyYaw ? "movement/look torso tracking" : "look-yaw tracking"));
        commandSender.sendMessage("Back smoothing: " + this.interpolationTicks + " tick(s); native passenger position; no added position trail");
        if (commandSender instanceof Player) {
            Active active;
            Player player = (Player)commandSender;
            Active object = this.ornaments.get(player.getUniqueId());
            if (object != null) {
                commandSender.sendMessage("Torso ornament: " + this.attachments.status(player, object.display.getEntityId()));
            }
            if ((active = this.active.get(player.getUniqueId())) != null) {
                commandSender.sendMessage(this.attachments.status(player, active.display.getEntityId()));
            }
            commandSender.sendMessage(String.format(Locale.ROOT, "Your facing: look %.1f, tracked torso %.1f, displayed %.1f, display entity yaw %.1f", Float.valueOf(player.getLocation().getYaw()), Float.valueOf(this.yaw(player)), Float.valueOf(active == null ? Float.NaN : active.lastBodyYaw), Float.valueOf(active == null ? Float.NaN : active.display.getYaw())));
        }
        for (Spec spec : this.specs.values()) {
            commandSender.sendMessage(spec.chestplate + " -> " + spec.cape);
        }
        commandSender.sendMessage("/bmscapes reload \u2014 reload settings and refresh cape item models.");
        return true;
    }

    public List<String> onTabComplete(CommandSender commandSender, Command command, String string, String[] stringArray) {
        if (command.getName().equalsIgnoreCase("bmscosmetics")) {
            return stringArray.length == 1 ? (commandSender.hasPermission("bms.cosmetics.admin") ? List.of("clear", "reload", "selftest") : List.of("clear")) : List.of();
        }
        if (stringArray.length == 2 && commandSender.hasPermission("bms.capes.toggle")) {
            return stringArray[0].equalsIgnoreCase("minecraft") ? List.of("auto", "on", "off") : List.of("on", "off", "toggle");
        }
        if (stringArray.length != 1) {
            return List.of();
        }
        ArrayList<String> arrayList = new ArrayList<String>();
        if (commandSender.hasPermission("bms.capes.toggle")) {
            arrayList.addAll(List.of("menu", "on", "off", "toggle", "armor", "cosmetics", "minecraft"));
        }
        if (commandSender.hasPermission("bms.capes.admin")) {
            arrayList.addAll(List.of("status", "reload"));
        }
        return arrayList;
    }

    private record Spec(String chestplate, String cape, float scale, float height, float crouchHeight, float back, boolean sway, WingPose.Settings reference, String companion, boolean companionToOwner) {
        Spec(String string, String string2, float f, float f2, float f3, float f4, boolean bl, WingPose.Settings settings) {
            this(string, string2, f, f2, f3, f4, bl, settings, null, false);
        }

        Spec companionSpec() {
            return new Spec(this.chestplate, this.companion, this.scale, this.height, this.crouchHeight, this.back, false, this.reference, null, false);
        }
    }

    private static final class Active {
        final Spec spec;
        final ItemDisplay display;
        final Set<UUID> viewers = new HashSet<UUID>();
        Location last;
        float lastBodyYaw;
        CapeLogic.Motion motion;
        float anchorHeight;
        Matrix4f renderedTransform;
        BackPose.Pose renderedPose;
        boolean crouched;

        Active(Spec spec, ItemDisplay itemDisplay, Location location, float f) {
            this.spec = spec;
            this.display = itemDisplay;
            this.last = location;
            this.lastBodyYaw = f;
        }
    }

    private record Facing(UUID world, double x, double z, float yaw) {
    }
}

