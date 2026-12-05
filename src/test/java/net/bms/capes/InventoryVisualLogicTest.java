package net.bms.capes;

import java.util.*;

public final class InventoryVisualLogicTest {
    static int checks;
    static void check(boolean value){checks++;if(!value)throw new AssertionError("Inventory view check "+checks);}
    static InventoryVisualLogic.Fingerprint key(String item,int model,int damage) {
        return new InventoryVisualLogic.Fingerprint(item,Map.of("minecraft:item_model",model,"minecraft:damage",damage),Set.of());
    }
    public static void main(String[] args) {
        for(String tier:List.of("LEATHER","CHAINMAIL","COPPER","IRON","GOLDEN","DIAMOND","NETHERITE"))
            for(String part:List.of("HELMET","CHESTPLATE","LEGGINGS","BOOTS"))
                check(InventoryVisualLogic.part(tier+"_"+part).equals(part.toLowerCase(Locale.ROOT)));
        check(InventoryVisualLogic.part("TURTLE_HELMET").equals("helmet"));
        for(String tier:List.of("WOODEN","STONE","COPPER","IRON","GOLDEN","DIAMOND","NETHERITE"))
            for(String part:List.of("SWORD","SPEAR","AXE","PICKAXE","SHOVEL","HOE"))
                check(InventoryVisualLogic.part(tier+"_"+part).equals(part.toLowerCase(Locale.ROOT)));
        for(String item:List.of("BOW","CROSSBOW","SHIELD","FISHING_ROD"))check(InventoryVisualLogic.part(item)!=null);
        check(InventoryVisualLogic.part("MACE").equals("mace"));
        for(String item:List.of("PAPER","TRIDENT","DIAMOND_BLOCK","IRON_INGOT","AIR","LEATHER_HORSE_ARMOR","STONE_HELMET","NETHERITE_FAKE_SWORD"))check(InventoryVisualLogic.part(item)==null);
        check(InventoryVisualLogic.part("ELYTRA").equals("elytra"));
        check(InventoryVisualLogic.part(null)==null);
        var real=key("sword",1,30);var view=key("sword",2,30);var patch=new InventoryVisualLogic.ModelPatch(false,null);
        var owner=new InventoryVisualLogic.Ledger(8);var other=new InventoryVisualLogic.Ledger(8);
        owner.remember(view,real,patch);
        check(owner.find(view).original().equals(real));
        check(other.find(view)==null); // Another viewer cannot inherit an owner's preview.
        check(owner.find(key("sword",2,31))==null); // Never roll back new durability.
        check(owner.find(key("pickaxe",2,30))==null); // Never turn one item type into another.
        check(owner.find(view).model().equals(patch));
        owner.remember(view,real,patch);check(owner.find(view)!=null);
        owner.remember(view,key("sword",3,30),new InventoryVisualLogic.ModelPatch(true,"other:model"));
        check(owner.find(view)==null); // Ambiguous custom models require native server resync.
        owner.remember(view,real,patch);check(owner.find(view)==null); // Cannot silently un-poison ambiguity.
        var genuine=new InventoryVisualLogic.Ledger(8);genuine.remember(view,real,patch);
        genuine.remember(view,view,new InventoryVisualLogic.ModelPatch(true,"skin:model"));check(genuine.find(view)==null);
        var removed=new InventoryVisualLogic.ModelPatch(true,null);
        check(!removed.equals(patch));
        var bounded=new InventoryVisualLogic.Ledger(3);
        for(int i=0;i<10;i++){bounded.remember(key("sword",i,0),key("sword",100+i,0),patch);check(bounded.size()<=3);}
        check(bounded.find(key("sword",0,0))==null);check(bounded.find(key("sword",9,0))!=null);
        Map<String,Integer> mutable=new HashMap<>(Map.of("minecraft:item_model",4));
        Set<String> deletions=new HashSet<>();var frozen=new InventoryVisualLogic.Fingerprint("sword",mutable,deletions);
        mutable.clear();deletions.add("minecraft:damage");check(frozen.added().size()==1 && frozen.removed().isEmpty());
        System.out.println("InventoryVisualLogicTest: "+checks+" checks passed");
    }
}
