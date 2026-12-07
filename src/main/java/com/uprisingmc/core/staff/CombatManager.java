package com.uprisingmc.core.staff;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Prevents combat logging by tracking combat tags and punishing
 * players who disconnect during combat.
 */
public class CombatManager implements Listener {

    private final UprisingCore plugin;

    // UUID → expiry timestamp (ms) of combat tag
    private final Map<UUID, Long> combatTags = new HashMap<>();
    // UUID → countdown task
    private final Map<UUID, BukkitTask> countdownTasks = new HashMap<>();

    public CombatManager(UprisingCore plugin) {
        this.plugin = plugin;
    }

    // ==================== Events ====================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        // Tag both attacker and defender on PvP
        Player attacker = getPlayer(event.getDamager());
        Player victim   = event.getEntity() instanceof Player ? (Player) event.getEntity() : null;

        if (attacker != null && victim != null && attacker != victim) {
            tag(attacker);
            tag(victim);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        // Handled by PlayerListener / ScreenShareManager
        // but we untag here to clean up tasks
        untag(event.getPlayer());
    }

    // ==================== Tag Management ====================

    public void tag(Player player) {
        if (player.hasPermission("uprisingcore.bypass.combat")) return;

        int durationSeconds = plugin.getConfigManager().getConfig()
            .getInt("combat.tag-duration", 15);
        long expiry = System.currentTimeMillis() + (durationSeconds * 1000L);

        boolean wasTagged = isTagged(player);
        combatTags.put(player.getUniqueId(), expiry);

        // Cancel existing countdown
        BukkitTask existing = countdownTasks.remove(player.getUniqueId());
        if (existing != null) existing.cancel();

        if (!wasTagged) {
            String msg = plugin.getConfigManager().getMessage("combat.tagged",
                "{seconds}", String.valueOf(durationSeconds));
            MessageUtil.send(player, msg);
        }

        // Schedule untag
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            untag(player);
            if (player.isOnline()) {
                MessageUtil.send(player, plugin.getConfigManager().getMessage("combat.untagged"));
            }
        }, durationSeconds * 20L);

        countdownTasks.put(player.getUniqueId(), task);
    }

    public void untag(Player player) {
        UUID uuid = player.getUniqueId();
        combatTags.remove(uuid);
        BukkitTask task = countdownTasks.remove(uuid);
        if (task != null) task.cancel();
    }

    public boolean isTagged(Player player) {
        Long expiry = combatTags.get(player.getUniqueId());
        if (expiry == null) return false;
        if (System.currentTimeMillis() >= expiry) {
            combatTags.remove(player.getUniqueId());
            return false;
        }
        return true;
    }

    /** UUIDs currently tagged (copy; used by the action-bar countdown). */
    public java.util.Set<UUID> getTaggedPlayers() { return new java.util.HashSet<>(combatTags.keySet()); }

    public long getRemainingSeconds(Player player) {
        Long expiry = combatTags.get(player.getUniqueId());
        if (expiry == null) return 0;
        return Math.max(0, (expiry - System.currentTimeMillis()) / 1000);
    }

    // ==================== Combat Logout Punishment ====================

    public void handleCombatLogout(Player player) {
        if (!plugin.getConfigManager().getConfig()
            .getBoolean("combat.punish-logout", true)) return;

        // Kill the player via the logout penalty
        player.setHealth(0);
        MessageUtil.broadcastStaff(
            plugin.getConfigManager().getMessage("combat.logout-broadcast",
                "{player}", player.getName()),
            "uprisingcore.staffchat");
        plugin.getLogger().info("[Combat] " + player.getName() + " combat-logged.");
    }

    // ==================== Helpers ====================

    private Player getPlayer(org.bukkit.entity.Entity entity) {
        if (entity instanceof Player p) return p;
        if (entity instanceof org.bukkit.entity.Projectile proj) {
            if (proj.getShooter() instanceof Player p) return p;
        }
        return null;
    }
}
