package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * Daily, weekly and season missions (missions.yml). Daily/weekly missions are drawn randomly from the configured pools
 * for each player and re-rolled when the day/week changes; season missions are fixed for the whole pass season and
 * reward seasonal pass XP. Progress is driven by {@link ProgressManager}. Rewards must be claimed in the
 * <code>/missions</code> GUI; a mission can be claimed exactly once per assignment.
 */
public final class MissionManager implements CommandExecutor {
    public static final String DAILY = "daily", WEEKLY = "weekly", SEASON = "season";

    /** One mission definition. */
    public record Mission(String id, String category, String name, String description, String stat, long amount, Reward reward) {
        public String key() { return category + ":" + id; }
    }

    private final UprisingCore plugin;
    private final Map<String, Map<String, Mission>> pools = new HashMap<>();
    private ZoneId zone = ZoneId.of("UTC");
    private DayOfWeek weekStart = DayOfWeek.MONDAY;
    private int dailyCount = 3, weeklyCount = 3;

    public MissionManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        YamlConfiguration cfg = plugin.getGameplayConfig().get("missions.yml");
        try { zone = ZoneId.of(cfg.getString("settings.timezone", "UTC")); } catch (Exception e) { zone = ZoneId.of("UTC"); }
        try { weekStart = DayOfWeek.valueOf(cfg.getString("settings.week-start", "MONDAY").toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException e) { weekStart = DayOfWeek.MONDAY; }
        dailyCount = Math.max(1, cfg.getInt("settings.daily-count", 3));
        weeklyCount = Math.max(1, cfg.getInt("settings.weekly-count", 3));
        pools.clear();
        for (String cat : List.of(DAILY, WEEKLY, SEASON)) {
            Map<String, Mission> pool = new LinkedHashMap<>();
            ConfigurationSection sec = cfg.getConfigurationSection(cat);
            if (sec != null) for (String id : sec.getKeys(false)) {
                ConfigurationSection m = sec.getConfigurationSection(id);
                if (m == null) continue;
                String stat = m.getString("stat", "").toUpperCase(Locale.ROOT);
                long amount = Math.max(1, m.getLong("amount", 1));
                if (stat.isEmpty()) { plugin.getLogger().warning("Mission " + cat + "." + id + " has no stat; skipped."); continue; }
                pool.put(id, new Mission(id, cat, m.getString("name", id), m.getString("description", ""), stat, amount,
                    Reward.parse(m.getConfigurationSection("reward"))));
            }
            pools.put(cat, pool);
        }
    }

    public Mission get(String category, String id) {
        Map<String, Mission> p = pools.get(category);
        return p == null ? null : p.get(id);
    }

    // ==================== assignment ====================

    /** Makes sure the player's daily/weekly lists are for the current day/week (re-rolls when expired). */
    public void ensureAssigned(PlayerFeatures f) {
        String today = LocalDate.now(zone).toString();
        if (!today.equals(f.dailyKey)) {
            clearCategory(f, DAILY);
            f.dailyIds = pick(pools.get(DAILY), dailyCount);
            f.dailyKey = today;
            plugin.getFeatureStore().markDirty(f);
        }
        String week = LocalDate.now(zone).with(TemporalAdjusters.previousOrSame(weekStart)).toString();
        if (!week.equals(f.weeklyKey)) {
            clearCategory(f, WEEKLY);
            f.weeklyIds = pick(pools.get(WEEKLY), weeklyCount);
            f.weeklyKey = week;
            plugin.getFeatureStore().markDirty(f);
        }
    }

    private List<String> pick(Map<String, Mission> pool, int count) {
        if (pool == null || pool.isEmpty()) return new ArrayList<>();
        List<String> ids = new ArrayList<>(pool.keySet());
        Collections.shuffle(ids);
        return new ArrayList<>(ids.subList(0, Math.min(count, ids.size())));
    }

    private void clearCategory(PlayerFeatures f, String category) {
        String prefix = category + ":";
        f.missionProgress.keySet().removeIf(k -> k.startsWith(prefix));
        f.missionClaimed.removeIf(k -> k.startsWith(prefix));
    }

    /** Called when the seasonal pass rolls over to a new season. */
    public void resetSeason(PlayerFeatures f) { clearCategory(f, SEASON); }

    public List<Mission> active(PlayerFeatures f, String category) {
        ensureAssigned(f);
        List<Mission> out = new ArrayList<>();
        Map<String, Mission> pool = pools.get(category);
        if (pool == null) return out;
        if (category.equals(SEASON)) return new ArrayList<>(pool.values());
        for (String id : category.equals(DAILY) ? f.dailyIds : f.weeklyIds) {
            Mission m = pool.get(id);
            if (m != null) out.add(m);
        }
        return out;
    }

    public long progress(PlayerFeatures f, Mission m) { return Math.min(m.amount(), f.missionProgress.getOrDefault(m.key(), 0L)); }
    public boolean isComplete(PlayerFeatures f, Mission m) { return progress(f, m) >= m.amount(); }
    public boolean isClaimed(PlayerFeatures f, Mission m) { return f.missionClaimed.contains(m.key()); }

    // ==================== progress ====================

    public void onStat(PlayerFeatures f, Player online, String stat, long amount, boolean isMax) {
        ensureAssigned(f);
        boolean seasonOn = plugin.getPassManager().isSeasonActive();
        for (String cat : List.of(DAILY, WEEKLY, SEASON)) {
            if (cat.equals(SEASON) && !seasonOn) continue;
            for (Mission m : active(f, cat)) {
                if (!m.stat().equals(stat) || isClaimed(f, m)) continue;
                long old = f.missionProgress.getOrDefault(m.key(), 0L);
                if (old >= m.amount()) continue;
                long now = Math.min(m.amount(), isMax ? Math.max(old, amount) : old + amount);
                if (now == old) continue;
                f.missionProgress.put(m.key(), now);
                plugin.getFeatureStore().markDirty(f);
                if (now >= m.amount() && online != null) {
                    Msg.send(online, "<green>Mission complete: <white>" + m.name() + " <gray>- open <white>/missions <gray>to claim your reward!");
                    online.playSound(online.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
                }
            }
        }
    }

    /** Claim a completed mission's reward. Atomic: the claimed flag is set and saved before the reward is paid. */
    public boolean claim(Player player, String category, String id) {
        PlayerFeatures f = plugin.getFeatureStore().get(player);
        Mission m = null;
        for (Mission a : active(f, category)) if (a.id().equals(id)) m = a;
        if (m == null) { Msg.err(player, "That mission is no longer active."); return false; }
        if (isClaimed(f, m)) { Msg.err(player, "You already claimed that mission."); return false; }
        if (!isComplete(f, m)) { Msg.err(player, "That mission is not complete yet."); return false; }
        f.missionClaimed.add(m.key());
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(player.getUniqueId());
        plugin.getRewardService().grant(player.getUniqueId(), m.reward(), TxType.MISSION_REWARD, "Mission: " + m.id());
        plugin.getProgressManager().add(player.getUniqueId(), Stat.MISSIONS_COMPLETED, 1);
        Msg.ok(player, "Mission reward claimed: " + m.name());
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        return true;
    }

    // ==================== command ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uprisingcore.missions")) { Msg.err(p, "You do not have permission."); return true; }
        String cat = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : DAILY;
        if (!List.of(DAILY, WEEKLY, SEASON).contains(cat)) cat = DAILY;
        new MissionsGui(plugin, p, cat).open();
        return true;
    }
}
