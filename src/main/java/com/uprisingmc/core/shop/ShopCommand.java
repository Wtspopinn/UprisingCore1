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

        // /shop spawnvillager <category> <name>
        if (args.length >= 2 && args[0].equalsIgnoreCase("spawnvillager")) {
            if (!player.hasPermission("uprisingcore.shop.villager.create")) {
                MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                return true;
            }
            String category = args[1];
            String name = args.length > 2 ? buildName(args, 2) : "<gold>⭐ Shop";
            plugin.getVillagerShopManager().spawnShopVillager(player.getLocation(), category, name);
            MessageUtil.send(player, "<green>Shop villager spawned for category: <white>" + category);
            return true;
        }

        // /shop removevillager
        if (args.length >= 1 && args[0].equalsIgnoreCase("removevillager")) {
            if (!player.hasPermission("uprisingcore.shop.villager.remove")) {
                MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                return true;
            }
            boolean removed = plugin.getVillagerShopManager().removeNearestShopVillager(player);
            if (removed) MessageUtil.send(player, "<green>Shop villager removed.");
            else MessageUtil.send(player, "<red>No shop villager found within 5 blocks.");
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

    private String buildName(String[] args, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (i > from) sb.append(" ");
            sb.append(args[i]);
        }
        return sb.toString();
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            List.of("spawnvillager", "removevillager").stream()
                .filter(s -> s.startsWith(partial)).forEach(completions::add);
            plugin.getShopManager().getCategoryIds().stream()
                .filter(c -> c.startsWith(partial)).forEach(completions::add);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("spawnvillager")) {
            plugin.getShopManager().getCategoryIds().stream()
                .filter(c -> c.startsWith(args[1].toLowerCase())).forEach(completions::add);
        }
        return completions;
    }
}
