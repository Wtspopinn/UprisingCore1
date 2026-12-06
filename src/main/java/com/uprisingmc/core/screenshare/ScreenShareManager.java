package com.uprisingmc.core.screenshare;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.*;

/**
 * Manages screen-share sessions. Teleports suspects into a bedrock chamber,
 * freezes them, and auto-punishes on disconnect.
 */
public class ScreenShareManager implements Listener {

    private final UprisingCore plugin;

    // UUID of suspect → active session
    private final Map<UUID, ScreenShareSession> activeSessions = new HashMap<>();

    public ScreenShareManager(UprisingCore plugin) {
        this.plugin = plugin;
    }

    // ==================== Start / Stop ====================

    public boolean startSession(Player staff, Player suspect) {
        if (isInSession(suspect)) {
            MessageUtil.send(staff, plugin.getConfigManager()
                .getMessage("ss.already-screensharing", "{player}", suspect.getName()));
            return false;
        }

        Location chamberLoc = getChamberLocation();
        if (chamberLoc == null) {
            MessageUtil.send(staff, plugin.getConfigManager().getMessage("ss.no-chamber"));
            return false;
        }

        Location savedLoc = suspect.getLocation().clone();
        ScreenShareSession session = new ScreenShareSession(
            suspect.getUniqueId(), suspect.getName(),
            staff.getUniqueId(), staff.getName(),
            savedLoc
        );
        activeSessions.put(suspect.getUniqueId(), session);

        // Teleport suspect into chamber
        ensureChamberBuilt(chamberLoc);
        Location teleportTo = chamberLoc.clone().add(0.5, 1, 0.5);
        teleportTo.setYaw(suspect.getLocation().getYaw());
        teleportTo.setPitch(suspect.getLocation().getPitch());
        suspect.teleport(teleportTo, PlayerTeleportEvent.TeleportCause.PLUGIN);

        // Freeze the suspect
        plugin.getStaffManager().freeze(suspect);

        // Notify suspect
        MessageUtil.send(suspect, plugin.getConfigManager()
            .getMessage("ss.suspect-notify", "{staff}", staff.getName()));
        MessageUtil.actionBar(suspect, plugin.getConfigManager()
            .getRawMessage("ss.suspect-action-bar"));

        // Notify staff
        MessageUtil.broadcastStaff(
            plugin.getConfigManager().getMessage("ss.staff-notify",
                "{player}", suspect.getName(), "{staff}", staff.getName()),
            "uprisingcore.screenshare");

        plugin.getLogger().info("[SS] " + staff.getName() + " started SS on " + suspect.getName());
        return true;
    }

    public void endSession(Player staff, UUID suspectUuid, boolean punish) {
        ScreenShareSession session = activeSessions.get(suspectUuid);
        if (session == null) return;

        session.setEnded(true);
        activeSessions.remove(suspectUuid);

        Player suspect = Bukkit.getPlayer(suspectUuid);

        if (punish && suspect != null) {
            // Apply SS punishment (temp ban)
            plugin.getPunishmentManager().ssBan(
                suspectUuid, session.getSuspectName(), staff != null ? staff.getName() : "UprisingCore");
            MessageUtil.broadcastStaff(
                plugin.getConfigManager().getMessage("ss.punished",
                    "{player}", session.getSuspectName()),
                "uprisingcore.screenshare");
            return;
        }

        // Return suspect to saved location
        if (suspect != null) {
            plugin.getStaffManager().unfreeze(suspect);
            suspect.teleport(session.getSavedLocation(), PlayerTeleportEvent.TeleportCause.PLUGIN);
            MessageUtil.send(suspect, plugin.getConfigManager().getMessage("ss.ended-suspect"));
        }

        if (staff != null) {
            MessageUtil.send(staff, plugin.getConfigManager()
                .getMessage("ss.ended-staff", "{player}", session.getSuspectName()));
        }

        MessageUtil.broadcastStaff(
            plugin.getConfigManager().getMessage("ss.staff-ended",
                "{player}", session.getSuspectName(),
                "{staff}", staff != null ? staff.getName() : "System"),
            "uprisingcore.screenshare");
    }

    public void endAllSessions() {
        for (UUID uuid : new HashSet<>(activeSessions.keySet())) {
            ScreenShareSession s = activeSessions.get(uuid);
            if (s == null) continue;
            Player suspect = Bukkit.getPlayer(uuid);
            if (suspect != null) {
                plugin.getStaffManager().unfreeze(suspect);
                suspect.teleport(s.getSavedLocation());
            }
        }
        activeSessions.clear();
    }

    // ==================== Events ====================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        onPlayerDisconnect(event.getPlayer());
    }

    public void onPlayerDisconnect(Player player) {
        UUID uuid = player.getUniqueId();
        if (!activeSessions.containsKey(uuid)) return;

        ScreenShareSession session = activeSessions.get(uuid);
        if (session == null || session.isEnded()) return;

        boolean autobanOnLeave = plugin.getConfigManager()
            .getScreenshare().getBoolean("punishment.autoban-on-disconnect", true);

        if (autobanOnLeave) {
            session.setEnded(true);
            activeSessions.remove(uuid);

            // Apply SS ban
            plugin.getPunishmentManager().ssBan(uuid, session.getSuspectName(), "UprisingCore");
            MessageUtil.broadcastStaff(
                plugin.getConfigManager().getMessage("ss.disconnect-punished",
                    "{player}", session.getSuspectName()),
                "uprisingcore.screenshare");
            plugin.getLogger().info("[SS] " + session.getSuspectName()
                + " left SS and was auto-banned.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTeleport(PlayerTeleportEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (!activeSessions.containsKey(uuid)) return;

        // Cancel teleports for screenshared players unless we caused it
        PlayerTeleportEvent.TeleportCause cause = event.getCause();
        if (cause != PlayerTeleportEvent.TeleportCause.PLUGIN) {
            event.setCancelled(true);
        }
    }

    // ==================== Chamber ====================

    /**
     * Returns the configured chamber location, or null if not set.
     */
    public Location getChamberLocation() {
        var cfg = plugin.getConfigManager().getScreenshare();
        if (!cfg.contains("chamber.world")) return null;
        String worldName = cfg.getString("chamber.world");
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        return new Location(world,
            cfg.getDouble("chamber.x"),
            cfg.getDouble("chamber.y"),
            cfg.getDouble("chamber.z"));
    }

    /**
     * Build a 5×5×5 bedrock chamber around the given centre if blocks aren't already set.
     */
    private void ensureChamberBuilt(Location center) {
        if (!plugin.getConfigManager().getScreenshare()
            .getBoolean("chamber.auto-build", true)) return;

        World world = center.getWorld();
        if (world == null) return;
        int cx = center.getBlockX(), cy = center.getBlockY(), cz = center.getBlockZ();

        for (int x = -2; x <= 2; x++) {
            for (int y = -1; y <= 3; y++) {
                for (int z = -2; z <= 2; z++) {
                    boolean isWall = x == -2 || x == 2 || y == -1 || y == 3 || z == -2 || z == 2;
                    Block block = world.getBlockAt(cx + x, cy + y, cz + z);
                    if (isWall) {
                        if (block.getType() != Material.BEDROCK) block.setType(Material.BEDROCK);
                    } else {
                        if (block.getType() != Material.AIR) block.setType(Material.AIR);
                    }
                }
            }
        }
    }

    public void setChamberLocation(Location loc) {
        var cfg = plugin.getConfigManager().getScreenshare();
        cfg.set("chamber.world", loc.getWorld().getName());
        cfg.set("chamber.x", loc.getBlockX());
        cfg.set("chamber.y", loc.getBlockY());
        cfg.set("chamber.z", loc.getBlockZ());
        plugin.getConfigManager().saveScreenshare();
    }

    // ==================== Checks ====================

    public boolean isInSession(Player player) {
        return activeSessions.containsKey(player.getUniqueId());
    }

    public ScreenShareSession getSession(UUID uuid) {
        return activeSessions.get(uuid);
    }

    public Map<UUID, ScreenShareSession> getActiveSessions() {
        return Collections.unmodifiableMap(activeSessions);
    }
}
