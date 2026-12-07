package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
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

/**
 * <code>/pay &lt;player&gt; &lt;amount&gt;</code> - coin transfers between online players.
 * Supports k/m suffixes (2k, 1.5m), a minimum/maximum, a per-player cooldown, an optional tax and a confirmation GUI above a
 * configurable amount (gameplay.yml &rarr; pay.*). Everything is re-validated at the moment of transfer, and every
 * transfer is written to both players' transaction history.
 */
public final class PayCommand implements CommandExecutor, TabCompleter {
    private final UprisingCore plugin;

    public PayCommand(UprisingCore plugin) { this.plugin = plugin; }

    /** Parses "1500", "2k", "1.5m". Returns -1 for invalid or non-whole-coin amounts. */
    public static double parseAmount(String input) {
        try {
            String s = input.toLowerCase(Locale.ROOT).trim();
            double mult = 1;
            if (s.endsWith("k")) { mult = 1_000; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { mult = 1_000_000; s = s.substring(0, s.length() - 1); }
            double v = Double.parseDouble(s) * mult;
            if (!Double.isFinite(v) || v <= 0 || v != Math.floor(v) || v > 1_000_000_000d) return -1;
            return v;
        } catch (NumberFormatException e) { return -1; }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { Msg.err(sender, "Only players can use this command."); return true; }
        if (!p.hasPermission("uprisingcore.pay")) { Msg.err(p, "You do not have permission."); return true; }
        if (args.length != 2) { Msg.send(p, "Usage: /pay <player> <amount>"); return true; }
        Player target = Bukkit.getPlayerExact(args[0]);
        double amount = parseAmount(args[1]);
        if (target == null || target.getUniqueId().equals(p.getUniqueId())) { Msg.err(p, "That player must be online and cannot be yourself."); return true; }
        if (amount <= 0) { Msg.err(p, "Enter a whole-number amount greater than zero (e.g. 500, 2k)."); return true; }
        var cfg = plugin.getGameplayConfig().main();
        double min = Math.max(1, cfg.getDouble("pay.min", 1));
        double max = Math.max(min, cfg.getDouble("pay.max", 1_000_000));
        if (amount < min || amount > max) { Msg.err(p, "You can send between " + Msg.num((long) min) + " and " + Msg.num((long) max) + " coins."); return true; }
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        long wait = cfg.getLong("pay.cooldown-seconds", 3) * 1000L - (System.currentTimeMillis() - f.lastPayMillis);
        if (wait > 0) { Msg.err(p, "Please wait " + Math.max(1, wait / 1000) + "s before paying again."); return true; }
        if (!plugin.getEconomyManager().has(p, amount)) { Msg.err(p, "You do not have enough coins."); return true; }

        UUID targetId = target.getUniqueId();
        double confirmAbove = cfg.getDouble("pay.confirm-above", 10_000);
        if (amount >= confirmAbove) {
            new ConfirmGUI(p, "Pay " + target.getName(),
                "Send <gold>" + Msg.num((long) amount) + " coins <gray>to <white>" + target.getName(),
                player -> transfer(player, targetId, amount),
                player -> Msg.send(player, "<gray>Payment cancelled.")).open();
        } else {
            transfer(p, targetId, amount);
        }
        return true;
    }

    private void transfer(Player from, UUID toId, double amount) {
        Player to = Bukkit.getPlayer(toId);
        if (to == null || !from.isOnline()) { Msg.err(from, "That player is no longer online."); return; }
        var cfg = plugin.getGameplayConfig().main();
        double taxPct = Math.min(90, Math.max(0, cfg.getDouble("pay.tax-percent", 0)));
        double received = Math.floor(amount * (1 - taxPct / 100.0));
        if (!plugin.getEconomyManager().withdraw(from.getUniqueId(), amount, TxType.PAY_SENT, "To " + to.getName())) {
            Msg.err(from, "You do not have enough coins."); return;
        }
        plugin.getEconomyManager().depositRaw(toId, received, TxType.PAY_RECEIVED, "From " + from.getName());
        plugin.getFeatureStore().get(from).lastPayMillis = System.currentTimeMillis();
        plugin.getFeatureStore().markDirty(from.getUniqueId());
        plugin.getProgressManager().add(from.getUniqueId(), Stat.PAYMENTS_SENT, 1);
        Msg.ok(from, "Sent " + Msg.num((long) amount) + " coins to " + to.getName() + (taxPct > 0 ? " (" + Msg.num((long) received) + " after tax)." : "."));
        Msg.send(to, "<green>" + Msg.esc(from.getName()) + " sent you <gold>" + Msg.num((long) received) + " coins<green>.");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[0].toLowerCase(Locale.ROOT))) names.add(p.getName());
            return names;
        }
        return List.of();
    }
}
