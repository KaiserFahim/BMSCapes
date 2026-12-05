package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.item.Equippable;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.Set;
import java.util.function.Consumer;

/** Reversible visual-component overlay. Never copies combat data from a skin. */
public final class VisualOverlay {
    // These are the ONLY components this class is permitted to change/restore.
    private static final Set<DataComponentType> VISUAL = Set.of(DataComponentTypes.EQUIPPABLE, DataComponentTypes.ITEM_MODEL);
    private final NamespacedKey originalKey, selectionKey;
    private final Consumer<String> warning;
    public VisualOverlay(NamespacedKey originalKey, NamespacedKey selectionKey, Consumer<String> warning) {
        this.originalKey=originalKey; this.selectionKey=selectionKey; this.warning=warning;
    }
    public boolean tagged(ItemStack item) {
        return item != null && !item.getType().isAir() && item.getPersistentDataContainer().has(originalKey, PersistentDataType.BYTE_ARRAY);
    }
    public ItemStack restore(ItemStack item) {
        if (!tagged(item)) return item;
        ItemStack result=item.clone();
        byte[] bytes=item.getPersistentDataContainer().get(originalKey, PersistentDataType.BYTE_ARRAY);
        try {
            ItemStack original=ItemStack.deserializeBytes(bytes);
            if (original.getType() != result.getType()) {
                // Never invent components for an externally transformed item.
                warning.accept("A skinned item changed material externally; visual fields reset to its new material defaults.");
                for (var component : VISUAL) result.resetData(component);
            } else {
                for (var component : VISUAL) {
                    if (!original.isDataOverridden(component)) result.resetData(component);
                    else if (original.hasData(component)) result.copyDataFrom(original, component::equals);
                    else result.unsetData(component);
                }
            }
        } catch (RuntimeException problem) {
            // Leave a recoverable backup intact; do not silently discard it.
            throw new IllegalStateException("Cannot restore a BMS cosmetic visual backup", problem);
        }
        var meta=result.getItemMeta();
        meta.getPersistentDataContainer().remove(originalKey);
        meta.getPersistentDataContainer().remove(selectionKey);
        result.setItemMeta(meta);
        return result;
    }
    public ItemStack apply(ItemStack item, ItemStack template, EquipmentSlot slot, String selection) {
        if (tagged(item) && template!=null && selection.equals(item.getPersistentDataContainer().get(selectionKey,PersistentDataType.STRING))) {
            var current=item.getData(DataComponentTypes.EQUIPPABLE);
            var skin=template.getData(DataComponentTypes.EQUIPPABLE);
            if(current!=null && skin!=null && current.slot()==slot && skin.slot()==slot && java.util.Objects.equals(current.assetId(),skin.assetId())
                    && (skin.assetId()!=null || java.util.Objects.equals(item.getData(DataComponentTypes.ITEM_MODEL),template.getData(DataComponentTypes.ITEM_MODEL)))) return item;
        }
        ItemStack base=restore(item);
        if (base==null || base.getType().isAir() || template==null || template.getType().isAir()) return base;
        Equippable real=base.getData(DataComponentTypes.EQUIPPABLE);
        Equippable cosmetic=template.getData(DataComponentTypes.EQUIPPABLE);
        // Keep Elytra rendering and functionality intact. No fake armor on air,
        // pumpkins, offhand items, or arbitrary objects worn with commands.
        boolean elytra=base.getType()==org.bukkit.Material.ELYTRA && template.getType()==org.bukkit.Material.ELYTRA && slot==EquipmentSlot.CHEST;
        if ((!elytra && base.hasData(DataComponentTypes.GLIDER)) || real==null || real.slot()!=slot || cosmetic==null || cosmetic.slot()!=slot) return base;
        if(template.getType()==org.bukkit.Material.ELYTRA && !elytra)return base;
        String suffix=switch(slot) {case HEAD -> "_HELMET"; case CHEST -> "_CHESTPLATE"; case LEGS -> "_LEGGINGS"; case FEET -> "_BOOTS"; default -> "!";};
        if (!elytra && !base.getType().name().endsWith(suffix)) return base;
        ItemStack result=base.clone();
        // Preserve the real item's slot, sound, allowed entities, damage/swap
        // behavior etc.; replace only the model asset reference.
        result.setData(DataComponentTypes.EQUIPPABLE, real.toBuilder().assetId(cosmetic.assetId()).build());
        if(elytra && template.getData(DataComponentTypes.ITEM_MODEL)!=null)result.setData(DataComponentTypes.ITEM_MODEL,template.getData(DataComponentTypes.ITEM_MODEL));
        if (cosmetic.assetId()==null) {
            // Optional future 3D helmet skins use their item model on the head.
            var model=template.getData(DataComponentTypes.ITEM_MODEL);
            if (model==null || slot!=EquipmentSlot.HEAD) return base;
            result.setData(DataComponentTypes.ITEM_MODEL, model);
        }
        var meta=result.getItemMeta();
        meta.getPersistentDataContainer().set(originalKey, PersistentDataType.BYTE_ARRAY, base.serializeAsBytes());
        meta.getPersistentDataContainer().set(selectionKey, PersistentDataType.STRING, selection);
        result.setItemMeta(meta);
        return result;
    }
    public ItemStack applyHeld(ItemStack item,ItemStack template,String part,String selection) {
        if(item==null || item.getType().isAir() || template==null || template.getType().isAir())return restore(item);
        if(!WardrobeLogic.compatibleHeld(item.getType().name(),template.getType().name(),part))return restore(item);
        var model=template.getData(DataComponentTypes.ITEM_MODEL);
        if(model==null)return restore(item);
        if(tagged(item) && selection.equals(item.getPersistentDataContainer().get(selectionKey,PersistentDataType.STRING))
                && model.equals(item.getData(DataComponentTypes.ITEM_MODEL)))return item;
        ItemStack base=restore(item),result=base.clone();
        result.setData(DataComponentTypes.ITEM_MODEL,model);
        var meta=result.getItemMeta();
        meta.getPersistentDataContainer().set(originalKey,PersistentDataType.BYTE_ARRAY,base.serializeAsBytes());
        meta.getPersistentDataContainer().set(selectionKey,PersistentDataType.STRING,selection);
        result.setItemMeta(meta);
        return result;
    }
}
