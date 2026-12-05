/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import java.util.Objects;
import net.bms.capes.VisualOverlay;
import net.bms.capes.WardrobeLogic;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class VisualOverlayChecks {
    private VisualOverlayChecks() {
    }

    public static String run(VisualOverlay visualOverlay) {
        Material[] materialArray;
        ItemStack itemStack;
        ItemStack itemStack2;
        ItemMeta itemMeta;
        ItemStack itemStack322;
        int n = 0;
        ItemStack itemStack4 = new ItemStack(Material.NETHERITE_CHESTPLATE);
        itemStack4.setData(DataComponentTypes.EQUIPPABLE, (Object)((Equippable)((Equippable.Builder)((Equippable)itemStack4.getData(DataComponentTypes.EQUIPPABLE)).toBuilder()).assetId(Key.key((String)"bms_soul_skull:soul_skull")).build()));
        itemStack4.addUnsafeEnchantment(Enchantment.PROTECTION, 10);
        itemStack4.addUnsafeEnchantment(Enchantment.THORNS, 10);
        itemStack4.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, (Object)((ItemAttributeModifiers)ItemAttributeModifiers.itemAttributes().build()));
        itemStack4.setData(DataComponentTypes.MAX_DAMAGE, (Object)999);
        itemStack4.setData(DataComponentTypes.DAMAGE, (Object)100);
        for (Material material : new ItemStack[]{Material.LEATHER_CHESTPLATE, Material.IRON_CHESTPLATE, Material.DIAMOND_CHESTPLATE, Material.NETHERITE_CHESTPLATE}) {
            itemStack322 = new ItemStack(material);
            itemStack322.addEnchantment(Enchantment.PROTECTION, 4);
            itemStack322.setData(DataComponentTypes.DAMAGE, (Object)17);
            itemStack322.setData(DataComponentTypes.MAX_DAMAGE, (Object)777);
            itemMeta = itemStack322.getItemMeta();
            itemMeta.displayName((Component)Component.text((String)"Real gear"));
            itemMeta.getPersistentDataContainer().set(new NamespacedKey("bms_test", "identity"), PersistentDataType.STRING, (Object)"real item identity");
            itemStack322.setItemMeta(itemMeta);
            itemStack2 = itemStack322.clone();
            itemStack = visualOverlay.apply(itemStack322, itemStack4, EquipmentSlot.CHEST, "test:chestplate");
            VisualOverlayChecks.require(itemStack322.equals((Object)itemStack2), "Input mutated");
            ++n;
            VisualOverlayChecks.require(itemStack.getType() == itemStack322.getType(), "Material changed");
            ++n;
            for (DataComponentType.Valued valued : new Material[]{DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.ENCHANTMENTS, DataComponentTypes.DAMAGE, DataComponentTypes.MAX_DAMAGE, DataComponentTypes.CUSTOM_NAME}) {
                VisualOverlayChecks.require(Objects.equals(itemStack322.getData(valued), itemStack.getData(valued)), "Gameplay component changed: " + String.valueOf(valued));
                ++n;
            }
            VisualOverlayChecks.require(visualOverlay.restore(itemStack).equals((Object)itemStack322), "Exact restore failed");
            ++n;
            itemStack.setData(DataComponentTypes.DAMAGE, (Object)18);
            materialArray = itemStack322.clone();
            materialArray.setData(DataComponentTypes.DAMAGE, (Object)18);
            VisualOverlayChecks.require(visualOverlay.restore(itemStack).equals((Object)materialArray), "Damage while worn was rolled back");
            ++n;
            itemStack.addEnchantment(Enchantment.MENDING, 1);
            materialArray.addEnchantment(Enchantment.MENDING, 1);
            VisualOverlayChecks.require(visualOverlay.restore(itemStack).equals((Object)materialArray), "Enchantment while worn was rolled back");
            ++n;
            ItemStack itemStack5 = visualOverlay.apply(itemStack, itemStack4, EquipmentSlot.CHEST, "other:chestplate");
            VisualOverlayChecks.require(visualOverlay.restore(itemStack5).equals((Object)materialArray), "Switching skin nested/corrupted backup");
            ++n;
        }
        ItemStack itemStack6 = new ItemStack(Material.LEATHER_HELMET);
        itemStack6.setData(DataComponentTypes.EQUIPPABLE, (Object)((Equippable)((Equippable.Builder)((Equippable)itemStack6.getData(DataComponentTypes.EQUIPPABLE)).toBuilder()).assetId(null).build()));
        itemStack6.setData(DataComponentTypes.ITEM_MODEL, (Object)Key.key((String)"bms_dark_loyal:dark_loyal_helmet"));
        itemStack6.addUnsafeEnchantment(Enchantment.PROTECTION, 10);
        for (ItemStack itemStack322 : new ItemStack[]{Material.LEATHER_HELMET, Material.IRON_HELMET, Material.DIAMOND_HELMET, Material.NETHERITE_HELMET}) {
            itemMeta = new ItemStack((Material)itemStack322);
            itemMeta.addEnchantment(Enchantment.UNBREAKING, 3);
            itemMeta.setData(DataComponentTypes.DAMAGE, (Object)17);
            itemStack2 = itemMeta.clone();
            itemStack = visualOverlay.apply((ItemStack)itemMeta, itemStack6, EquipmentSlot.HEAD, "dark_loyal:helmet");
            VisualOverlayChecks.require(itemMeta.equals((Object)itemStack2), "3D helmet input changed");
            ++n;
            VisualOverlayChecks.require(((Equippable)itemStack.getData(DataComponentTypes.EQUIPPABLE)).assetId() == null, "3D helmet retained a native equipment asset");
            ++n;
            VisualOverlayChecks.require(((Key)itemStack.getData(DataComponentTypes.ITEM_MODEL)).equals(itemStack6.getData(DataComponentTypes.ITEM_MODEL)), "3D helmet model missing");
            ++n;
            for (DataComponentType.Valued valued : new Material[]{DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.ENCHANTMENTS, DataComponentTypes.DAMAGE, DataComponentTypes.MAX_DAMAGE}) {
                VisualOverlayChecks.require(Objects.equals(itemMeta.getData(valued), itemStack.getData(valued)), "3D helmet changed gameplay " + String.valueOf(valued));
                ++n;
            }
            VisualOverlayChecks.require(visualOverlay.restore(itemStack).equals((Object)itemMeta), "3D helmet restore failed");
            ++n;
            materialArray = visualOverlay.apply(itemStack, itemStack4, EquipmentSlot.CHEST, "wrong slot");
            VisualOverlayChecks.require(materialArray.equals((Object)itemMeta), "Wrong-slot skin did not restore helmet");
            ++n;
        }
        ItemStack itemStack7 = new ItemStack(Material.ELYTRA);
        ItemStack itemStack8 = itemStack7.clone();
        itemStack8.setData(DataComponentTypes.EQUIPPABLE, (Object)((Equippable)((Equippable.Builder)((Equippable)itemStack8.getData(DataComponentTypes.EQUIPPABLE)).toBuilder()).assetId(Key.key((String)"bms_elytra_skins:allay_elytra")).build()));
        itemStack8.setData(DataComponentTypes.ITEM_MODEL, (Object)Key.key((String)"bms_elytra_skins:allay_elytra"));
        itemStack8.addUnsafeEnchantment(Enchantment.PROTECTION, 10);
        ItemStack itemStack9 = itemStack7.clone();
        itemStack9.addEnchantment(Enchantment.UNBREAKING, 3);
        itemStack9.setData(DataComponentTypes.DAMAGE, (Object)17);
        itemStack322 = visualOverlay.apply(itemStack9, itemStack8, EquipmentSlot.CHEST, "allay:elytra");
        VisualOverlayChecks.require(((Equippable)itemStack322.getData(DataComponentTypes.EQUIPPABLE)).assetId().equals((Object)Key.key((String)"bms_elytra_skins:allay_elytra")), "Elytra skin missing");
        ++n;
        VisualOverlayChecks.require(itemStack322.hasData((DataComponentType)DataComponentTypes.GLIDER), "Elytra lost flight");
        ++n;
        VisualOverlayChecks.require(itemStack322.getEnchantments().equals(itemStack9.getEnchantments()), "Elytra acquired template enchants");
        ++n;
        VisualOverlayChecks.require(visualOverlay.restore(itemStack322).equals((Object)itemStack9), "Elytra restore failed");
        ++n;
        itemStack322.setData(DataComponentTypes.DAMAGE, (Object)22);
        itemStack9.setData(DataComponentTypes.DAMAGE, (Object)22);
        VisualOverlayChecks.require(visualOverlay.restore(itemStack322).equals((Object)itemStack9), "Elytra durability rolled back");
        ++n;
        VisualOverlayChecks.require(visualOverlay.apply(new ItemStack(Material.IRON_CHESTPLATE), itemStack8, EquipmentSlot.CHEST, "test").getType() == Material.IRON_CHESTPLATE, "Elytra created from armor");
        ++n;
        itemMeta = new ItemStack(Material.IRON_CHESTPLATE);
        itemStack2 = visualOverlay.apply((ItemStack)itemMeta, itemStack4, EquipmentSlot.CHEST, "test:plain");
        VisualOverlayChecks.require(itemStack2.getEnchantments().isEmpty(), "Unenchanted armor gained template enchants");
        ++n;
        VisualOverlayChecks.require(visualOverlay.restore(itemStack2).equals((Object)itemMeta), "Plain armor changed");
        ++n;
        VisualOverlayChecks.require(visualOverlay.apply(itemStack7, itemStack4, EquipmentSlot.CHEST, "test").equals((Object)itemStack7), "Elytra changed");
        ++n;
        itemStack = new ItemStack(Material.NETHERITE_SWORD);
        VisualOverlayChecks.require(visualOverlay.apply(itemStack, itemStack4, EquipmentSlot.CHEST, "test").equals((Object)itemStack), "Non-armor changed");
        ++n;
        VisualOverlayChecks.require(visualOverlay.apply(null, itemStack4, EquipmentSlot.CHEST, "test") == null, "Armor invented on empty slot");
        ++n;
        for (Material material : new Material[]{Material.STONE_SWORD, Material.IRON_SPEAR, Material.DIAMOND_AXE, Material.NETHERITE_PICKAXE, Material.IRON_SHOVEL, Material.GOLDEN_HOE, Material.MACE, Material.BOW, Material.CROSSBOW, Material.SHIELD, Material.FISHING_ROD}) {
            String string = WardrobeLogic.heldKind(material.name());
            ItemStack itemStack3 = new ItemStack(material);
            itemStack3.addEnchantment(Enchantment.UNBREAKING, 3);
            itemStack3.setData(DataComponentTypes.DAMAGE, (Object)17);
            itemStack3.setData(DataComponentTypes.MAX_DAMAGE, (Object)777);
            ItemStack itemStack5 = itemStack3.clone();
            ItemStack itemStack10 = itemStack3.clone();
            itemStack10.setData(DataComponentTypes.ITEM_MODEL, (Object)Key.key((String)("bms_soul_skull:soul_skull_" + string)));
            itemStack10.removeEnchantments();
            itemStack10.addUnsafeEnchantment(Enchantment.SHARPNESS, 10);
            itemStack10.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS, (Object)((ItemAttributeModifiers)ItemAttributeModifiers.itemAttributes().build()));
            itemStack10.setData(DataComponentTypes.MAX_DAMAGE, (Object)999);
            itemStack10.setData(DataComponentTypes.DAMAGE, (Object)100);
            ItemStack itemStack11 = visualOverlay.applyHeld(itemStack3, itemStack10, string, "test:" + string);
            VisualOverlayChecks.require(itemStack3.equals((Object)itemStack5), "Held input mutated");
            ++n;
            VisualOverlayChecks.require(itemStack11.getType() == itemStack3.getType(), "Held material changed");
            ++n;
            VisualOverlayChecks.require(((Key)itemStack11.getData(DataComponentTypes.ITEM_MODEL)).equals(itemStack10.getData(DataComponentTypes.ITEM_MODEL)), "Held model not applied");
            ++n;
            for (DataComponentType.Valued valued : new ItemStack[]{DataComponentTypes.ATTRIBUTE_MODIFIERS, DataComponentTypes.ENCHANTMENTS, DataComponentTypes.DAMAGE, DataComponentTypes.MAX_DAMAGE, DataComponentTypes.EQUIPPABLE, DataComponentTypes.WEAPON, DataComponentTypes.KINETIC_WEAPON, DataComponentTypes.PIERCING_WEAPON, DataComponentTypes.ATTACK_RANGE, DataComponentTypes.CHARGED_PROJECTILES}) {
                VisualOverlayChecks.require(Objects.equals(itemStack3.getData(valued), itemStack11.getData(valued)), "Held gameplay component changed: " + String.valueOf(valued));
                ++n;
            }
            VisualOverlayChecks.require(visualOverlay.restore(itemStack11).equals((Object)itemStack3), "Held exact restore failed");
            ++n;
            itemStack11.setData(DataComponentTypes.DAMAGE, (Object)18);
            ItemStack itemStack12 = itemStack3.clone();
            itemStack12.setData(DataComponentTypes.DAMAGE, (Object)18);
            VisualOverlayChecks.require(visualOverlay.restore(itemStack11).equals((Object)itemStack12), "Held durability loss rolled back");
            ++n;
            ItemStack itemStack13 = visualOverlay.applyHeld(itemStack11, itemStack10, string, "other:" + string);
            VisualOverlayChecks.require(visualOverlay.restore(itemStack13).equals((Object)itemStack12), "Held reskin corrupted backup");
            ++n;
            VisualOverlayChecks.require(visualOverlay.applyHeld(itemStack11, new ItemStack(Material.APPLE), string, "bad").equals((Object)itemStack12), "Incompatible skin retained");
            ++n;
        }
        return "VisualOverlayChecks: " + n + " checks passed (synthetic items only).";
    }

    private static void require(boolean bl, String string) {
        if (!bl) {
            throw new AssertionError((Object)string);
        }
    }
}

