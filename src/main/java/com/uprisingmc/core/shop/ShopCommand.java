package com.uprisingmc.core.shop;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class ShopCommand implements CommandExecutor, TabCompleter {

    private final UprisingCore plugin;

    public ShopCommand(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.send(sender, "<red>This command is player-only.");
            return true;
        }
        if (!player.hasPermission("uprisingcore.shop")) {
            MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        if (args.length > 0 && (args[0].equalsIgnoreCase("spawnvillager") || args[0].equalsIgnoreCase("removevillager"))) {
            MessageUtil.send(player, "<yellow>Villager custom trades have moved to <gold>/weaponshop<yellow>.");
            return true;
        }

        // /shop [category]
        if (args.length == 0) {
            new ShopGUI(plugin, player).open();
        } else {
            String category = args[0].toLowerCase();
            if (plugin.getShopManager().getCategoryIds().contains(category)) {
                new ShopGUI(plugin, player, category, 0).open();
            } else {
                new ShopGUI(plugin, player).open();
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            plugin.getShopManager().getCategoryIds().stream()
                .filter(c -> c.startsWith(partial)).forEach(completions::add);
        }
        return completions;
    }
}
