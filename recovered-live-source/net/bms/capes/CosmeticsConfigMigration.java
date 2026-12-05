/*
 * Decompiled with CFR 0.152.
 */
package net.bms.capes;

import java.util.List;
import java.util.Map;
import net.bms.capes.WardrobeLogic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

final class CosmeticsConfigMigration {
    private CosmeticsConfigMigration() {
    }

    static boolean apply(YamlConfiguration yamlConfiguration, YamlConfiguration yamlConfiguration2) {
        Object object;
        Object object2;
        int n = yamlConfiguration.getInt("schema-version", 1);
        if (n >= 6) {
            return false;
        }
        if (n < 2) {
            for (String string : List.of("soul_skull", "cursed_archivist")) {
                if (!yamlConfiguration.isConfigurationSection("sets." + string)) continue;
                for (String object32 : WardrobeLogic.PARTS) {
                    object2 = "sets." + string + ".items." + object32;
                    if (yamlConfiguration.contains((String)object2) || !yamlConfiguration2.contains((String)object2)) continue;
                    yamlConfiguration.set((String)object2, (Object)yamlConfiguration2.getString((String)object2));
                }
            }
        }
        if (n < 5 && (!yamlConfiguration.contains("sets") || yamlConfiguration.isConfigurationSection("sets"))) {
            yamlConfiguration.set("sets.herald_of_light", null);
            for (String string : List.of("imperial_drakegoat", "dragon_mecha_overlord", "dark_loyal")) {
                ConfigurationSection configurationSection;
                object = "sets." + string;
                if (yamlConfiguration.contains((String)object) || (configurationSection = yamlConfiguration2.getConfigurationSection((String)object)) == null) continue;
                for (Map.Entry entry : configurationSection.getValues(true).entrySet()) {
                    if (entry.getValue() instanceof ConfigurationSection) continue;
                    yamlConfiguration.set((String)object + "." + (String)entry.getKey(), entry.getValue());
                }
            }
        }
        for (String string : List.of("soul_skull", "cursed_archivist")) {
            object = "sets." + string;
            String string2 = (String)object + ".items";
            object2 = string2 + ".mace";
            if (!yamlConfiguration.isConfigurationSection((String)object) || yamlConfiguration.contains(string2) && !yamlConfiguration.isConfigurationSection(string2) || yamlConfiguration.contains((String)object2) || !yamlConfiguration2.isString((String)object2)) continue;
            yamlConfiguration.set((String)object2, (Object)yamlConfiguration2.getString((String)object2));
        }
        yamlConfiguration.set("schema-version", (Object)6);
        return true;
    }
}

