package com.uprisingmc.core.killstreak;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.time.Duration;
import java.util.*;

/**
 * Tracks player killstreaks, awards coins per kill, announces milestones,
 * and prevents kill-farming via anti-abuse tracking.
 */
public class KillstreakManager implements Listener {

    private final UprisingCore plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    // UUID → current killstreak count (in-memory, synced with PlayerData on events)
    private final Map<UUID, Integer> currentStreaks = new HashMap<>();

    // Anti-abuse: killerUUID → (victimUUID → timestamp of last kill)
    private final Map<UUID, Map<UUID, Long>> recentKillMap = new HashMap<>();

    public KillstreakManager(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();

        // Always reset victim's killstreak
        UUID victimUUID = victim.getUniqueId();
        int oldStreak = currentStreaks.getOrDefault(victimUUID, 0);
        currentStreaks.put(victimUUID, 0);

        PlayerData victimData = plugin.getPlayerDataManager().getPlayerData(victim);
        if (victimData != null) {
            victimData.addDeath();
            victimData.resetKillstreak();
            plugin.getPlayerDataManager().markDirty(victimUUID);
        }

        // If killed by another player
        if (killer == null || killer == victim) return;

        UUID killerUUID = killer.getUniqueId();
        FileConfiguration cfg = plugin.getConfigManager().getKillstreaks();

        // Anti-abuse: check if killer recently killed this same victim
        long antiAbuseWindow = cfg.getLong("anti-abuse.window-seconds", 60) * 1000L;
        boolean isAbuse = false;

        if (cfg.getBoolean("anti-abuse.enabled", true)) {
            Map<UUID, Long> killerRecent = recentKillMap.computeIfAbsent(killerUUID, k -> new HashMap<>());
            Long lastKill = killerRecent.get(victimUUID);
            if (lastKill != null && System.currentTimeMillis() - lastKill < antiAbuseWindow) {
                isAbuse = true;
                MessageUtil.send(killer, cfg.getString("anti-abuse.message",
                    "<red>Kill not counted (kill-farming prevention)."));
            }
            // Update timestamp regardless
            killerRecent.put(victimUUID, System.currentTimeMillis());
        }

        if (!isAbuse) {
            // Award coins per kill
            double coinReward = cfg.getDouble("coin-per-kill", 5);
            plugin.getEconomyManager().deposit(killerUUID, coinReward);

            // Announce if victim had a streak
            if (oldStreak >= cfg.getInt("announce-end-streak-threshold", 5)) {
                MessageUtil.broadcast(cfg.getString("ended-streak-broadcast",
                    "<red>💀 <white>{killer} <red>ended <white>{victim}<red>'s {streak} killstreak!")
                    .replace("{killer}", killer.getName())
                    .replace("{victim}", victim.getName())
                    .replace("{streak}", String.valueOf(oldStreak)));
            }

            // Increment killer's killstreak
            int newStreak = currentStreaks.getOrDefault(killerUUID, 0) + 1;
            currentStreaks.put(killerUUID, newStreak);

            PlayerData killerData = plugin.getPlayerDataManager().getPlayerData(killer);
            if (killerData != null) {
                killerData.addKill();
                killerData.incrementKillstreak();
                plugin.getPlayerDataManager().markDirty(killerUUID);
            }

            // Notify event manager
            plugin.getEventManager().onPlayerKill(killer, victim);

            // Check milestones
            checkMilestones(killer, newStreak, cfg);

            // Send per-kill feedback
            String perKillMsg = cfg.getString("per-kill-message",
                "<green>+<gold>{coins} Coins <gray>| Killstreak: <red>{streak}");
            MessageUtil.send(killer, perKillMsg
                .replace("{coins}", plugin.getEconomyManager().format(coinReward))
                .replace("{streak}", String.valueOf(newStreak)));
        }
    }

    private void checkMilestones(Player player, int streak, FileConfiguration cfg) {
        List<Map<?, ?>> milestones = cfg.getMapList("milestones");
        for (Map<?, ?> milestone : milestones) {
            int required = ((Number) (milestone.containsKey("kills") ? milestone.get("kills") : 0)).intValue();
            if (streak != required) continue;

            // Broadcast message
            String broadcast = (String) (milestone.containsKey("broadcast") ? milestone.get("broadcast") :
                "<gold>⚔ <white>{player} <gold>is on a <red>{kills} <gold>killstreak!");
            broadcast = broadcast.replace("{player}", player.getName())
                                 .replace("{kills}", String.valueOf(streak));
            MessageUtil.broadcast(broadcast);

            // Personal message
            String personal = (String) (milestone.containsKey("personal") ? milestone.get("personal") :
                "<gold>⚔ You are on a <red>{kills} <gold>killstreak!");
            MessageUtil.send(player, personal.replace("{kills}", String.valueOf(streak)));

            // Coin bonus
            double bonus = ((Number) (milestone.containsKey("coin-bonus") ? milestone.get("coin-bonus") : 0)).doubleValue();
            if (bonus > 0) {
                plugin.getEconomyManager().deposit(player.getUniqueId(), bonus);
                MessageUtil.send(player, "<gold>🎁 Killstreak bonus: <yellow>+"
                    + plugin.getEconomyManager().format(bonus));
            }

            // Title
            if (milestone.containsKey("title")) {
                String titleStr = (String) milestone.get("title");
                String subtitleStr = (String) (milestone.containsKey("subtitle") ? milestone.get("subtitle") : "");
                player.showTitle(Title.title(
                    MM.deserialize(titleStr.replace("{kills}", String.valueOf(streak))),
                    MM.deserialize(subtitleStr.replace("{kills}", String.valueOf(streak))),
                    Title.Times.times(
                        Duration.ofMillis(200),
                        Duration.ofMillis(2500),
                        Duration.ofMillis(500))
                ));
            }

            // Sound
            String soundStr = (String) (milestone.containsKey("sound") ? milestone.get("sound") : "ENTITY_EXPERIENCE_ORB_PICKUP");
            try {
                player.playSound(player.getLocation(), Sound.valueOf(soundStr), 1f, 1f);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    // ==================== Accessors ====================

    public int getCurrentStreak(UUID uuid) {
        return currentStreaks.getOrDefault(uuid, 0);
    }

    public void resetStreak(UUID uuid) {
        currentStreaks.put(uuid, 0);
    }
}
