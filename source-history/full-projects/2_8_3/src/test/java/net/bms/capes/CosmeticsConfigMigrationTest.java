package net.bms.capes;
import java.nio.file.*;
import java.io.StringReader;
import java.util.*;
import org.bukkit.configuration.file.YamlConfiguration;

public final class CosmeticsConfigMigrationTest {
    static int checks;
    static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
    public static void main(String[] args)throws Exception {
        var defaults=YamlConfiguration.loadConfiguration(Path.of(args[0]).toFile());
        var legacy=YamlConfiguration.loadConfiguration(Path.of(args[1]).toFile());
        for(int schema:new int[]{1,2,3,4}) {
            var old=YamlConfiguration.loadConfiguration(new StringReader(legacy.saveToString()));
            old.set("schema-version",schema);old.set("sets.herald_of_light.name","Old herald");
            old.set("sets.soul_skull.back.reference.offset-z",.123);old.set("sets.cursed_archivist.enabled",false);
            old.set("sets.private_set.items.mace","private:mace");
            var before=YamlConfiguration.loadConfiguration(new StringReader(old.saveToString()));
            check(CosmeticsConfigMigration.apply(old,defaults),"migration executes");
            check(old.getInt("schema-version")==6,"schema6");
            check(!old.contains("sets.herald_of_light"),"removed Herald");
            for(String key:before.getKeys(true))if(!before.isConfigurationSection(key) && !key.equals("schema-version") && !key.startsWith("sets.herald_of_light"))
                check(Objects.equals(before.get(key),old.get(key)),"preserve "+key);
            for(String id:List.of("imperial_drakegoat","dragon_mecha_overlord","dark_loyal")) {
                for(String key:defaults.getConfigurationSection("sets."+id).getKeys(true)) {
                    String path="sets."+id+"."+key;
                    if(!defaults.isConfigurationSection(path))check(Objects.equals(old.get(path),defaults.get(path)),"add "+path);
                }
                check(old.getString("sets."+id+".items.mace").endsWith("_mace"),"mace config");
            }
            String saved=old.saveToString();check(!CosmeticsConfigMigration.apply(old,defaults),"one time");
            check(saved.equals(old.saveToString()),"unchanged second pass");
            var round=YamlConfiguration.loadConfiguration(new StringReader(saved));
            check(round.getDouble("sets.soul_skull.back.reference.offset-z")==.123,"serialized alignment");
            check(!round.getBoolean("sets.cursed_archivist.enabled"),"serialized disabled");
            old.set("sets.dark_loyal",null);CosmeticsConfigMigration.apply(old,defaults);
            check(!old.contains("sets.dark_loyal"),"honor later deletion");
        }
        for(String id:List.of("imperial_drakegoat","dragon_mecha_overlord","dark_loyal")) {
            var custom=new YamlConfiguration();custom.set("schema-version",4);
            custom.set("sets."+id+".enabled",false);custom.set("sets."+id+".items.helmet","custom:helmet");
            custom.set("sets."+id+".back.reference.offset-z",.75);
            CosmeticsConfigMigration.apply(custom,defaults);
            check(!custom.getBoolean("sets."+id+".enabled"),"disabled set retained");
            check(custom.getString("sets."+id+".items.helmet").equals("custom:helmet"),"custom model retained");
            check(custom.getDouble("sets."+id+".back.reference.offset-z")==.75,"fit retained");
            check(!custom.contains("sets."+id+".items.mace"),"partial custom set not expanded");
        }
        var malformed=new YamlConfiguration();malformed.set("sets","invalid custom scalar");
        CosmeticsConfigMigration.apply(malformed,defaults);check(malformed.getString("sets").equals("invalid custom scalar"),"invalid parent preserved");
        for(String id:List.of("soul_skull","cursed_archivist")) {
            var current=YamlConfiguration.loadConfiguration(new StringReader(defaults.saveToString()));
            current.set("schema-version",5);current.set("sets."+id+".items.mace",null);
            current.set("sets."+id+".enabled",false);current.set("sets.dark_loyal",null);
            current.set("sets.imperial_drakegoat",null);
            current.set("sets.dragon_mecha_overlord",null);
            current.set("sets."+id+".back.reference.offset-z",.876);
            String other=id.equals("soul_skull")?"cursed_archivist":"soul_skull";
            current.set("sets."+other+".items.mace","private:custom_mace");
            check(CosmeticsConfigMigration.apply(current,defaults),"schema5 upgrade");
            check(current.getInt("schema-version")==6,"schema6 upgrade");
            check(current.getString("sets."+id+".items.mace").equals("bms_"+id+":"+id+"_mace"),"new mace default");
            check(current.getString("sets."+other+".items.mace").equals("private:custom_mace"),"custom mace retained");
            check(!current.getBoolean("sets."+id+".enabled"),"disabled original set retained");
            for(String deleted:List.of("dark_loyal","imperial_drakegoat","dragon_mecha_overlord"))
                check(!current.contains("sets."+deleted),"schema5 deleted set stays removed");
            var round=YamlConfiguration.loadConfiguration(new StringReader(current.saveToString()));
            check(round.getDouble("sets."+id+".back.reference.offset-z")==.876,"fit preserved in serialization");
            current.set("sets."+id+".items.mace",null);
            check(!CosmeticsConfigMigration.apply(current,defaults),"schema6 only once");
            check(!current.contains("sets."+id+".items.mace"),"later mace deletion respected");
            var absent=new YamlConfiguration();absent.set("schema-version",5);
            CosmeticsConfigMigration.apply(absent,defaults);
            check(!absent.contains("sets."+id),"absent original set stays absent");
            var scalar=new YamlConfiguration();scalar.set("schema-version",5);scalar.set("sets."+id+".items","custom scalar");
            CosmeticsConfigMigration.apply(scalar,defaults);
            check(scalar.getString("sets."+id+".items").equals("custom scalar"),"malformed items parent preserved");
        }
        var future=new YamlConfiguration();future.set("schema-version",7);future.set("sets.herald_of_light.name","manually managed");
        check(!CosmeticsConfigMigration.apply(future,defaults),"future schema not overwritten");
        System.out.println("CosmeticsConfigMigrationTest: "+checks+" checks passed");
    }
}
