package com.uprisingmc.core.player;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Manages persistent player data stored as per-player YAML files in /playerdata/.
 * Data is loaded async on join, cached in memory, and saved async on quit.
 */
public class PlayerDataManager {

    private final UprisingCore plugin;
    private final File dataFolder;

    // UUID → PlayerData cache (only online/recently-cached players)
    private final Map<UUID, PlayerData> cache = new ConcurrentHashMap<>();
    // UUIDs that have been modified and need saving
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();

    public PlayerDataManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.dataFolder = new File(plugin.getDataFolder(), "playerdata");
        dataFolder.mkdirs();

        // Auto-save every 5 minutes
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::saveDirty, 6000L, 6000L);
    }

    // ==================== Load / Save ====================

    /** Load a player's data async on join */
    public void loadAsync(Player player) {
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            PlayerData data = loadFromFile(uuid, player.getName());
            cache.put(uuid, data);
            Bukkit.getScheduler().runTask(plugin, () -> {
                data.startSession();
                data.setName(player.getName()); // update name in case it changed
            });
        });
    }

    /** Save and unload a player's data async on quit */
    public void saveAndUnloadAsync(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerData data = cache.get(uuid);
        if (data == null) return;
        data.endSession();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            saveToFile(data);
            cache.remove(uuid);
            dirty.remove(uuid);
        });
    }

    /** Get player data for an online player (may be null if still loading) */
    public PlayerData getPlayerData(UUID uuid) {
        return cache.get(uuid);
    }

    public PlayerData getPlayerData(Player player) {
        return getPlayerData(player.getUniqueId());
    }

    /** Mark a player's data as modified (will be included in next auto-save) */
    public void markDirty(UUID uuid) {
        dirty.add(uuid);
    }

    /** Load data for an offline player synchronously (use sparingly) */
    public PlayerData getOrLoadOffline(UUID uuid, String name) {
        if (cache.containsKey(uuid)) return cache.get(uuid);
        PlayerData data = loadFromFile(uuid, name);
        cache.put(uuid, data);
        return data;
    }

    public PlayerData getOrLoadOffline(OfflinePlayer player) {
        return getOrLoadOffline(player.getUniqueId(),
            player.getName() != null ? player.getName() : "Unknown");
    }

    // ==================== File I/O ====================

    private File getFile(UUID uuid) {
        return new File(dataFolder, uuid.toString() + ".yml");
    }

    private PlayerData loadFromFile(UUID uuid, String defaultName) {
        File file = getFile(uuid);
        PlayerData data = new PlayerData(uuid, defaultName);

        if (!file.exists()) return data;

        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        data.setName(cfg.getString("name", defaultName));
        data.setCoins(cfg.getDouble("coins", 0));
        data.setKills(cfg.getInt("kills", 0));
        data.setDeaths(cfg.getInt("deaths", 0));
        data.setPlaytimeMillis(cfg.getLong("playtime", 0));
        data.setCurrentKillstreak(cfg.getInt("killstreak", 0));
        data.setHighestKillstreak(cfg.getInt("highest-killstreak", 0));
        data.setFirstJoin(cfg.getLong("first-join", System.currentTimeMillis()));
        data.setLastSeen(cfg.getLong("last-seen", System.currentTimeMillis()));

        // Load kit cooldowns
        if (cfg.isConfigurationSection("kit-cooldowns")) {
            for (String kitId : cfg.getConfigurationSection("kit-cooldowns").getKeys(false)) {
                long expiry = cfg.getLong("kit-cooldowns." + kitId, 0);
                data.getKitCooldowns().put(kitId, expiry);
            }
        }

        return data;
    }

    private void saveToFile(PlayerData data) {
        File file = getFile(data.getUuid());
        YamlConfiguration cfg = new YamlConfiguration();

        cfg.set("uuid", data.getUuid().toString());
        cfg.set("name", data.getName());
        cfg.set("coins", data.getCoins());
        cfg.set("kills", data.getKills());
        cfg.set("deaths", data.getDeaths());
        cfg.set("playtime", data.getPlaytimeMillis());
        cfg.set("killstreak", data.getCurrentKillstreak());
        cfg.set("highest-killstreak", data.getHighestKillstreak());
        cfg.set("first-join", data.getFirstJoin());
        cfg.set("last-seen", data.getLastSeen());

        for (Map.Entry<String, Long> entry : data.getKitCooldowns().entrySet()) {
            cfg.set("kit-cooldowns." + entry.getKey(), entry.getValue());
        }

        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE,
                "Failed to save player data for " + data.getName(), e);
        }
    }

    // ==================== Bulk Operations ====================

    private void saveDirty() {
        for (UUID uuid : new HashSet<>(dirty)) {
            PlayerData data = cache.get(uuid);
            if (data != null) {
                saveToFile(data);
                dirty.remove(uuid);
            }
        }
    }

    /** Save ALL cached player data (called on plugin disable) */
    public void saveAll() {
        for (PlayerData data : cache.values()) {
            saveToFile(data);
        }
        plugin.getLogger().info("[UprisingCore] All player data saved.");
    }

    // ==================== Leaderboard ====================

    /** Get top N players by coins from all saved files */
    public List<Map.Entry<String, Double>> getTopByCoins(int limit) {
        List<Map.Entry<String, Double>> entries = new ArrayList<>();

        // Check cache first
        for (PlayerData pd : cache.values()) {
            entries.add(Map.entry(pd.getName(), pd.getCoins()));
        }

        // Then load from files for offline players
        File[] files = dataFolder.listFiles((d, n) -> n.endsWith(".yml"));
        if (files != null) {
            for (File f : files) {
                UUID uuid = uuidFromFilename(f.getName());
                if (uuid != null && !cache.containsKey(uuid)) {
                    YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
                    String name = cfg.getString("name", "Unknown");
                    double coins = cfg.getDouble("coins", 0);
                    entries.add(Map.entry(name, coins));
                }
            }
        }

        entries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return entries.subList(0, Math.min(limit, entries.size()));
    }

    /** Get top N players by kills */
    public List<Map.Entry<String, Integer>> getTopByKills(int limit) {
        List<Map.Entry<String, Integer>> entries = new ArrayList<>();

        for (PlayerData pd : cache.values()) {
            entries.add(Map.entry(pd.getName(), pd.getKills()));
        }

        File[] files = dataFolder.listFiles((d, n) -> n.endsWith(".yml"));
        if (files != null) {
            for (File f : files) {
                UUID uuid = uuidFromFilename(f.getName());
                if (uuid != null && !cache.containsKey(uuid)) {
                    YamlConfiguration cfg = YamlConfiguration.loadConfiguration(f);
                    entries.add(Map.entry(
                        cfg.getString("name", "Unknown"),
                        cfg.getInt("kills", 0)
                    ));
                }
            }
        }

        entries.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return entries.subList(0, Math.min(limit, entries.size()));
    }

    private UUID uuidFromFilename(String filename) {
        try {
            return UUID.fromString(filename.replace(".yml", ""));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public Map<UUID, PlayerData> getCache() { return cache; }
}
