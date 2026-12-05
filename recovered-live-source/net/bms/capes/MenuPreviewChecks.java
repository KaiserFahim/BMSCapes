/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemAttributeModifiers;
import java.util.List;
import net.bms.capes.MenuPreviews;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class MenuPreviewChecks {
    private MenuPreviewChecks() {
    }

    public static String run() {
        int n = 0;
        NamespacedKey namespacedKey = new NamespacedKey("bms_test", "menu_preview");
        NamespacedKey namespacedKey2 = new NamespacedKey("bms_test", "old_template_identity");
        for (Material material : new ItemStack[]{Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE, Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, Material.NETHERITE_SWORD, Material.NETHERITE_SPEAR, Material.NETHERITE_AXE, Material.NETHERITE_PICKAXE, Material.NETHERITE_SHOVEL, Material.NETHERITE_HOE, Material.BOW, Material.CROSSBOW, Material.SHIELD, Material.FISHING_ROD, Material.MACE, Material.PAPER}) {
            ItemStack itemStack = new ItemStack(material);
            itemStack.addUnsafeEnchantment(Enchantment.PROTECTION, 10);
            itemStack.addUnsafeEnchantment(Enchantment.SHARPNESS, 10);
            itemStack.setData(DataComponentTypes.ITEM_MODEL, (Object)Key.key((String)"bms_test:cosmetic_art"));
            itemStack.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, (Object)true);
            itemStack.setData(DataComponentTypes.MAX_STACK_SIZE, (Object)1);
            itemStack.setData(DataComponentTypes.MAX_DAMAGE, (Object)999);
            itemStack.setData(DataComponentTypes.DAMAGE, (Object)100);
            ItemMeta itemMeta = itemStack.getItemMeta();
            itemMeta.setDisplayName("Old max-enchanted reward");
            itemMeta.setLore(List.of("Old weapon/armor stats"));
            itemMeta.getPersistentDataContainer().set(namespacedKey2, PersistentDataType.STRING, (Object)"do not copy");
            itemStack.setItemMeta(itemMeta);
            ItemStack itemStack2 = itemStack.clone();
            ItemStack itemStack3 = MenuPreviews.icon(namespacedKey, material, itemStack, "Cosmetic preview", List.of("Appearance only"));
            MenuPreviewChecks.require(itemStack.equals((Object)itemStack2), "Template mutated");
            ++n;
            MenuPreviewChecks.require(itemStack3.getType() == Material.PAPER && itemStack3.getAmount() == 1, "Preview is functional equipment");
            ++n;
            MenuPreviewChecks.require(itemStack3.getEnchantments().isEmpty(), "Template enchants copied");
            ++n;
            ItemAttributeModifiers itemAttributeModifiers = (ItemAttributeModifiers)itemStack3.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            MenuPreviewChecks.require(itemAttributeModifiers == null || itemAttributeModifiers.modifiers().isEmpty(), "Preview has armor/weapon attributes");
            ++n;
            for (DataComponentType dataComponentType : new DataComponentType[]{DataComponentTypes.EQUIPPABLE, DataComponentTypes.GLIDER, DataComponentTypes.MAX_DAMAGE, DataComponentTypes.DAMAGE, DataComponentTypes.TOOL, DataComponentTypes.KINETIC_WEAPON, DataComponentTypes.PIERCING_WEAPON, DataComponentTypes.WEAPON, DataComponentTypes.ATTACK_RANGE, DataComponentTypes.STORED_ENCHANTMENTS}) {
                MenuPreviewChecks.require(!itemStack3.hasData(dataComponentType), "Preview inherited gameplay component: " + String.valueOf(dataComponentType));
                ++n;
            }
            MenuPreviewChecks.require(Boolean.FALSE.equals(itemStack3.getData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE)), "Preview still glints");
            ++n;
            MenuPreviewChecks.require(((Key)itemStack3.getData(DataComponentTypes.ITEM_MODEL)).equals(itemStack.getData(DataComponentTypes.ITEM_MODEL)), "Preview model missing");
            ++n;
            MenuPreviewChecks.require(itemStack3.getItemMeta().getDisplayName().equals("Cosmetic preview"), "Template name copied");
            ++n;
            MenuPreviewChecks.require(itemStack3.getItemMeta().getLore().equals(List.of("Appearance only")), "Template lore copied");
            ++n;
            MenuPreviewChecks.require(!itemStack3.getPersistentDataContainer().has(namespacedKey2), "Template custom identity copied");
            ++n;
            MenuPreviewChecks.require(MenuPreviews.marked(itemStack3, namespacedKey), "Preview marker missing");
            ++n;
            MenuPreviewChecks.require(!MenuPreviews.marked(itemStack, namespacedKey), "Real item classified as preview");
            ++n;
            MenuPreviewChecks.require(MenuPreviews.marked(itemStack3.clone(), namespacedKey), "Clone lost its escape-guard marker");
            ++n;
        }
        ItemStack itemStack = MenuPreviews.icon(namespacedKey, Material.NETHERITE_CHESTPLATE, null, "Button", List.of());
        MenuPreviewChecks.require(itemStack.getType() == Material.PAPER, "Fallback button has armor material");
        ++n;
        MenuPreviewChecks.require(Key.key((String)"minecraft:netherite_chestplate").equals(itemStack.getData(DataComponentTypes.ITEM_MODEL)), "Fallback artwork missing");
        ++n;
        MenuPreviewChecks.require(!MenuPreviews.marked(null, namespacedKey), "Null classified as preview");
        ++n;
        MenuPreviewChecks.require(!MenuPreviews.marked(new ItemStack(Material.AIR), namespacedKey), "Air classified as preview");
        ++n;
        MenuPreviewChecks.require(!MenuPreviews.marked(new ItemStack(Material.PAPER), namespacedKey), "Ordinary paper classified as preview");
        return "MenuPreviewChecks: " + ++n + " checks passed (synthetic stacks only).";
    }

    private static void require(boolean bl, String string) {
        if (!bl) {
            throw new AssertionError((Object)string);
        }
    }
}

