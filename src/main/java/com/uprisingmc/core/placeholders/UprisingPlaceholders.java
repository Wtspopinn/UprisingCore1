package com.uprisingmc.core.placeholders;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.events.CoreEvent;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.TimeUtil;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

/**
 * PlaceholderAPI expansion providing %uprisingcore_<placeholder>% variables.
 *
 * Available placeholders:
 *  %uprisingcore_coins%            → Player's coin balance
 *  %uprisingcore_kills%            → Player's total kills
 *  %uprisingcore_deaths%           → Player's total deaths
 *  %uprisingcore_kdr%              → Player's kill-death ratio
 *  %uprisingcore_killstreak%       → Player's current killstreak
 *  %uprisingcore_highest_streak%   → Player's highest killstreak ever
 *  %uprisingcore_playtime%         → Player's formatted playtime
 *  %uprisingcore_event_name%       → Currently running event name
 *  %uprisingcore_event_running%    → true/false if event is running
 *  %uprisingcore_event_time%       → Remaining time in current event
 *  %uprisingcore_coin_multiplier%  → Current coin multiplier
 *  %uprisingcore_combat_tagged%    → true/false if player is combat tagged
 */
public class UprisingPlaceholders extends PlaceholderExpansion {

    private final UprisingCore plugin;

    public UprisingPlaceholders(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() { return "uprisingcore"; }

    @Override
    public @NotNull String getAuthor() { return "UprisingMC"; }

    @Override
    public @NotNull String getVersion() { return plugin.getDescription().getVersion(); }

    @Override
    public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        switch (params.toLowerCase()) {

            // ==================== Player Stats ====================
            case "coins" -> {
                if (player == null) return "0";
                PlayerData data = getOrLoad(player);
                return data != null ? String.format("%.0f", data.getCoins()) : "0";
            }
            case "coins_formatted" -> {
                if (player == null) return "0 Coins";
                PlayerData data = getOrLoad(player);
                return data != null ? plugin.getEconomyManager().format(data.getCoins()) : "0 Coins";
            }
            case "kills" -> {
                if (player == null) return "0";
                PlayerData data = getOrLoad(player);
                return data != null ? String.valueOf(data.getKills()) : "0";
            }
            case "deaths" -> {
                if (player == null) return "0";
                PlayerData data = getOrLoad(player);
                return data != null ? String.valueOf(data.getDeaths()) : "0";
            }
            case "kdr" -> {
                if (player == null) return "0.00";
                PlayerData data = getOrLoad(player);
                return data != null ? String.format("%.2f", data.getKDR()) : "0.00";
            }
            case "killstreak" -> {
                if (player == null) return "0";
                PlayerData data = getOrLoad(player);
                if (data == null) return "0";
                // Use live killstreak from manager
                int live = plugin.getKillstreakManager().getCurrentStreak(player.getUniqueId());
                return String.valueOf(live > 0 ? live : data.getCurrentKillstreak());
            }
            case "highest_streak", "highest_killstreak" -> {
                if (player == null) return "0";
                PlayerData data = getOrLoad(player);
                return data != null ? String.valueOf(data.getHighestKillstreak()) : "0";
            }
            case "playtime" -> {
                if (player == null) return "0s";
                PlayerData data = getOrLoad(player);
                return data != null ? TimeUtil.formatDuration(data.getPlaytimeMillis()) : "0s";
            }
            case "is_frozen" -> {
                if (!(player instanceof org.bukkit.entity.Player online)) return "false";
                return String.valueOf(plugin.getStaffManager().isFrozen(online));
            }
            case "is_vanished" -> {
                if (player == null) return "false";
                return String.valueOf(plugin.getStaffManager().isVanished(player.getUniqueId()));
            }
            case "combat_tagged" -> {
                if (!(player instanceof org.bukkit.entity.Player online)) return "false";
                return String.valueOf(plugin.getCombatManager().isTagged(online));
            }
            case "combat_time" -> {
                if (!(player instanceof org.bukkit.entity.Player online)) return "0";
                return String.valueOf(plugin.getCombatManager().getRemainingSeconds(online));
            }

            // ==================== Event Stats ====================
            case "event_name" -> {
                CoreEvent ev = plugin.getEventManager().getCurrentEvent();
                return (ev != null && ev.isRunning()) ? ev.getName() : "None";
            }
            case "event_running" -> {
                return String.valueOf(plugin.getEventManager().isEventRunning());
            }
            case "event_time" -> {
                CoreEvent ev = plugin.getEventManager().getCurrentEvent();
                if (ev == null || !ev.isRunning()) return "N/A";
                return TimeUtil.toMMSS(ev.getSecondsRemaining());
            }
            case "event_time_seconds" -> {
                CoreEvent ev = plugin.getEventManager().getCurrentEvent();
                return ev != null && ev.isRunning()
                    ? String.valueOf(ev.getSecondsRemaining()) : "0";
            }

            // ==================== Economy Stats ====================
            case "coin_multiplier" -> {
                return String.format("%.1f", plugin.getEconomyManager().getCoinMultiplier());
            }
            case "double_coins" -> {
                return String.valueOf(plugin.getEconomyManager().isDoubleCoins());
            }

            // ==================== Gameplay systems ====================
            case "title" -> {
                if (player == null || plugin.getFeatureStore() == null) return "";
                var t = plugin.getTitleManager().get(plugin.getFeatureStore().get(player.getUniqueId()).selectedTitle);
                return t == null ? "" : t.display();
            }
            case "clan" -> {
                if (player == null || plugin.getClanManager() == null) return "";
                var c = plugin.getClanManager().clanOf(player.getUniqueId());
                return c == null ? "" : c.name;
            }
            case "clan_tag" -> {
                if (player == null || plugin.getClanManager() == null) return "";
                var c = plugin.getClanManager().clanOf(player.getUniqueId());
                return c == null ? "" : c.tag;
            }
            case "bounty" -> {
                if (player == null || plugin.getBountyManager() == null) return "0";
                return String.valueOf((long) plugin.getBountyManager().get(player.getUniqueId()));
            }
            case "pass_tier" -> {
                if (player == null || plugin.getPassManager() == null) return "0";
                return String.valueOf(plugin.getPassManager().getTier(player.getUniqueId()));
            }
            case "pass_xp" -> {
                if (player == null || plugin.getFeatureStore() == null) return "0";
                return String.valueOf(plugin.getFeatureStore().get(player.getUniqueId()).passXp);
            }
            case "achievements" -> {
                if (player == null || plugin.getFeatureStore() == null) return "0";
                return String.valueOf(plugin.getFeatureStore().get(player.getUniqueId()).achievements.size());
            }
            case "daily_streak" -> {
                if (player == null || plugin.getFeatureStore() == null) return "0";
                return String.valueOf(plugin.getFeatureStore().get(player.getUniqueId()).dailyStreak);
            }

            // ==================== Server Stats ====================
            case "online_players" -> {
                return String.valueOf(org.bukkit.Bukkit.getOnlinePlayers().size());
            }
        }

        return null; // Placeholder not recognised
    }

    private PlayerData getOrLoad(OfflinePlayer player) {
        // Try online first
        PlayerData data = plugin.getPlayerDataManager().getPlayerData(player.getUniqueId());
        if (data != null) return data;
        // Load from file if offline
        return plugin.getPlayerDataManager().getOrLoadOffline(player);
    }
}
