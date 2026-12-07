package com.uprisingmc.core.features;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.*;

/**
 * All persistent data of the gameplay systems for ONE player (stored in plugins/UprisingCore/playerfeatures/&lt;uuid&gt;.yml).
 * This is intentionally separate from the legacy {@code PlayerData} file so existing coin/kill/kit data is never touched.
 *
 * <p>Contains: stats, achievements, titles, kill effects, daily streak, mission assignments/progress,
 * seasonal pass progress, bonus vault slots and the pending-item queue (items that did not fit in an inventory).</p>
 */
public final class PlayerFeatures {
    private final UUID uuid;
    private String name;

    /** Lifetime counters, see {@link Stat}. */
    public final Map<String, Long> stats = new HashMap<>();
    public final Set<String> achievements = new LinkedHashSet<>();
    public final Set<String> ownedTitles = new LinkedHashSet<>();
    public String selectedTitle = "";
    public final Set<String> ownedEffects = new LinkedHashSet<>();
    public String selectedEffect = "";

    // Daily rewards
    public long dailyLastClaim = 0;
    public int dailyStreak = 0;

    // Missions
    public String dailyKey = "";
    public List<String> dailyIds = new ArrayList<>();
    public String weeklyKey = "";
    public List<String> weeklyIds = new ArrayList<>();
    public final Map<String, Long> missionProgress = new HashMap<>();
    public final Set<String> missionClaimed = new HashSet<>();

    // Seasonal pass
    public String passSeason = "";
    public long passXp = 0;
    public final Set<Integer> passClaimedFree = new TreeSet<>();
    public final Set<Integer> passClaimedPremium = new TreeSet<>();
    /** Highest tier reached in any season (used for the optional permanent Ender Chest unlock). */
    public int passMaxTierEver = 0;

    // Misc
    public int bonusVaults = 0;
    public long lastPayMillis = 0;
    /** Base64 item stacks waiting for inventory space. */
    public final List<String> pendingItems = new ArrayList<>();

    public PlayerFeatures(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name == null ? "Unknown" : name;
    }

    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public void setName(String name) { if (name != null && !name.isBlank()) this.name = name; }

    public long stat(String key) { return stats.getOrDefault(key, 0L); }

    // ==================== persistence ====================

    public YamlConfiguration toYaml() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("uuid", uuid.toString());
        y.set("name", name);
        for (Map.Entry<String, Long> e : stats.entrySet()) y.set("stats." + e.getKey(), e.getValue());
        y.set("achievements", new ArrayList<>(achievements));
        y.set("titles.owned", new ArrayList<>(ownedTitles));
        y.set("titles.selected", selectedTitle);
        y.set("effects.owned", new ArrayList<>(ownedEffects));
        y.set("effects.selected", selectedEffect);
        y.set("daily.last-claim", dailyLastClaim);
        y.set("daily.streak", dailyStreak);
        y.set("missions.daily-key", dailyKey);
        y.set("missions.daily-ids", dailyIds);
        y.set("missions.weekly-key", weeklyKey);
        y.set("missions.weekly-ids", weeklyIds);
        for (Map.Entry<String, Long> e : missionProgress.entrySet()) y.set("missions.progress." + e.getKey().replace('.', '_'), e.getValue());
        y.set("missions.claimed", new ArrayList<>(missionClaimed));
        y.set("pass.season", passSeason);
        y.set("pass.xp", passXp);
        y.set("pass.claimed-free", new ArrayList<>(passClaimedFree));
        y.set("pass.claimed-premium", new ArrayList<>(passClaimedPremium));
        y.set("pass.max-tier-ever", passMaxTierEver);
        y.set("bonus-vaults", bonusVaults);
        y.set("last-pay", lastPayMillis);
        y.set("pending-items", pendingItems);
        return y;
    }

    public static PlayerFeatures fromYaml(UUID uuid, YamlConfiguration y) {
        PlayerFeatures f = new PlayerFeatures(uuid, y.getString("name", "Unknown"));
        ConfigurationSection st = y.getConfigurationSection("stats");
        if (st != null) for (String k : st.getKeys(false)) f.stats.put(k, st.getLong(k));
        f.achievements.addAll(y.getStringList("achievements"));
        f.ownedTitles.addAll(y.getStringList("titles.owned"));
        f.selectedTitle = y.getString("titles.selected", "");
        f.ownedEffects.addAll(y.getStringList("effects.owned"));
        f.selectedEffect = y.getString("effects.selected", "");
        f.dailyLastClaim = y.getLong("daily.last-claim", 0);
        f.dailyStreak = y.getInt("daily.streak", 0);
        f.dailyKey = y.getString("missions.daily-key", "");
        f.dailyIds = new ArrayList<>(y.getStringList("missions.daily-ids"));
        f.weeklyKey = y.getString("missions.weekly-key", "");
        f.weeklyIds = new ArrayList<>(y.getStringList("missions.weekly-ids"));
        ConfigurationSection mp = y.getConfigurationSection("missions.progress");
        if (mp != null) for (String k : mp.getKeys(false)) f.missionProgress.put(k, mp.getLong(k));
        f.missionClaimed.addAll(y.getStringList("missions.claimed"));
        f.passSeason = y.getString("pass.season", "");
        f.passXp = y.getLong("pass.xp", 0);
        for (Integer i : y.getIntegerList("pass.claimed-free")) f.passClaimedFree.add(i);
        for (Integer i : y.getIntegerList("pass.claimed-premium")) f.passClaimedPremium.add(i);
        f.passMaxTierEver = y.getInt("pass.max-tier-ever", 0);
        f.bonusVaults = y.getInt("bonus-vaults", 0);
        f.lastPayMillis = y.getLong("last-pay", 0);
        f.pendingItems.addAll(y.getStringList("pending-items"));
        return f;
    }
}
