package com.uprisingmc.core.afk;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Handles the configured AFK destination and timed AFK coin rewards. */
public final class AfkManager {
    private final UprisingCore plugin;
    private final File file;
    private final YamlConfiguration config;
    private final Map<UUID, Location> returnLocations = new ConcurrentHashMap<>();
    private BukkitTask rewardTask;

    public AfkManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "afk.yml");
        if (!file.exists()) {
            try {
                plugin.getDataFolder().mkdirs();
                file.createNewFile();
            } catch (IOException exception) {
                plugin.getLogger().severe("Could not create afk.yml: " + exception.getMessage());
            }
        }
        this.config = YamlConfiguration.loadConfiguration(file);
        startRewards();
    }

    public boolean hasAfkLocation() {
        return config.contains("location.world") && Bukkit.getWorld(config.getString("location.world", "")) != null;
    }

    public void setAfkLocation(Location location) {
        config.set("location.world", location.getWorld().getName());
        config.set("location.x", location.getX());
        config.set("location.y", location.getY());
        config.set("location.z", location.getZ());
        config.set("location.yaw", location.getYaw());
        config.set("location.pitch", location.getPitch());
        save();
    }

    public boolean toggle(Player player) {
        if (isAfk(player)) {
            Location back = returnLocations.remove(player.getUniqueId());
            if (back != null && back.getWorld() != null) player.teleport(back);
            MessageUtil.send(player, "<green>You are no longer AFK.");
            return false;
        }
        if (!hasAfkLocation()) {
            MessageUtil.send(player, "<red>AFK location is not configured. Ask an admin to use /afk set.");
            return false;
        }
        Location destination = getAfkLocation();
        if (destination == null) {
            MessageUtil.send(player, "<red>The configured AFK world is unavailable.");
            return false;
        }
        returnLocations.put(player.getUniqueId(), player.getLocation().clone());
        player.teleport(destination);
        MessageUtil.send(player, "<green>You are now AFK. You earn <yellow>1 coin <green>per minute.");
        return true;
    }

    public boolean isAfk(Player player) { return returnLocations.containsKey(player.getUniqueId()); }

    public void forget(Player player) { returnLocations.remove(player.getUniqueId()); }

    public void stop(Player player) {
        Location back = returnLocations.remove(player.getUniqueId());
        if (back != null && back.getWorld() != null && player.isOnline()) player.teleport(back);
    }

    private Location getAfkLocation() {
        String worldName = config.getString("location.world");
        if (worldName == null) return null;
        var world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world, config.getDouble("location.x"), config.getDouble("location.y"),
            config.getDouble("location.z"), (float) config.getDouble("location.yaw"),
            (float) config.getDouble("location.pitch"));
    }

    private void startRewards() {
        rewardTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID uuid : returnLocations.keySet()) {
                Player player = Bukkit.getPlayer(uuid);
                if (player != null && player.isOnline()) {
                    plugin.getEconomyManager().deposit(uuid, 1.0);
                    MessageUtil.send(player, "<green>+<yellow>1 coin <gray>for staying AFK.");
                }
            }
        }, 1200L, 1200L);
    }

    public void shutdown() {
        if (rewardTask != null) rewardTask.cancel();
        returnLocations.clear();
    }

    private void save() {
        try { config.save(file); }
        catch (IOException exception) { plugin.getLogger().severe("Could not save afk.yml: " + exception.getMessage()); }
    }
}
