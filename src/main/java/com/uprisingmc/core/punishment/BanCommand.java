package com.uprisingmc.core.punishment;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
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
import java.util.stream.Collectors;

public class BanCommand implements CommandExecutor, TabCompleter {

    private final UprisingCore plugin;

    public BanCommand(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {
        switch (cmd.getName().toLowerCase()) {
            case "ban"     -> executeBan(sender, args, false);
            case "tempban" -> executeTempBan(sender, args);
            case "unban"   -> executeUnban(sender, args);
            case "kick"    -> executeKick(sender, args);
        }
        return true;
    }

    // ==================== /ban ====================

    private void executeBan(CommandSender sender, String[] args, boolean temp) {
        if (!sender.hasPermission("uprisingcore.ban")) {
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
            return;
        }
        if (args.length < 2) {
            MessageUtil.send(sender, "<red>Usage: /ban <player> <reason>");
            return;
        }

        String targetName = args[0];
        String reason = buildReason(args, 1);
        OfflinePlayer target = resolvePlayer(targetName);

        if (!sender.hasPermission("uprisingcore.admin") && isStaff(target)) {
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("ban.cannot-ban-staff"));
            return;
        }

        if (sender instanceof Player staffPlayer) {
            ConfirmGUI confirm = new ConfirmGUI(staffPlayer,
                "Ban " + targetName,
                "Permanently ban <white>" + targetName,
                p -> {
                    plugin.getPunishmentManager().ban(target.getUniqueId(), targetName, reason, p.getName());
                    broadcastBan(targetName, reason, "Permanent", p.getName());
                    MessageUtil.send(p, plugin.getConfigManager().getMessage("ban.success",
                        "{player}", targetName, "{reason}", reason));
                },
                p -> MessageUtil.send(p, "<yellow>Ban cancelled.")
            );
            confirm.open();
        } else {
            plugin.getPunishmentManager().ban(target.getUniqueId(), targetName, reason, sender.getName());
            broadcastBan(targetName, reason, "Permanent", sender.getName());
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("ban.success",
                "{player}", targetName, "{reason}", reason));
        }
    }

    // ==================== /tempban ====================

    private void executeTempBan(CommandSender sender, String[] args) {
        if (!sender.hasPermission("uprisingcore.tempban")) {
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
            return;
        }
        if (args.length < 3) {
            MessageUtil.send(sender, "<red>Usage: /tempban <player> <duration> <reason>");
            MessageUtil.send(sender, "<gray>Durations: 10m, 1h, 1d, 7d, 30d, permanent");
            return;
        }

        String targetName = args[0];
        String durationStr = args[1];
        String reason = buildReason(args, 2);

        long durationMs = TimeUtil.parseDuration(durationStr);
        if (durationMs == -2) {
            MessageUtil.send(sender, "<red>Invalid duration: " + durationStr);
            MessageUtil.send(sender, "<gray>Examples: 10m, 1h, 3d, 30d, permanent");
            return;
        }

        OfflinePlayer target = resolvePlayer(targetName);
        String formattedDuration = TimeUtil.formatDuration(durationMs);

        if (sender instanceof Player staffPlayer) {
            ConfirmGUI confirm = new ConfirmGUI(staffPlayer,
                "Temp-Ban " + targetName,
                "Ban <white>" + targetName + " <gray>for <yellow>" + formattedDuration,
                p -> {
                    if (durationMs == TimeUtil.PERMANENT) {
                        plugin.getPunishmentManager().ban(target.getUniqueId(), targetName, reason, p.getName());
                    } else {
                        plugin.getPunishmentManager().tempBan(target.getUniqueId(), targetName, reason, p.getName(), durationMs);
                    }
                    broadcastBan(targetName, reason, formattedDuration, p.getName());
                    MessageUtil.send(p, plugin.getConfigManager().getMessage("tempban.success",
                        "{player}", targetName, "{duration}", formattedDuration, "{reason}", reason));
                },
                p -> MessageUtil.send(p, "<yellow>Ban cancelled.")
            );
            confirm.open();
        } else {
            if (durationMs == TimeUtil.PERMANENT) {
                plugin.getPunishmentManager().ban(target.getUniqueId(), targetName, reason, sender.getName());
            } else {
                plugin.getPunishmentManager().tempBan(target.getUniqueId(), targetName, reason, sender.getName(), durationMs);
            }
            broadcastBan(targetName, reason, formattedDuration, sender.getName());
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("tempban.success",
                "{player}", targetName, "{duration}", formattedDuration, "{reason}", reason));
        }
    }

    // ==================== /unban ====================

    private void executeUnban(CommandSender sender, String[] args) {
        if (!sender.hasPermission("uprisingcore.unban")) {
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
            return;
        }
        if (args.length < 1) {
            MessageUtil.send(sender, "<red>Usage: /unban <player>");
            return;
        }

        String targetName = args[0];

        if (sender instanceof Player staffPlayer) {
            ConfirmGUI confirm = new ConfirmGUI(staffPlayer,
                "Unban " + targetName,
                "Remove all active bans for <white>" + targetName,
                p -> {
                    boolean success = plugin.getPunishmentManager().unban(targetName);
                    if (success) {
                        MessageUtil.send(p, plugin.getConfigManager().getMessage("unban.success",
                            "{player}", targetName));
                        MessageUtil.broadcastStaff(
                            plugin.getConfigManager().getMessage("unban.broadcast",
                                "{player}", targetName, "{staff}", p.getName()),
                            "uprisingcore.staffchat");
                    } else {
                        MessageUtil.send(p, plugin.getConfigManager().getMessage("unban.not-banned",
                            "{player}", targetName));
                    }
                },
                p -> MessageUtil.send(p, "<yellow>Unban cancelled.")
            );
            confirm.open();
        } else {
            boolean success = plugin.getPunishmentManager().unban(targetName);
            if (success) {
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("unban.success",
                    "{player}", targetName));
            } else {
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("unban.not-banned",
                    "{player}", targetName));
            }
        }
    }

    // ==================== /kick ====================

    private void executeKick(CommandSender sender, String[] args) {
        if (!sender.hasPermission("uprisingcore.kick")) {
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
            return;
        }
        if (args.length < 1) {
            MessageUtil.send(sender, "<red>Usage: /kick <player> [reason]");
            return;
        }

        String targetName = args[0];
        String reason = args.length > 1 ? buildReason(args, 1) : "Kicked by staff.";
        Player target = Bukkit.getPlayer(targetName);

        if (target == null) {
            MessageUtil.send(sender, plugin.getConfigManager().getMessage("player-not-found",
                "{player}", targetName));
            return;
        }

        plugin.getPunishmentManager().kick(target.getUniqueId(), reason, sender.getName());
        MessageUtil.send(sender, plugin.getConfigManager().getMessage("kick.success",
            "{player}", targetName, "{reason}", reason));
        MessageUtil.broadcastStaff(
            plugin.getConfigManager().getMessage("kick.broadcast",
                "{player}", targetName, "{reason}", reason, "{staff}", sender.getName()),
            "uprisingcore.staffchat");
    }

    // ==================== Helpers ====================

    private String buildReason(String[] args, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (i > from) sb.append(" ");
            sb.append(args[i]);
        }
        return sb.toString().isEmpty() ? "No reason provided." : sb.toString();
    }

    private OfflinePlayer resolvePlayer(String name) {
        Player online = Bukkit.getPlayer(name);
        if (online != null) return online;
        return Bukkit.getOfflinePlayer(name);
    }

    private boolean isStaff(OfflinePlayer player) {
        Player online = player.getPlayer();
        return online != null && online.hasPermission("uprisingcore.staffchat");
    }

    private void broadcastBan(String player, String reason, String duration, String staff) {
        String msg = plugin.getConfigManager().getMessage("ban.broadcast",
            "{player}", player, "{reason}", reason,
            "{duration}", duration, "{staff}", staff);
        MessageUtil.broadcast(msg);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(partial))
                .forEach(completions::add);
        } else if (args.length == 2 && cmd.getName().equalsIgnoreCase("tempban")) {
            List.of("10m", "30m", "1h", "3h", "12h", "1d", "3d", "7d", "30d", "permanent")
                .stream().filter(d -> d.startsWith(args[1])).forEach(completions::add);
        }
        return completions;
    }
}
