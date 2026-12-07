package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Locale;
import java.util.UUID;

/**
 * Combat Tag extensions. The tag itself (15s timer, logout punishment, bypass permission) is the existing
 * {@link com.uprisingmc.core.staff.CombatManager}; this class adds, configurable under gameplay.yml &rarr; combat.*:
 * a live action-bar countdown, blocked commands while tagged, blocked command-teleports, and clearing the tag on death.
 * Vaults, crates, trades and Ender Chests check the same tag themselves.
 */
public final class CombatRestrictions implements Listener {
    private final UprisingCore plugin;

    public CombatRestrictions(UprisingCore plugin) {
        this.plugin = plugin;
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickActionBar, 20L, 20L);
    }

    private void tickActionBar() {
        if (!plugin.getGameplayConfig().main().getBoolean("combat.actionbar", true)) return;
        for (UUID u : plugin.getCombatManager().getTaggedPlayers()) {
            Player p = Bukkit.getPlayer(u);
            if (p == null || !plugin.getCombatManager().isTagged(p)) continue;
            p.sendActionBar(Msg.mm("<red>⚔ In combat: <white>" + plugin.getCombatManager().getRemainingSeconds(p) + "s <gray>- do not log out!"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player p = event.getPlayer();
        if (!plugin.getCombatManager().isTagged(p)) return;
        String root = event.getMessage().substring(1).split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (root.contains(":")) root = root.substring(root.indexOf(':') + 1);
        for (String blocked : plugin.getGameplayConfig().main().getStringList("combat.blocked-commands")) {
            if (root.equals(blocked.toLowerCase(Locale.ROOT))) {
                event.setCancelled(true);
                Msg.err(p, "You cannot use /" + root + " while in combat (" + plugin.getCombatManager().getRemainingSeconds(p) + "s left).");
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!plugin.getGameplayConfig().main().getBoolean("combat.block-command-teleport", true)) return;
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.COMMAND) return;
        if (plugin.getCombatManager().isTagged(event.getPlayer())) {
            event.setCancelled(true);
            Msg.err(event.getPlayer(), "You cannot teleport while in combat.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        var cfg = plugin.getGameplayConfig().main();
        if (cfg.getBoolean("combat.untag-on-death", true)) plugin.getCombatManager().untag(event.getEntity());
        Player killer = event.getEntity().getKiller();
        if (killer != null && cfg.getBoolean("combat.untag-killer-on-kill", false)) plugin.getCombatManager().untag(killer);
    }
}
