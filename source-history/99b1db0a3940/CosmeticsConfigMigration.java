package net.bms.capes;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** One-time additions only; never reset an administrator's set or alignment. */
final class CosmeticsConfigMigration {
    private CosmeticsConfigMigration() {}

    static boolean apply(YamlConfiguration config, YamlConfiguration defaults) {
        int version=config.getInt("schema-version",1);
        if(version>=3)return false;
        if(version<2) {
            for(String id:java.util.List.of("soul_skull","cursed_archivist")) {
                if(!config.isConfigurationSection("sets."+id))continue;
                for(String part:WardrobeLogic.PARTS) {
                    String path="sets."+id+".items."+part;
                    if(!config.contains(path) && defaults.contains(path))config.set(path,defaults.getString(path));
                }
            }
        }
        String path="sets.herald_of_light";
        // Respect even an explicitly disabled or partial custom definition.
        // Do not replace a malformed parent scalar with a fresh sets section.
        if((!config.contains("sets") || config.isConfigurationSection("sets")) && !config.contains(path)) {
            ConfigurationSection source=defaults.getConfigurationSection(path);
            if(source!=null)for(var entry:source.getValues(true).entrySet()) {
                if(!(entry.getValue() instanceof ConfigurationSection))config.set(path+"."+entry.getKey(),entry.getValue());
            }
        }
        config.set("schema-version",3);
        return true;
    }
}
