package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.*;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * King of the Hill event.
 * Players must stand in the configured capture zone to capture it.
 * First player/team to hold for captureTime seconds wins.
 */
public class KOTHEvent extends CoreEvent {

    // Capture zone boundaries (set from config)
    private Location regionMin;
    private Location regionMax;

    private int captureProgress;  // 0 to captureSeconds
    private int captureSeconds;
    private UUID capturingPlayer; // who is currently capturing
    private boolean contested;

    public KOTHEvent(UprisingCore plugin) {
        super(plugin);
        loadConfig();
    }

    private void loadConfig() {
        var cfg = plugin.getConfigManager().getEvents();
        captureSeconds = cfg.getInt("events.koth.capture-time", 60);
        captureProgress = 0;

        String worldName = cfg.getString("events.koth.location.world", "world");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return;

        double minX = cfg.getDouble("events.koth.location.min-x", -5);
        double minY = cfg.getDouble("events.koth.location.min-y", 95);
        double minZ = cfg.getDouble("events.koth.location.min-z", -5);
        double maxX = cfg.getDouble("events.koth.location.max-x", 5);
        double maxY = cfg.getDouble("events.koth.location.max-y", 105);
        double maxZ = cfg.getDouble("events.koth.location.max-z", 5);

        regionMin = new Location(world, minX, minY, minZ);
        regionMax = new Location(world, maxX, maxY, maxZ);
    }

    @Override public String getId()          { return "koth"; }
    @Override public String getName()        { return "King of the Hill"; }
    @Override public String getDescription() { return "Capture and hold the hill to win!"; }

    @Override
    protected void onStart() {
        captureProgress = 0;
        capturingPlayer = null;
        contested = false;
        loadConfig();
        showBossBar(buildBossBarTitle(), 0f, BossBar.Color.RED);
    }

    @Override
    protected void onStop(boolean natural) {
        if (!natural) {
            broadcast("<gray>KOTH was ended without a winner.");
        }
    }

    @Override
    protected void onTick() {
        if (regionMin == null || regionMax == null) return;

        List<Player> playersInZone = getPlayersInZone();

        if (playersInZone.isEmpty()) {
            // No one in zone - hold progress, don't advance
            contested = false;
            updateBossBar(buildBossBarTitle(), (float) captureProgress / captureSeconds);
            return;
        }

        if (playersInZone.size() == 1) {
            contested = false;
            Player capturer = playersInZone.get(0);

            if (capturingPlayer == null || !capturingPlayer.equals(capturer.getUniqueId())) {
                // New player started capturing
                capturingPlayer = capturer.getUniqueId();
                broadcast("<gold>⚔ <white>" + capturer.getName()
                    + " <gold>is capturing the hill!");
            }

            captureProgress++;
            float progress = (float) captureProgress / captureSeconds;
            updateBossBar(buildBossBarTitle(), progress);

            // Send action bar to capturer
            MessageUtil.actionBar(capturer,
                "<gold>Capturing: <yellow>" + (int)(progress * 100) + "%"
                + " <gray>| <white>" + (captureSeconds - captureProgress) + "s remaining");

            if (captureProgress >= captureSeconds) {
                // KOTH WON
                handleWinner(capturer);
            }

        } else {
            // Multiple players - contested
            contested = true;
            updateBossBar("<red>⚔ CONTESTED ⚔ <gray>| " + buildTimeString(), 
                (float) captureProgress / captureSeconds);

            for (Player p : playersInZone) {
                MessageUtil.actionBar(p, "<red>⚔ Zone is CONTESTED! Eliminate enemies!");
            }
        }
    }

    private void handleWinner(Player winner) {
        // Give rewards
        double coinReward = plugin.getConfigManager().getEvents()
            .getDouble("events.koth.rewards.coins", 500);
        rewardCoins(winner, coinReward);

        // Run reward commands
        List<String> rewardCmds = plugin.getConfigManager().getEvents()
            .getStringList("events.koth.rewards.commands");
        for (String cmd : rewardCmds) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                cmd.replace("{player}", winner.getName()));
        }

        broadcast("<gold>🏆 <white>" + winner.getName()
            + " <gold>has captured the hill and won <yellow>KOTH<gold>! "
            + "<gray>(+" + coinReward + " coins)");

        stop(true);
    }

    // ==================== Region Check ====================

    private List<Player> getPlayersInZone() {
        if (regionMin == null || regionMax == null) return List.of();
        List<Player> result = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (isInRegion(p.getLocation())) {
                result.add(p);
            }
        }
        return result;
    }

    private boolean isInRegion(Location loc) {
        if (!loc.getWorld().equals(regionMin.getWorld())) return false;
        double x = loc.getX(), y = loc.getY(), z = loc.getZ();
        return x >= Math.min(regionMin.getX(), regionMax.getX())
            && x <= Math.max(regionMin.getX(), regionMax.getX())
            && y >= Math.min(regionMin.getY(), regionMax.getY())
            && y <= Math.max(regionMin.getY(), regionMax.getY())
            && z >= Math.min(regionMin.getZ(), regionMax.getZ())
            && z <= Math.max(regionMin.getZ(), regionMax.getZ());
    }

    // ==================== Setup Commands ====================

    public void setRegionMin(Location loc) {
        regionMin = loc.clone();
        var cfg = plugin.getConfigManager().getEvents();
        cfg.set("events.koth.location.world", loc.getWorld().getName());
        cfg.set("events.koth.location.min-x", loc.getBlockX());
        cfg.set("events.koth.location.min-y", loc.getBlockY());
        cfg.set("events.koth.location.min-z", loc.getBlockZ());
        plugin.getConfigManager().saveEvents();
    }

    public void setRegionMax(Location loc) {
        regionMax = loc.clone();
        var cfg = plugin.getConfigManager().getEvents();
        cfg.set("events.koth.location.max-x", loc.getBlockX());
        cfg.set("events.koth.location.max-y", loc.getBlockY());
        cfg.set("events.koth.location.max-z", loc.getBlockZ());
        plugin.getConfigManager().saveEvents();
    }

    // ==================== Helpers ====================

    private String buildBossBarTitle() {
        String capturerName = capturingPlayer != null
            ? Optional.ofNullable(Bukkit.getPlayer(capturingPlayer))
                .map(Player::getName).orElse("Unknown")
            : "Nobody";
        return "<gold>⚔ KOTH <gray>| Capturing: <white>" + capturerName
            + " <gray>| " + buildTimeString();
    }

    private String buildTimeString() {
        return "<yellow>" + TimeUtil.toMMSS(secondsRemaining);
    }
}
