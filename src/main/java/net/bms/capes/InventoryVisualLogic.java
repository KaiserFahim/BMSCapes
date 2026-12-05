package net.bms.capes;

import java.util.*;

/** Inventory presentation policy and bounded canonical-prediction history. */
public final class InventoryVisualLogic {
    private InventoryVisualLogic() {}
    public static String part(String material) {
        if("ELYTRA".equals(material))return "elytra";
        String held=WardrobeLogic.heldKind(material);
        if(held!=null || material==null)return held;
        String[] bits=material.split("_",2);
        if(bits.length!=2 || !Set.of("LEATHER","CHAINMAIL","COPPER","IRON","GOLDEN","DIAMOND","NETHERITE","TURTLE").contains(bits[0]))return null;
        return switch(bits[1]) {case "HELMET"->"helmet";case "CHESTPLATE"->"chestplate";case "LEGGINGS"->"leggings";case "BOOTS"->"boots";default->null;};
    }
    public record Fingerprint(String item,Map<String,Integer> added,Set<String> removed) {
        public Fingerprint {added=Map.copyOf(added);removed=Set.copyOf(removed);}
    }
    /** patched=false: inherited default; patched=true/value=null: explicitly removed. */
    public record ModelPatch(boolean patched,String value) {}
    public record Mapping(Fingerprint original,ModelPatch model) {}
    public static final class Ledger {
        private final int limit;
        private final LinkedHashMap<Fingerprint,Mapping> values=new LinkedHashMap<>(16,.75f,true);
        public Ledger(int limit){if(limit<1)throw new IllegalArgumentException();this.limit=limit;}
        public synchronized void remember(Fingerprint shown,Fingerprint original,ModelPatch model) {
            Mapping before=values.get(shown);
            // Two indistinguishable presentations cannot identify which real
            // custom item was moved. Leave that case to native server resync.
            Mapping next=before!=null && (before.original==null || !before.original.equals(original))
                    ?new Mapping(null,null):new Mapping(original,model);
            values.put(shown,next);
            while(values.size()>limit)values.remove(values.keySet().iterator().next());
        }
        public synchronized Mapping find(Fingerprint shown) {
            Mapping result=values.get(shown);
            return result==null || result.original==null || result.original.equals(shown)?null:result;
        }
        public synchronized int size(){return values.size();}
    }
}
