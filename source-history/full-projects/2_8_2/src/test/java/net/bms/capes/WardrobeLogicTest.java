package net.bms.capes;
import java.util.*;
public final class WardrobeLogicTest {
    static int checks;
    static void check(boolean value) {checks++;if(!value)throw new AssertionError("check "+checks);}
    public static void main(String[] args) {
        var sets=Set.of("soul_skull","cursed_archivist");
        for(String part:WardrobeLogic.PARTS) {
            String node="bms.cosmetics.soul_skull."+part;
            check(WardrobeLogic.permission("soul_skull",part).equals(node));
            check(WardrobeLogic.canWear("soul_skull",part,node::equals));
            check(!WardrobeLogic.canWear("cursed_archivist",part,node::equals));
        }
        var selected=Map.of("helmet","soul_skull","chestplate","cursed_archivist","wings","soul_skull");
        var allowed=WardrobeLogic.allowed(selected,sets,s->s.equals("bms.cosmetics.soul_skull.helmet"));
        check(allowed.equals(Map.of("helmet","soul_skull")));
        check(selected.size()==3); // Revocation does not erase a saved selection.
        check(WardrobeLogic.allowed(selected,sets,s->false).isEmpty());
        check(WardrobeLogic.allowed(selected,sets,s->true).equals(selected));
        check(WardrobeLogic.sanitize(Map.of("helmet","gone","trident","soul_skull"),sets).isEmpty());
        check(WardrobeLogic.sanitize(Map.of("helmet","soul_skull"),sets).size()==1);
        check(WardrobeLogic.page(-1,1,36)==0);
        check(WardrobeLogic.page(99,73,36)==2);
        check(WardrobeLogic.page(1,0,36)==0);
        check(WardrobeLogic.page(1,36,36)==0);
        check(WardrobeLogic.page(1,37,36)==1);
        for(String bad:List.of("../escape","Soul Skull","*","","soul.skull","a".repeat(49)))check(!WardrobeLogic.validId(bad));
        boolean rejected=false;try{WardrobeLogic.permission("soul_skull","trident");}catch(IllegalArgumentException ex){rejected=true;}check(rejected);
        check(WardrobeLogic.heldKind("NETHERITE_PICKAXE").equals("pickaxe"));
        check(WardrobeLogic.heldKind("NETHERITE_AXE").equals("axe"));
        check(WardrobeLogic.heldKind("CROSSBOW").equals("crossbow"));
        check(WardrobeLogic.heldKind("FISHING_ROD").equals("fishingrod"));
        for(String tier:List.of("WOODEN","STONE","COPPER","IRON","GOLDEN","DIAMOND","NETHERITE"))
            for(String kind:List.of("SWORD","SPEAR","AXE","PICKAXE","SHOVEL","HOE")) {
                check(WardrobeLogic.heldKind(tier+"_"+kind).equals(kind.toLowerCase(Locale.ROOT)));
                check(WardrobeLogic.compatibleHeld(tier+"_"+kind,"NETHERITE_"+kind,kind.toLowerCase(Locale.ROOT)));
            }
        for(String bad:List.of("NETHERITE_HELMET","IRON_INGOT","DIAMOND_BLOCK","BLAZE_ROD","TRIDENT","AIR","NETHERITE_FAKE_SWORD"))check(WardrobeLogic.heldKind(bad)==null);
        check(WardrobeLogic.heldKind(null)==null);
        check(!WardrobeLogic.compatibleHeld("NETHERITE_AXE","NETHERITE_PICKAXE","axe"));
        check(!WardrobeLogic.compatibleHeld("BOW","CROSSBOW","bow"));
        check(!WardrobeLogic.compatibleHeld("NETHERITE_SWORD","NETHERITE_SPEAR","sword"));
        var mixed=Map.of("sword","soul_skull","pickaxe","cursed_archivist");
        check(WardrobeLogic.allowed(mixed,sets,s->s.equals("bms.cosmetics.soul_skull.sword")).equals(Map.of("sword","soul_skull")));
        check(WardrobeLogic.allowed(mixed,sets,s->true).equals(mixed));
        check(WardrobeLogic.backChoice(true,"off")==false);
        check(WardrobeLogic.backChoice(false,"on"));
        check(!WardrobeLogic.backChoice(true,"toggle"));
        check(WardrobeLogic.backChoice(false,"toggle"));
        check(WardrobeLogic.backChoice(false,"ON"));
        rejected=false;try{WardrobeLogic.backChoice(true,"invalid");}catch(IllegalArgumentException ex){rejected=true;}check(rejected);
        check(WardrobeLogic.heldKind("MACE").equals("mace"));
        check(WardrobeLogic.compatibleHeld("MACE","MACE","mace"));
        check(!WardrobeLogic.compatibleHeld("MACE","NETHERITE_SWORD","mace"));
        check(!WardrobeLogic.compatibleHeld("NETHERITE_SWORD","MACE","sword"));
        var mace=Map.of("mace","dark_loyal");
        check(WardrobeLogic.allowed(mace,Set.of("dark_loyal"),s->s.equals("bms.cosmetics.dark_loyal.mace")).equals(mace));
        check(WardrobeLogic.allowed(mace,Set.of("dark_loyal"),s->false).isEmpty());
        check(WardrobeLogic.allowed(Map.of("mace","herald_of_light"),Set.of("dark_loyal"),s->true).isEmpty());
        System.out.println("WardrobeLogicTest: "+checks+" checks passed");
    }
}
