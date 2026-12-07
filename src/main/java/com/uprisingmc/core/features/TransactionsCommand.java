package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** <code>/transactions [player]</code> - coin transaction history. Viewing other players needs uprisingcore.transactions.others. */
public final class TransactionsCommand implements CommandExecutor, TabCompleter {
    private final UprisingCore plugin;

    public TransactionsCommand(UprisingCore plugin) { this.plugin = plugin; }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        if (!p.hasPermission("uprisingcore.transactions")) { Msg.err(p, "You do not have permission."); return true; }
        UUID target = p.getUniqueId();
        if (args.length > 0) {
            if (!p.hasPermission("uprisingcore.transactions.others")) { Msg.err(p, "You may only view your own history."); return true; }
            target = plugin.findPlayerUuid(args[0]);
            if (target == null) { Msg.err(p, "Unknown player."); return true; }
        }
        new TransactionsGui(plugin, p, target, 0).open();
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1 && sender.hasPermission("uprisingcore.transactions.others")) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        return out;
    }
}
