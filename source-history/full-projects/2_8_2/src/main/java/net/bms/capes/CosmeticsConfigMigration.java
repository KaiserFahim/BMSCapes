package net.bms.capes;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** One-time additions, with the user-requested removal of Herald of Light. */
final class CosmeticsConfigMigration {
    private CosmeticsConfigMigration() {}

    static boolean apply(YamlConfiguration config, YamlConfiguration defaults) {
        int version=config.getInt("schema-version",1);
        if(version>=6)return false;
        if(version<2) {
            for(String id:java.util.List.of("soul_skull","cursed_archivist")) {
                if(!config.isConfigurationSection("sets."+id))continue;
                for(String part:WardrobeLogic.PARTS) {
                    String path="sets."+id+".items."+part;
                    if(!config.contains(path) && defaults.contains(path))config.set(path,defaults.getString(path));
                }
            }
        }
        // Do not overwrite a malformed administrator-owned parent scalar.
        if(version<5 && (!config.contains("sets") || config.isConfigurationSection("sets"))) {
            config.set("sets.herald_of_light",null);
            for(String id:java.util.List.of("imperial_drakegoat","dragon_mecha_overlord","dark_loyal")) {
                String path="sets."+id;
                if(config.contains(path))continue;
                ConfigurationSection source=defaults.getConfigurationSection(path);
                if(source!=null)for(var entry:source.getValues(true).entrySet()) {
                    if(!(entry.getValue() instanceof ConfigurationSection))config.set(path+"."+entry.getKey(),entry.getValue());
                }
            }
        }
        for(String id:java.util.List.of("soul_skull","cursed_archivist")) {
            String set="sets."+id, items=set+".items", path=items+".mace";
            if(!config.isConfigurationSection(set))continue;
            if(config.contains(items) && !config.isConfigurationSection(items))continue;
            if(!config.contains(path) && defaults.isString(path))config.set(path,defaults.getString(path));
        }
        config.set("schema-version",6);
        return true;
    }
}
