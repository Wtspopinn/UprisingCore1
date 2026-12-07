package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** <code>/profile [player]</code>: opens {@link ProfileGui} (players) or prints a text summary (console). Works for offline players. */
public final class ProfileManager implements CommandExecutor, TabCompleter {
    private final UprisingCore plugin;

    public ProfileManager(UprisingCore plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("uprisingcore.profile")) { Msg.err(sender, "You do not have permission."); return true; }
        UUID target;
        if (args.length == 0) {
            if (!(sender instanceof Player p)) { Msg.err(sender, "Usage: /profile <player>"); return true; }
            target = p.getUniqueId();
        } else {
            target = plugin.findPlayerUuid(args[0]);
            if (target == null) { Msg.err(sender, "Player not found. They must have joined before."); return true; }
        }
        if (sender instanceof Player p) { new ProfileGui(plugin, p, target).open(); return true; }
        PlayerData pd = plugin.getPlayerDataManager().getOrLoadOffline(target, args[0]);
        Msg.send(sender, pd.getName() + ": coins " + (long) pd.getCoins() + ", kills " + pd.getKills() + ", deaths " + pd.getDeaths());
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(p.getName());
        return out;
    }
}
