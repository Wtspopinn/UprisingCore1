
package com.uprisingmc.core.killstreak;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class KillstreakManager implements Listener {

    private final UprisingCore plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Map<UUID, Integer> currentStreaks = new HashMap<>();
    private final Map<UUID, Map<UUID, Long>> recentKillMap = new HashMap<>();

    public KillstreakManager(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();

        UUID victimUUID = victim.getUniqueId();
        int oldStreak = currentStreaks.getOrDefault(victimUUID, 0);
        currentStreaks.put(victimUUID, 0);

        PlayerData victimData = plugin.getPlayerDataManager().getPlayerData(victim);
        if (victimData != null) {
            victimData.addDeath();
            victimData.resetKillstreak();
            plugin.getPlayerDataManager().markDirty(victimUUID);
        }
        if (plugin.getProgressManager() != null) plugin.getProgressManager().add(victimUUID, com.uprisingmc.core.features.Stat.DEATHS, 1);

        if (killer == null || killer == victim) return;

        UUID killerUUID = killer.getUniqueId();
        FileConfiguration cfg = plugin.getConfigManager().getKillstreaks();

        long antiAbuseWindow =
            cfg.getLong("anti-abuse.window-seconds", 60) * 1000L;

        boolean isAbuse = false;

        if (cfg.getBoolean("anti-abuse.enabled", true)) {
            Map<UUID, Long> killerRecent =
                recentKillMap.computeIfAbsent(killerUUID, k -> new HashMap<>());

            Long lastKill = killerRecent.get(victimUUID);

            if (lastKill != null &&
                System.currentTimeMillis() - lastKill < antiAbuseWindow) {

                isAbuse = true;

                MessageUtil.send(killer, cfg.getString("anti-abuse.message",
                    "<red>Kill not counted (kill-farming prevention)."));
            }

            killerRecent.put(victimUUID, System.currentTimeMillis());
        }

        if (!isAbuse) {
            double coinReward = cfg.getDouble("coin-per-kill", 5);

            plugin.getEconomyManager().deposit(killerUUID, coinReward, com.uprisingmc.core.features.TxType.KILL_REWARD, "Killed " + victim.getName());

            if (oldStreak >= cfg.getInt("announce-end-streak-threshold", 5)) {
                MessageUtil.broadcast(cfg.getString("ended-streak-broadcast",
                    "<red>💀 <white>{killer} <red>ended <white>{victim}<red>'s {streak} killstreak!")
                    .replace("{killer}", killer.getName())
                    .replace("{victim}", victim.getName())
                    .replace("{streak}", String.valueOf(oldStreak)));
            }

            int newStreak =
                currentStreaks.getOrDefault(killerUUID, 0) + 1;

            currentStreaks.put(killerUUID, newStreak);

            PlayerData killerData =
                plugin.getPlayerDataManager().getPlayerData(killer);

            if (killerData != null) {
                killerData.addKill();
                killerData.incrementKillstreak();
                plugin.getPlayerDataManager().markDirty(killerUUID);
            }

            if (plugin.getProgressManager() != null) {
                plugin.getProgressManager().add(killerUUID, com.uprisingmc.core.features.Stat.KILLS, 1);
                plugin.getProgressManager().add(killerUUID, com.uprisingmc.core.features.Stat.BEST_KILLSTREAK, newStreak);
            }

            plugin.getEventManager().onPlayerKill(killer, victim);

            // Netherite armor upgrades
            applyNetheriteReward(killer, newStreak);

            // Configured killstreak milestones
            checkMilestones(killer, newStreak, cfg);

            String perKillMsg = cfg.getString("per-kill-message",
                "<green>+<gold>{coins} Coins <gray>| Killstreak: <red>{streak}");

            MessageUtil.send(killer, perKillMsg
                .replace("{coins}", plugin.getEconomyManager().format(coinReward))
                .replace("{streak}", String.valueOf(newStreak)));
        }
    }

    private void applyNetheriteReward(Player player, int streak) {

        if (streak == 10 || streak == 15 || streak == 20) {
            upgradeRandomArmorPiece(player);
        }

        if (streak == 25) {
            upgradeAllArmorPieces(player);
        }
    }

    private void upgradeRandomArmorPiece(Player player) {
        ItemStack[] armor = player.getInventory().getArmorContents();

        List<Integer> eligibleSlots = new ArrayList<>();

        for (int i = 0; i < armor.length; i++) {
            if (isDiamondArmor(armor[i])) {
                eligibleSlots.add(i);
            }
        }

        if (eligibleSlots.isEmpty()) {
            MessageUtil.send(player,
                "<red>No Diamond armor equipped to upgrade!");
            return;
        }

        int selectedSlot = eligibleSlots.get(
            ThreadLocalRandom.current().nextInt(eligibleSlots.size())
        );

        upgradeArmorPiece(armor, selectedSlot);

        player.getInventory().setArmorContents(armor);

        MessageUtil.send(player,
            "<gold>⚔ <yellow>Killstreak reward! <white>One of your armor pieces has been upgraded to <dark_purple>Netherite!");
    }

    private void upgradeAllArmorPieces(Player player) {
        ItemStack[] armor = player.getInventory().getArmorContents();

        int upgraded = 0;

        for (int i = 0; i < armor.length; i++) {
            if (isDiamondArmor(armor[i])) {
                upgradeArmorPiece(armor, i);
                upgraded++;
            }
        }

        if (upgraded == 0) {
            MessageUtil.send(player,
                "<red>No Diamond armor equipped to upgrade!");
            return;
        }

        player.getInventory().setArmorContents(armor);

        MessageUtil.send(player,
            "<gold>⚔ <yellow>25 KILLSTREAK! <white>Your remaining Diamond armor has been upgraded to <dark_purple>Netherite!");
    }

    private boolean isDiamondArmor(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }

        Material type = item.getType();

        return type == Material.DIAMOND_HELMET
            || type == Material.DIAMOND_CHESTPLATE
            || type == Material.DIAMOND_LEGGINGS
            || type == Material.DIAMOND_BOOTS;
    }

    private void upgradeArmorPiece(ItemStack[] armor, int slot) {
        ItemStack item = armor[slot];

        if (item == null) return;

        Material netheriteType;

        switch (item.getType()) {
            case DIAMOND_BOOTS:
                netheriteType = Material.NETHERITE_BOOTS;
                break;
            case DIAMOND_LEGGINGS:
                netheriteType = Material.NETHERITE_LEGGINGS;
                break;
            case DIAMOND_CHESTPLATE:
                netheriteType = Material.NETHERITE_CHESTPLATE;
                break;
            case DIAMOND_HELMET:
                netheriteType = Material.NETHERITE_HELMET;
                break;
            default:
                return;
        }

        // Change the material while keeping the existing item metadata.
        item.setType(netheriteType);
    }

    private void checkMilestones(
        Player player,
        int streak,
        FileConfiguration cfg
    ) {
        List<Map<?, ?>> milestones = cfg.getMapList("milestones");

        for (Map<?, ?> milestone : milestones) {

            int required = ((Number) (
                milestone.containsKey("kills")
                    ? milestone.get("kills") : 0
            )).intValue();

            if (streak != required) continue;

            String broadcast = (String) (
                milestone.containsKey("broadcast")
                    ? milestone.get("broadcast")
                    : "<gold>⚔ <white>{player} <gold>is on a <red>{kills} <gold>killstreak!"
            );

            broadcast = broadcast.replace("{player}", player.getName())
                .replace("{kills}", String.valueOf(streak));

            MessageUtil.broadcast(broadcast);

            String personal = (String) (
                milestone.containsKey("personal")
                    ? milestone.get("personal")
                    : "<gold>⚔ You are on a <red>{kills} <gold>killstreak!"
            );

            MessageUtil.send(player,
                personal.replace("{kills}", String.valueOf(streak)));

            double bonus = ((Number) (
                milestone.containsKey("coin-bonus")
                    ? milestone.get("coin-bonus") : 0
            )).doubleValue();

            if (bonus > 0) {
                plugin.getEconomyManager().deposit(
                    player.getUniqueId(), bonus, com.uprisingmc.core.features.TxType.KILLSTREAK_BONUS, streak + " killstreak"
                );

                MessageUtil.send(player,
                    "<gold>🎁 Killstreak bonus: <yellow>+"
                        + plugin.getEconomyManager().format(bonus));
            }

            if (milestone.containsKey("title")) {
                String titleStr = (String) milestone.get("title");

                String subtitleStr = (String) (
                    milestone.containsKey("subtitle")
                        ? milestone.get("subtitle") : ""
                );

                player.showTitle(Title.title(
                    MM.deserialize(titleStr.replace(
                        "{kills}", String.valueOf(streak)
                    )),
                    MM.deserialize(subtitleStr.replace(
                        "{kills}", String.valueOf(streak)
                    )),
                    Title.Times.times(
                        Duration.ofMillis(200),
                        Duration.ofMillis(2500),
                        Duration.ofMillis(500)
                    )
                ));
            }

            String soundStr = (String) (
                milestone.containsKey("sound")
                    ? milestone.get("sound")
                    : "ENTITY_EXPERIENCE_ORB_PICKUP"
            );

            try {
                player.playSound(
                    player.getLocation(),
                    Sound.valueOf(soundStr),
                    1f,
                    1f
                );
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public int getCurrentStreak(UUID uuid) {
        return currentStreaks.getOrDefault(uuid, 0);
    }

    public void resetStreak(UUID uuid) {
        currentStreaks.put(uuid, 0);
    }
}
