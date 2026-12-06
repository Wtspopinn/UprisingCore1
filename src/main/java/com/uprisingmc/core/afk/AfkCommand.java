package com.uprisingmc.core.afk;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;

public final class AfkCommand implements CommandExecutor, TabCompleter {
    private final UprisingCore plugin;
    public AfkCommand(UprisingCore plugin) { this.plugin = plugin; }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("set")) {
            if (!sender.hasPermission("uprisingcore.afk.set")) { MessageUtil.send(sender, "<red>You do not have permission."); return true; }
            if (!(sender instanceof Player player)) { sender.sendMessage("Only players can set the AFK location."); return true; }
            plugin.getAfkManager().setAfkLocation(player.getLocation());
            MessageUtil.send(player, "<green>AFK location saved at your current position.");
            return true;
        }
        if (!(sender instanceof Player player)) { sender.sendMessage("Only players can use /afk."); return true; }
        plugin.getAfkManager().toggle(player);
        return true;
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && sender.hasPermission("uprisingcore.afk.set")) return List.of("set");
        return List.of();
    }
}
