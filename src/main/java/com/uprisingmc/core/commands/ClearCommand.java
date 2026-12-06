package com.uprisingmc.core.commands;

import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public final class ClearCommand implements CommandExecutor {
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        Player target;
        if (args.length == 0) {
            if (!(sender instanceof Player player)) { sender.sendMessage("Usage: /clear <player>"); return true; }
            target = player;
        } else {
            if (!sender.hasPermission("uprisingcore.clear.others")) { MessageUtil.send(sender, "<red>You do not have permission to clear another player's inventory."); return true; }
            target = Bukkit.getPlayerExact(args[0]);
            if (target == null) { MessageUtil.send(sender, "<red>That player is not online."); return true; }
        }
        target.getInventory().clear();
        target.getInventory().setArmorContents(new ItemStack[4]);
        target.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
        target.setItemOnCursor(null);
        MessageUtil.send(target, "<green>Your inventory has been cleared.");
        if (sender != target) MessageUtil.send(sender, "<green>Cleared <yellow>" + target.getName() + "<green>'s inventory.");
        return true;
    }
}
