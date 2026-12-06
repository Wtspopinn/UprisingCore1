package com.uprisingmc.core.economy;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.player.PlayerDataManager;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class CoinsCommand implements CommandExecutor, TabCompleter {

    private final UprisingCore plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public CoinsCommand(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {

        EconomyManager eco = plugin.getEconomyManager();
        PlayerDataManager pdm = plugin.getPlayerDataManager();

        // /coins (view own balance)
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                MessageUtil.send(sender, "<red>Use /coins balance <player> from console.");
                return true;
            }
            if (!sender.hasPermission("uprisingcore.coins")) {
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                return true;
            }
            double bal = eco.getBalance(player);
            MessageUtil.send(player, plugin.getConfigManager().getMessage("coins.balance-self",
                "{balance}", eco.format(bal)));
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "balance", "bal" -> {
                if (!sender.hasPermission("uprisingcore.coins.balance") && !(sender instanceof Player)) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length < 2) {
                    if (sender instanceof Player p) {
                        double bal = eco.getBalance(p);
                        MessageUtil.send(p, plugin.getConfigManager().getMessage("coins.balance-self",
                            "{balance}", eco.format(bal)));
                    } else {
                        MessageUtil.send(sender, "<red>Usage: /coins balance <player>");
                    }
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
                if (target == null) target = Bukkit.getOfflinePlayer(args[1]);
                PlayerData data = pdm.getOrLoadOffline(target);
                if (data == null) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("player-not-found",
                        "{player}", args[1]));
                    return true;
                }
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("coins.balance-other",
                    "{player}", data.getName(), "{balance}", eco.format(data.getCoins())));
            }

            case "give" -> {
                if (!sender.hasPermission("uprisingcore.coins.give")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length < 3) {
                    MessageUtil.send(sender, "<red>Usage: /coins give <player> <amount>");
                    return true;
                }
                double amount;
                try { amount = Double.parseDouble(args[2]); }
                catch (NumberFormatException e) {
                    MessageUtil.send(sender, "<red>Invalid amount: " + args[2]);
                    return true;
                }
                if (amount <= 0) {
                    MessageUtil.send(sender, "<red>Amount must be positive.");
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
                if (target == null) target = Bukkit.getOfflinePlayer(args[1]);
                eco.depositRaw(target.getUniqueId(), amount);
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("coins.give-success",
                    "{player}", args[1], "{amount}", eco.format(amount)));
                Player online = Bukkit.getPlayer(target.getUniqueId());
                if (online != null) {
                    MessageUtil.send(online, plugin.getConfigManager().getMessage("coins.received",
                        "{amount}", eco.format(amount), "{sender}", sender.getName()));
                }
            }

            case "remove", "take" -> {
                if (!sender.hasPermission("uprisingcore.coins.remove")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length < 3) {
                    MessageUtil.send(sender, "<red>Usage: /coins remove <player> <amount>");
                    return true;
                }
                double amount;
                try { amount = Double.parseDouble(args[2]); }
                catch (NumberFormatException e) {
                    MessageUtil.send(sender, "<red>Invalid amount: " + args[2]);
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
                if (target == null) target = Bukkit.getOfflinePlayer(args[1]);
                boolean success = eco.withdraw(target.getUniqueId(), amount);
                if (success) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("coins.remove-success",
                        "{player}", args[1], "{amount}", eco.format(amount)));
                } else {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("coins.insufficient",
                        "{player}", args[1]));
                }
            }

            case "set" -> {
                if (!sender.hasPermission("uprisingcore.coins.set")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length < 3) {
                    MessageUtil.send(sender, "<red>Usage: /coins set <player> <amount>");
                    return true;
                }
                double amount;
                try { amount = Double.parseDouble(args[2]); }
                catch (NumberFormatException e) {
                    MessageUtil.send(sender, "<red>Invalid amount: " + args[2]);
                    return true;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
                if (target == null) target = Bukkit.getOfflinePlayer(args[1]);
                eco.set(target.getUniqueId(), amount);
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("coins.set-success",
                    "{player}", args[1], "{amount}", eco.format(amount)));
            }

            case "top", "leaderboard" -> {
                if (!sender.hasPermission("uprisingcore.coins")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                List<Map.Entry<String, Double>> top = pdm.getTopByCoins(10);
                MessageUtil.send(sender, "<gold>🏆 <yellow><bold>Top 10 Coin Balances");
                for (int i = 0; i < top.size(); i++) {
                    Map.Entry<String, Double> entry = top.get(i);
                    String medal = i == 0 ? "🥇" : i == 1 ? "🥈" : i == 2 ? "🥉" : (i + 1) + ".";
                    MessageUtil.send(sender,
                        "<gray>" + medal + " <white>" + entry.getKey() +
                        " <dark_gray>- <gold>" + eco.format(entry.getValue()));
                }
            }

            default -> MessageUtil.send(sender,
                "<red>Unknown subcommand. Usage: /coins [balance|give|remove|set|top]");
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            List<String> subs = List.of("balance", "give", "remove", "set", "top");
            String partial = args[0].toLowerCase();
            subs.stream().filter(s -> s.startsWith(partial)).forEach(completions::add);
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("top")) {
            String partial = args[1].toLowerCase();
            Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(partial))
                .forEach(completions::add);
        } else if (args.length == 3 && List.of("give", "remove", "set").contains(args[0].toLowerCase())) {
            List.of("100", "500", "1000", "5000").stream()
                .filter(n -> n.startsWith(args[2]))
                .forEach(completions::add);
        }
        return completions;
    }
}
