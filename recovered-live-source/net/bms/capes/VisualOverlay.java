/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import net.bms.capes.WardrobeLogic;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class VisualOverlay {
    private static final Set<DataComponentType> VISUAL = Set.of(DataComponentTypes.EQUIPPABLE, DataComponentTypes.ITEM_MODEL);
    private final NamespacedKey originalKey;
    private final NamespacedKey selectionKey;
    private final Consumer<String> warning;

    public VisualOverlay(NamespacedKey namespacedKey, NamespacedKey namespacedKey2, Consumer<String> consumer) {
        this.originalKey = namespacedKey;
        this.selectionKey = namespacedKey2;
        this.warning = consumer;
    }

    public boolean tagged(ItemStack itemStack) {
        return itemStack != null && !itemStack.getType().isAir() && itemStack.getPersistentDataContainer().has(this.originalKey, PersistentDataType.BYTE_ARRAY);
    }

    public ItemStack restore(ItemStack itemStack) {
        ItemStack itemStack2;
        if (!this.tagged(itemStack)) {
            return itemStack;
        }
        ItemStack itemStack3 = itemStack.clone();
        byte[] byArray = (byte[])itemStack.getPersistentDataContainer().get(this.originalKey, PersistentDataType.BYTE_ARRAY);
        try {
            itemStack2 = ItemStack.deserializeBytes((byte[])byArray);
            if (itemStack2.getType() != itemStack3.getType()) {
                this.warning.accept("A skinned item changed material externally; visual fields reset to its new material defaults.");
                for (DataComponentType dataComponentType : VISUAL) {
                    itemStack3.resetData(dataComponentType);
                }
            } else {
                for (DataComponentType dataComponentType : VISUAL) {
                    if (!itemStack2.isDataOverridden(dataComponentType)) {
                        itemStack3.resetData(dataComponentType);
                        continue;
                    }
                    if (itemStack2.hasData(dataComponentType)) {
                        itemStack3.copyDataFrom(itemStack2, arg_0 -> ((DataComponentType)dataComponentType).equals(arg_0));
                        continue;
                    }
                    itemStack3.unsetData(dataComponentType);
                }
            }
        }
        catch (RuntimeException runtimeException) {
            throw new IllegalStateException("Cannot restore a BMS cosmetic visual backup", runtimeException);
        }
        itemStack2 = itemStack3.getItemMeta();
        itemStack2.getPersistentDataContainer().remove(this.originalKey);
        itemStack2.getPersistentDataContainer().remove(this.selectionKey);
        itemStack3.setItemMeta((ItemMeta)itemStack2);
        return itemStack3;
    }

    public ItemStack apply(ItemStack itemStack, ItemStack itemStack2, EquipmentSlot equipmentSlot, String string) {
        ItemMeta itemMeta;
        String string2;
        boolean bl;
        Equippable equippable;
        ItemStack itemStack3;
        if (this.tagged(itemStack) && itemStack2 != null && string.equals(itemStack.getPersistentDataContainer().get(this.selectionKey, PersistentDataType.STRING))) {
            itemStack3 = (Equippable)itemStack.getData(DataComponentTypes.EQUIPPABLE);
            equippable = (Equippable)itemStack2.getData(DataComponentTypes.EQUIPPABLE);
            if (itemStack3 != null && equippable != null && itemStack3.slot() == equipmentSlot && equippable.slot() == equipmentSlot && Objects.equals(itemStack3.assetId(), equippable.assetId()) && (equippable.assetId() != null || Objects.equals(itemStack.getData(DataComponentTypes.ITEM_MODEL), itemStack2.getData(DataComponentTypes.ITEM_MODEL)))) {
                return itemStack;
            }
        }
        if ((itemStack3 = this.restore(itemStack)) == null || itemStack3.getType().isAir() || itemStack2 == null || itemStack2.getType().isAir()) {
            return itemStack3;
        }
        equippable = (Equippable)itemStack3.getData(DataComponentTypes.EQUIPPABLE);
        Equippable equippable2 = (Equippable)itemStack2.getData(DataComponentTypes.EQUIPPABLE);
        boolean bl2 = bl = itemStack3.getType() == Material.ELYTRA && itemStack2.getType() == Material.ELYTRA && equipmentSlot == EquipmentSlot.CHEST;
        if (!bl && itemStack3.hasData((DataComponentType)DataComponentTypes.GLIDER) || equippable == null || equippable.slot() != equipmentSlot || equippable2 == null || equippable2.slot() != equipmentSlot) {
            return itemStack3;
        }
        if (itemStack2.getType() == Material.ELYTRA && !bl) {
            return itemStack3;
        }
        switch (equipmentSlot) {
            case HEAD: {
                String string3 = "_HELMET";
                break;
            }
            case CHEST: {
                String string3 = "_CHESTPLATE";
                break;
            }
            case LEGS: {
                String string3 = "_LEGGINGS";
                break;
            }
            case FEET: {
                String string3 = "_BOOTS";
                break;
            }
            default: {
                String string3 = string2 = "!";
            }
        }
        if (!bl && !itemStack3.getType().name().endsWith(string2)) {
            return itemStack3;
        }
        ItemStack itemStack4 = itemStack3.clone();
        itemStack4.setData(DataComponentTypes.EQUIPPABLE, (Object)((Equippable)((Equippable.Builder)equippable.toBuilder()).assetId(equippable2.assetId()).build()));
        if (bl && itemStack2.getData(DataComponentTypes.ITEM_MODEL) != null) {
            itemStack4.setData(DataComponentTypes.ITEM_MODEL, (Object)((Key)itemStack2.getData(DataComponentTypes.ITEM_MODEL)));
        }
        if (equippable2.assetId() == null) {
            itemMeta = (Key)itemStack2.getData(DataComponentTypes.ITEM_MODEL);
            if (itemMeta == null || equipmentSlot != EquipmentSlot.HEAD) {
                return itemStack3;
            }
            itemStack4.setData(DataComponentTypes.ITEM_MODEL, (Object)itemMeta);
        }
        itemMeta = itemStack4.getItemMeta();
        itemMeta.getPersistentDataContainer().set(this.originalKey, PersistentDataType.BYTE_ARRAY, (Object)itemStack3.serializeAsBytes());
        itemMeta.getPersistentDataContainer().set(this.selectionKey, PersistentDataType.STRING, (Object)string);
        itemStack4.setItemMeta(itemMeta);
        return itemStack4;
    }

    public ItemStack applyHeld(ItemStack itemStack, ItemStack itemStack2, String string, String string2) {
        if (itemStack == null || itemStack.getType().isAir() || itemStack2 == null || itemStack2.getType().isAir()) {
            return this.restore(itemStack);
        }
        if (!WardrobeLogic.compatibleHeld(itemStack.getType().name(), itemStack2.getType().name(), string)) {
            return this.restore(itemStack);
        }
        Key key = (Key)itemStack2.getData(DataComponentTypes.ITEM_MODEL);
        if (key == null) {
            return this.restore(itemStack);
        }
        if (this.tagged(itemStack) && string2.equals(itemStack.getPersistentDataContainer().get(this.selectionKey, PersistentDataType.STRING)) && key.equals(itemStack.getData(DataComponentTypes.ITEM_MODEL))) {
            return itemStack;
        }
        ItemStack itemStack3 = this.restore(itemStack);
        ItemStack itemStack4 = itemStack3.clone();
        itemStack4.setData(DataComponentTypes.ITEM_MODEL, (Object)key);
        ItemMeta itemMeta = itemStack4.getItemMeta();
        itemMeta.getPersistentDataContainer().set(this.originalKey, PersistentDataType.BYTE_ARRAY, (Object)itemStack3.serializeAsBytes());
        itemMeta.getPersistentDataContainer().set(this.selectionKey, PersistentDataType.STRING, (Object)string2);
        itemStack4.setItemMeta(itemMeta);
        return itemStack4;
    }
}

