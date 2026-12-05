package net.bms.capes;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.key.Key;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/** Startup/admin-only checks using synthetic stacks; never grants an item. */
public final class MenuPreviewChecks {
    private MenuPreviewChecks() {}
    public static String run() {
        int checks=0;
        var marker=new NamespacedKey("bms_test","menu_preview");
        var identity=new NamespacedKey("bms_test","old_template_identity");
        for(Material type:new Material[]{Material.NETHERITE_HELMET,Material.NETHERITE_CHESTPLATE,
                Material.NETHERITE_LEGGINGS,Material.NETHERITE_BOOTS,Material.NETHERITE_SWORD,
                Material.NETHERITE_SPEAR,Material.NETHERITE_AXE,Material.NETHERITE_PICKAXE,
                Material.NETHERITE_SHOVEL,Material.NETHERITE_HOE,Material.BOW,Material.CROSSBOW,
                Material.SHIELD,Material.FISHING_ROD,Material.MACE,Material.PAPER}) {
            var template=new ItemStack(type);
            template.addUnsafeEnchantment(Enchantment.PROTECTION,10);
            template.addUnsafeEnchantment(Enchantment.SHARPNESS,10);
            template.setData(DataComponentTypes.ITEM_MODEL,Key.key("bms_test:cosmetic_art"));
            template.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE,true);
            template.setData(DataComponentTypes.MAX_STACK_SIZE,1);
            template.setData(DataComponentTypes.MAX_DAMAGE,999);
            template.setData(DataComponentTypes.DAMAGE,100);
            var oldMeta=template.getItemMeta();oldMeta.setDisplayName("Old max-enchanted reward");
            oldMeta.setLore(List.of("Old weapon/armor stats"));
            oldMeta.getPersistentDataContainer().set(identity,PersistentDataType.STRING,"do not copy");
            template.setItemMeta(oldMeta);
            var before=template.clone();
            var icon=MenuPreviews.icon(marker,type,template,"Cosmetic preview",List.of("Appearance only"));
            require(template.equals(before),"Template mutated");checks++;
            require(icon.getType()==Material.PAPER && icon.getAmount()==1,"Preview is functional equipment");checks++;
            require(icon.getEnchantments().isEmpty(),"Template enchants copied");checks++;
            var attributes=icon.getData(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            require(attributes==null || attributes.modifiers().isEmpty(),"Preview has armor/weapon attributes");checks++;
            for(var component:new io.papermc.paper.datacomponent.DataComponentType[]{
                    DataComponentTypes.EQUIPPABLE,DataComponentTypes.GLIDER,DataComponentTypes.MAX_DAMAGE,
                    DataComponentTypes.DAMAGE,DataComponentTypes.TOOL,DataComponentTypes.KINETIC_WEAPON,
                    DataComponentTypes.PIERCING_WEAPON,DataComponentTypes.WEAPON,DataComponentTypes.ATTACK_RANGE,DataComponentTypes.STORED_ENCHANTMENTS}) {
                require(!icon.hasData(component),"Preview inherited gameplay component: "+component);checks++;
            }
            require(Boolean.FALSE.equals(icon.getData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE)),"Preview still glints");checks++;
            require(icon.getData(DataComponentTypes.ITEM_MODEL).equals(template.getData(DataComponentTypes.ITEM_MODEL)),"Preview model missing");checks++;
            require(icon.getItemMeta().getDisplayName().equals("Cosmetic preview"),"Template name copied");checks++;
            require(icon.getItemMeta().getLore().equals(List.of("Appearance only")),"Template lore copied");checks++;
            require(!icon.getPersistentDataContainer().has(identity),"Template custom identity copied");checks++;
            require(MenuPreviews.marked(icon,marker),"Preview marker missing");checks++;
            require(!MenuPreviews.marked(template,marker),"Real item classified as preview");checks++;
            require(MenuPreviews.marked(icon.clone(),marker),"Clone lost its escape-guard marker");checks++;
        }
        var fallback=MenuPreviews.icon(marker,Material.NETHERITE_CHESTPLATE,null,"Button",List.of());
        require(fallback.getType()==Material.PAPER,"Fallback button has armor material");checks++;
        require(Key.key("minecraft:netherite_chestplate").equals(fallback.getData(DataComponentTypes.ITEM_MODEL)),"Fallback artwork missing");checks++;
        require(!MenuPreviews.marked(null,marker),"Null classified as preview");checks++;
        require(!MenuPreviews.marked(new ItemStack(Material.AIR),marker),"Air classified as preview");checks++;
        require(!MenuPreviews.marked(new ItemStack(Material.PAPER),marker),"Ordinary paper classified as preview");checks++;
        return "MenuPreviewChecks: "+checks+" checks passed (synthetic stacks only).";
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
}
