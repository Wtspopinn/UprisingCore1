package com.uprisingmc.core.screenshare;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class SSCommand implements CommandExecutor, TabCompleter {

    private final UprisingCore plugin;

    public SSCommand(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {

        if (!(sender instanceof Player staff)) {
            MessageUtil.send(sender, "<red>This command can only be used by players.");
            return true;
        }

        if (!staff.hasPermission("uprisingcore.screenshare")) {
            MessageUtil.send(staff, plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        // /ssgui
        if (cmd.getName().equalsIgnoreCase("ssgui")) {
            new ScreenShareGUI(plugin, staff).open();
            return true;
        }

        // /ss <player>
        if (args.length == 0) {
            MessageUtil.send(staff, "<red>Usage: /ss <player>");
            return true;
        }

        // Subcommands: /ss end <player>, /ss gui
        if (args[0].equalsIgnoreCase("end")) {
            if (args.length < 2) {
                MessageUtil.send(staff, "<red>Usage: /ss end <player>");
                return true;
            }
            Player suspect = Bukkit.getPlayer(args[1]);
            if (suspect == null) {
                MessageUtil.send(staff, plugin.getConfigManager().getMessage("player-not-found",
                    "{player}", args[1]));
                return true;
            }
            if (!plugin.getScreenShareManager().isInSession(suspect)) {
                MessageUtil.send(staff, "<red>" + suspect.getName() + " is not in a screen share.");
                return true;
            }
            plugin.getScreenShareManager().endSession(staff, suspect.getUniqueId(), false);
            return true;
        }

        if (args[0].equalsIgnoreCase("gui")) {
            new ScreenShareGUI(plugin, staff).open();
            return true;
        }

        // /ss <player> → start screen share
        Player suspect = Bukkit.getPlayer(args[0]);
        if (suspect == null) {
            MessageUtil.send(staff, plugin.getConfigManager().getMessage("player-not-found",
                "{player}", args[0]));
            return true;
        }

        if (suspect == staff) {
            MessageUtil.send(staff, "<red>You cannot screen share yourself.");
            return true;
        }

        plugin.getScreenShareManager().startSession(staff, suspect);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            // Subcommands
            List.of("end", "gui").stream()
                .filter(s -> s.startsWith(partial)).forEach(completions::add);
            // Online players
            Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(partial))
                .forEach(completions::add);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("end")) {
            String partial = args[1].toLowerCase();
            Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(partial))
                .forEach(completions::add);
        }
        return completions;
    }
}
