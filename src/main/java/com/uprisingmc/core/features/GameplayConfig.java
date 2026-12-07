package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the gameplay configuration files (copied from the jar on first run; missing keys fall back to the
 * jar defaults so old config files keep working after updates).
 *
 * <ul>
 *   <li>gameplay.yml - general settings for pay, bounty, daily, vaults, trade, clans, combat extras, transactions, leaderboards</li>
 *   <li>crates.yml - crates, rarities, keys, rewards</li>
 *   <li>missions.yml - daily / weekly / season mission pools</li>
 *   <li>achievements.yml - achievement definitions</li>
 *   <li>titles.yml - custom titles</li>
 *   <li>killeffects.yml - kill effects</li>
 *   <li>seasonpass.yml - seasonal pass, tiers, XP sources, Ender Chest tier</li>
 * </ul>
 */
public final class GameplayConfig {
    public static final List<String> FILES = List.of("gameplay.yml", "crates.yml", "missions.yml",
        "achievements.yml", "titles.yml", "killeffects.yml", "seasonpass.yml");

    private final UprisingCore plugin;
    private final Map<String, YamlConfiguration> files = new HashMap<>();

    public GameplayConfig(UprisingCore plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.getDataFolder().mkdirs();
        for (String name : FILES) {
            File file = new File(plugin.getDataFolder(), name);
            if (!file.exists()) plugin.saveResource(name, false);
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
            try (InputStream in = plugin.getResource(name)) {
                if (in != null) cfg.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            } catch (Exception ignored) { }
            files.put(name, cfg);
        }
    }

    public YamlConfiguration get(String name) { return files.get(name); }
    public YamlConfiguration main() { return files.get("gameplay.yml"); }

    public void save(String name) {
        try { files.get(name).save(new File(plugin.getDataFolder(), name)); }
        catch (Exception e) { plugin.getLogger().severe("Could not save " + name + ": " + e.getMessage()); }
    }
}
