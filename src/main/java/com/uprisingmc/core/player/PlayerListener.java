package com.uprisingmc.core.player;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.punishment.Punishment;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;

import java.util.Optional;

public class PlayerListener implements Listener {

    private final UprisingCore plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public PlayerListener(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        // Check for active bans
        Optional<Punishment> ban = plugin.getPunishmentManager().getActiveBan(player.getUniqueId());
        if (ban.isPresent()) {
            Punishment p = ban.get();
            String msg = plugin.getConfigManager().getMessage("ban.kick-message",
                "{reason}", p.getReason(),
                "{staff}", p.getStaff(),
                "{expires}", com.uprisingmc.core.util.TimeUtil.formatRemaining(p.getExpires()));
            player.kick(MM.deserialize(msg));
            return;
        }

        // Load player data
        plugin.getPlayerDataManager().loadAsync(player);

        // Apply vanish state for returning staff
        plugin.getStaffManager().onJoin(player);

        // Custom join message
        String joinMsg = plugin.getConfigManager().getMessage("join.message",
            "{player}", player.getName());
        event.joinMessage(MM.deserialize(joinMsg));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Combat log check
        if (plugin.getCombatManager().isTagged(player)) {
            plugin.getCombatManager().handleCombatLogout(player);
        }

        // End screen share if active
        plugin.getScreenShareManager().onPlayerDisconnect(player);

        // Clear transient AFK state so reconnecting never earns offline AFK coins.
        if (plugin.getAfkManager() != null) plugin.getAfkManager().forget(player);

        // Save player data
        plugin.getPlayerDataManager().saveAndUnloadAsync(player);

        // Clear combat tag
        plugin.getCombatManager().untag(player);

        // Custom quit message
        String quitMsg = plugin.getConfigManager().getMessage("quit.message",
            "{player}", player.getName());
        event.quitMessage(MM.deserialize(quitMsg));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player dead = event.getEntity();

        // Custom death message
        String deathKey;
        Player killer = dead.getKiller();
        String deathMsg;

        if (killer != null) {
            deathMsg = plugin.getConfigManager().getMessage("death.killed-by",
                "{player}", dead.getName(), "{killer}", killer.getName());
        } else {
            deathMsg = plugin.getConfigManager().getMessage("death.default",
                "{player}", dead.getName());
        }

        event.deathMessage(MM.deserialize(deathMsg));

        // Update player death count
        PlayerData data = plugin.getPlayerDataManager().getPlayerData(dead);
        if (data != null) {
            data.addDeath();
            plugin.getPlayerDataManager().markDirty(dead.getUniqueId());
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        // Clear frozen state on death/respawn
        Player player = event.getPlayer();
        PlayerData data = plugin.getPlayerDataManager().getPlayerData(player);
        if (data != null) {
            data.setFrozen(false);
        }
    }

    // Prevent frozen players from interacting
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (plugin.getStaffManager().isFrozen(player)) {
            // Allow head rotation, block position change
            if (event.getFrom().getX() != event.getTo().getX()
                || event.getFrom().getY() != event.getTo().getY()
                || event.getFrom().getZ() != event.getTo().getZ()) {
                event.setTo(event.getFrom().setDirection(event.getTo().getDirection()));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (plugin.getStaffManager().isFrozen(player)) {
            String cmd = event.getMessage().split(" ")[0].toLowerCase();
            // Allow some basic commands while frozen
            if (!cmd.equals("/login") && !cmd.equals("/register")) {
                event.setCancelled(true);
                MessageUtil.send(player, plugin.getConfigManager().getMessage("freeze.command-blocked"));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (plugin.getStaffManager().isFrozen(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryOpen(org.bukkit.event.inventory.InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (plugin.getStaffManager().isFrozen(player)) {
            // Only allow opening if it's a GUI we opened for them
            if (event.getInventory().getHolder() == null) {
                event.setCancelled(true);
            }
        }
    }
}
