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
        // Deliberately taint the old template: a skin must NEVER donate these.
        skin.addUnsafeEnchantment(Enchantment.PROTECTION,10);
        skin.addUnsafeEnchantment(Enchantment.THORNS,10);
        skin.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS,io.papermc.paper.datacomponent.item.ItemAttributeModifiers.itemAttributes().build());
        skin.setData(DataComponentTypes.MAX_DAMAGE,999);
        skin.setData(DataComponentTypes.DAMAGE,100);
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
        // New sets use a real3D item helmet instead of an equipment texture.
        // Test this separate rendering path on actual server component objects.
        var head=new ItemStack(Material.LEATHER_HELMET);
        head.setData(DataComponentTypes.EQUIPPABLE,head.getData(DataComponentTypes.EQUIPPABLE).toBuilder().assetId(null).build());
        head.setData(DataComponentTypes.ITEM_MODEL,Key.key("bms_dark_loyal:dark_loyal_helmet"));
        head.addUnsafeEnchantment(Enchantment.PROTECTION,10);
        for(Material type:new Material[]{Material.LEATHER_HELMET,Material.IRON_HELMET,Material.DIAMOND_HELMET,Material.NETHERITE_HELMET}) {
            var real=new ItemStack(type);real.addEnchantment(Enchantment.UNBREAKING,3);
            real.setData(DataComponentTypes.DAMAGE,17);
            var before=real.clone();
            var visual=overlay.apply(real,head,EquipmentSlot.HEAD,"dark_loyal:helmet");
            require(real.equals(before),"3D helmet input changed");checks++;
            require(visual.getData(DataComponentTypes.EQUIPPABLE).assetId()==null,"3D helmet retained a native equipment asset");checks++;
            require(visual.getData(DataComponentTypes.ITEM_MODEL).equals(head.getData(DataComponentTypes.ITEM_MODEL)),"3D helmet model missing");checks++;
            for(var component:new io.papermc.paper.datacomponent.DataComponentType.Valued<?>[]{DataComponentTypes.ATTRIBUTE_MODIFIERS,DataComponentTypes.ENCHANTMENTS,DataComponentTypes.DAMAGE,DataComponentTypes.MAX_DAMAGE}) {
                require(java.util.Objects.equals(real.getData(component),visual.getData(component)),"3D helmet changed gameplay "+component);checks++;
            }
            require(overlay.restore(visual).equals(real),"3D helmet restore failed");checks++;
            var body=overlay.apply(visual,skin,EquipmentSlot.CHEST,"wrong slot");
            require(body.equals(real),"Wrong-slot skin did not restore helmet");checks++;
        }
        ItemStack elytra=new ItemStack(Material.ELYTRA);
        var wingSkin=elytra.clone();
        wingSkin.setData(DataComponentTypes.EQUIPPABLE,wingSkin.getData(DataComponentTypes.EQUIPPABLE).toBuilder().assetId(Key.key("bms_elytra_skins:allay_elytra")).build());
        wingSkin.setData(DataComponentTypes.ITEM_MODEL,Key.key("bms_elytra_skins:allay_elytra"));
        wingSkin.addUnsafeEnchantment(Enchantment.PROTECTION,10);
        var realWing=elytra.clone();realWing.addEnchantment(Enchantment.UNBREAKING,3);realWing.setData(DataComponentTypes.DAMAGE,17);
        var shownWing=overlay.apply(realWing,wingSkin,EquipmentSlot.CHEST,"allay:elytra");
        require(shownWing.getData(DataComponentTypes.EQUIPPABLE).assetId().equals(Key.key("bms_elytra_skins:allay_elytra")),"Elytra skin missing");checks++;
        require(shownWing.hasData(DataComponentTypes.GLIDER),"Elytra lost flight");checks++;
        require(shownWing.getEnchantments().equals(realWing.getEnchantments()),"Elytra acquired template enchants");checks++;
        require(overlay.restore(shownWing).equals(realWing),"Elytra restore failed");checks++;
        shownWing.setData(DataComponentTypes.DAMAGE,22);realWing.setData(DataComponentTypes.DAMAGE,22);
        require(overlay.restore(shownWing).equals(realWing),"Elytra durability rolled back");checks++;
        require(overlay.apply(new ItemStack(Material.IRON_CHESTPLATE),wingSkin,EquipmentSlot.CHEST,"test").getType()==Material.IRON_CHESTPLATE,"Elytra created from armor");checks++;
        ItemStack unenchanted=new ItemStack(Material.IRON_CHESTPLATE);
        var appearance=overlay.apply(unenchanted,skin,EquipmentSlot.CHEST,"test:plain");
        require(appearance.getEnchantments().isEmpty(),"Unenchanted armor gained template enchants");checks++;
        require(overlay.restore(appearance).equals(unenchanted),"Plain armor changed");checks++;
        require(overlay.apply(elytra,skin,EquipmentSlot.CHEST,"test").equals(elytra),"Elytra changed");checks++;
        ItemStack sword=new ItemStack(Material.NETHERITE_SWORD);
        require(overlay.apply(sword,skin,EquipmentSlot.CHEST,"test").equals(sword),"Non-armor changed");checks++;
        require(overlay.apply(null,skin,EquipmentSlot.CHEST,"test")==null,"Armor invented on empty slot");checks++;
        for(Material type:new Material[]{Material.STONE_SWORD,Material.IRON_SPEAR,Material.DIAMOND_AXE,Material.NETHERITE_PICKAXE,
                Material.IRON_SHOVEL,Material.GOLDEN_HOE,Material.MACE,Material.BOW,Material.CROSSBOW,Material.SHIELD,Material.FISHING_ROD}) {
            String kind=WardrobeLogic.heldKind(type.name());
            ItemStack real=new ItemStack(type);real.addEnchantment(Enchantment.UNBREAKING,3);
            real.setData(DataComponentTypes.DAMAGE,17);real.setData(DataComponentTypes.MAX_DAMAGE,777);
            var before=real.clone();
            ItemStack model=real.clone();model.setData(DataComponentTypes.ITEM_MODEL,Key.key("bms_soul_skull:soul_skull_"+kind));
            model.removeEnchantments();model.addUnsafeEnchantment(Enchantment.SHARPNESS,10);
            model.setData(DataComponentTypes.ATTRIBUTE_MODIFIERS,io.papermc.paper.datacomponent.item.ItemAttributeModifiers.itemAttributes().build());
            model.setData(DataComponentTypes.MAX_DAMAGE,999);model.setData(DataComponentTypes.DAMAGE,100);
            var visual=overlay.applyHeld(real,model,kind,"test:"+kind);
            require(real.equals(before),"Held input mutated");checks++;
            require(visual.getType()==real.getType(),"Held material changed");checks++;
            require(visual.getData(DataComponentTypes.ITEM_MODEL).equals(model.getData(DataComponentTypes.ITEM_MODEL)),"Held model not applied");checks++;
            for(var component:new io.papermc.paper.datacomponent.DataComponentType.Valued<?>[]{DataComponentTypes.ATTRIBUTE_MODIFIERS,
                    DataComponentTypes.ENCHANTMENTS,DataComponentTypes.DAMAGE,DataComponentTypes.MAX_DAMAGE,DataComponentTypes.EQUIPPABLE,
                    DataComponentTypes.WEAPON,DataComponentTypes.KINETIC_WEAPON,DataComponentTypes.PIERCING_WEAPON,DataComponentTypes.ATTACK_RANGE,DataComponentTypes.CHARGED_PROJECTILES}) {
                require(java.util.Objects.equals(real.getData(component),visual.getData(component)),"Held gameplay component changed: "+component);checks++;
            }
            require(overlay.restore(visual).equals(real),"Held exact restore failed");checks++;
            visual.setData(DataComponentTypes.DAMAGE,18);var expected=real.clone();expected.setData(DataComponentTypes.DAMAGE,18);
            require(overlay.restore(visual).equals(expected),"Held durability loss rolled back");checks++;
            var again=overlay.applyHeld(visual,model,kind,"other:"+kind);
            require(overlay.restore(again).equals(expected),"Held reskin corrupted backup");checks++;
            require(overlay.applyHeld(visual,new ItemStack(Material.APPLE),kind,"bad").equals(expected),"Incompatible skin retained");checks++;
        }
        return "VisualOverlayChecks: "+checks+" checks passed (synthetic items only).";
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
