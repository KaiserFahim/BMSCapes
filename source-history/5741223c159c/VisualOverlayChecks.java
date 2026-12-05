package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Explicit admin-only diagnostic: synthetic items, never player inventories. */
public final class VisualOverlayChecks {
    private VisualOverlayChecks() {}
    public static String run(VisualOverlay overlay) {
        int checks=0;
        ItemStack skin=new ItemStack(Material.NETHERITE_CHESTPLATE);
        skin.setData(DataComponentTypes.EQUIPPABLE,skin.getData(DataComponentTypes.EQUIPPABLE).toBuilder().assetId(Key.key("bms_soul_skull:soul_skull")).build());
        for(Material material:new Material[]{Material.LEATHER_CHESTPLATE,Material.IRON_CHESTPLATE,Material.DIAMOND_CHESTPLATE,Material.NETHERITE_CHESTPLATE}) {
            ItemStack real=new ItemStack(material);
            real.addEnchantment(Enchantment.PROTECTION,4);
            real.setData(DataComponentTypes.DAMAGE,17);
            real.setData(DataComponentTypes.MAX_DAMAGE,777);
            var meta=real.getItemMeta();
            meta.displayName(net.kyori.adventure.text.Component.text("Real gear"));
            meta.getPersistentDataContainer().set(new org.bukkit.NamespacedKey("bms_test","identity"),org.bukkit.persistence.PersistentDataType.STRING,"real item identity");
            real.setItemMeta(meta);
            var before=real.clone();
            var visual=overlay.apply(real,skin,EquipmentSlot.CHEST,"test:chestplate");
            require(real.equals(before),"Input mutated");checks++;
            require(visual.getType()==real.getType(),"Material changed");checks++;
            for(var type:new io.papermc.paper.datacomponent.DataComponentType.Valued<?>[]{DataComponentTypes.ATTRIBUTE_MODIFIERS,DataComponentTypes.ENCHANTMENTS,DataComponentTypes.DAMAGE,DataComponentTypes.MAX_DAMAGE,DataComponentTypes.CUSTOM_NAME}) {
                require(java.util.Objects.equals(real.getData(type),visual.getData(type)),"Gameplay component changed: "+type);checks++;
            }
            require(overlay.restore(visual).equals(real),"Exact restore failed");checks++;
            visual.setData(DataComponentTypes.DAMAGE,18);
            var expected=real.clone();expected.setData(DataComponentTypes.DAMAGE,18);
            require(overlay.restore(visual).equals(expected),"Damage while worn was rolled back");checks++;
            visual.addEnchantment(Enchantment.MENDING,1);expected.addEnchantment(Enchantment.MENDING,1);
            require(overlay.restore(visual).equals(expected),"Enchantment while worn was rolled back");checks++;
            var again=overlay.apply(visual,skin,EquipmentSlot.CHEST,"other:chestplate");
            require(overlay.restore(again).equals(expected),"Switching skin nested/corrupted backup");checks++;
        }
        ItemStack elytra=new ItemStack(Material.ELYTRA);
        require(overlay.apply(elytra,skin,EquipmentSlot.CHEST,"test").equals(elytra),"Elytra changed");checks++;
        ItemStack sword=new ItemStack(Material.NETHERITE_SWORD);
        require(overlay.apply(sword,skin,EquipmentSlot.CHEST,"test").equals(sword),"Non-armor changed");checks++;
        require(overlay.apply(null,skin,EquipmentSlot.CHEST,"test")==null,"Armor invented on empty slot");checks++;
        return "VisualOverlayChecks: "+checks+" checks passed (synthetic items only).";
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
