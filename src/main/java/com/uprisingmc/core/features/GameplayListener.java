package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Join/quit glue for the gameplay systems: loads the player's features, imports legacy kill/death/streak counters from the
 * old player file (so achievements and missions see history), rolls over season and mission lists, delivers queued items
 * and saves on quit. Also provides <code>/claimitems</code>.
 */
public final class GameplayListener implements Listener, CommandExecutor {
    private final UprisingCore plugin;

    public GameplayListener(UprisingCore plugin) { this.plugin = plugin; }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PlayerFeatures f = plugin.getFeatureStore().get(p);   // loads + sets name
        // PlayerData loads asynchronously; wait a moment before reading it.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            PlayerData pd = plugin.getPlayerDataManager().getPlayerData(p.getUniqueId());
            if (pd != null) {
                f.stats.merge(Stat.KILLS, (long) pd.getKills(), Math::max);
                f.stats.merge(Stat.DEATHS, (long) pd.getDeaths(), Math::max);
                f.stats.merge(Stat.BEST_KILLSTREAK, (long) pd.getHighestKillstreak(), Math::max);
            }
            plugin.getPassManager().ensureSeason(f);
            f.stats.merge(Stat.PASS_TIER, (long) plugin.getPassManager().tierForXp(f.passXp), Math::max);
            plugin.getMissionManager().ensureAssigned(f);
            plugin.getFeatureStore().markDirty(f);
            plugin.getAchievementManager().checkAll(f, p);
            int delivered = plugin.getFeatureStore().deliverPending(p);
            if (delivered > 0) Msg.send(p, "<green>You received <white>" + delivered + " <green>saved item(s).");
            else if (!f.pendingItems.isEmpty()) Msg.send(p, "<yellow>You have saved items waiting - free some inventory space and use <white>/claimitems<yellow>.");
            if (plugin.getDailyManager().canClaim(f) && p.hasPermission("uprisingcore.daily"))
                Msg.send(p, "<gold>Your daily reward is ready! <gray>Use <white>/daily<gray>.");
        }, 60L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) { plugin.getFeatureStore().onQuit(event.getPlayer()); }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        if (f.pendingItems.isEmpty()) { Msg.send(p, "You have no saved items."); return true; }
        int n = plugin.getFeatureStore().deliverPending(p);
        if (n == 0) Msg.err(p, "Not enough inventory space.");
        else Msg.ok(p, "Received " + n + " saved item(s)." + (f.pendingItems.isEmpty() ? "" : " Some are still waiting - free more space."));
        return true;
    }
}
