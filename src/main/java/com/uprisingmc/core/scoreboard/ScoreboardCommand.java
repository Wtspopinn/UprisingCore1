package com.uprisingmc.core.scoreboard;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.Arrays;
import java.util.List;

public final class ScoreboardCommand implements CommandExecutor, TabCompleter {
    private final UprisingCore plugin;
    public ScoreboardCommand(UprisingCore plugin) { this.plugin = plugin; }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            MessageUtil.send(sender, "<gold>Scoreboard commands: <yellow>/ucboard title <text>, /ucboard add <text>, /ucboard remove <line>, /ucboard clear, /ucboard enable, /ucboard disable, /ucboard reload"); return true;
        }
        if (!sender.hasPermission("uprisingcore.scoreboard.admin")) { MessageUtil.send(sender, "<red>You do not have permission."); return true; }
        ScoreboardManager manager = plugin.getScoreboardManager();
        switch (args[0].toLowerCase()) {
            case "title" -> { if (args.length < 2) { MessageUtil.send(sender, "<red>Usage: /ucboard title <text>"); return true; } manager.setTitle(String.join(" ", Arrays.copyOfRange(args, 1, args.length))); MessageUtil.send(sender, "<green>Scoreboard title updated."); }
            case "add" -> { if (args.length < 2) { MessageUtil.send(sender, "<red>Usage: /ucboard add <text>"); return true; } if (manager.getLines().size() >= 15) { MessageUtil.send(sender, "<red>The sidebar can show at most 15 lines."); return true; } manager.addLine(String.join(" ", Arrays.copyOfRange(args, 1, args.length))); MessageUtil.send(sender, "<green>Scoreboard line added."); }
            case "remove" -> { if (args.length != 2) { MessageUtil.send(sender, "<red>Usage: /ucboard remove <line number>"); return true; } try { if (!manager.removeLine(Integer.parseInt(args[1]))) MessageUtil.send(sender, "<red>That line does not exist."); else MessageUtil.send(sender, "<green>Scoreboard line removed."); } catch (NumberFormatException ex) { MessageUtil.send(sender, "<red>Line must be a number."); } }
            case "clear" -> { manager.clearLines(); MessageUtil.send(sender, "<green>All scoreboard lines cleared."); }
            case "enable" -> { manager.setEnabled(true); MessageUtil.send(sender, "<green>Scoreboard enabled."); }
            case "disable" -> { manager.setEnabled(false); MessageUtil.send(sender, "<yellow>Scoreboard disabled."); }
            case "reload" -> { manager.load(); manager.updateAll(); MessageUtil.send(sender, "<green>Scoreboard configuration reloaded."); }
            default -> MessageUtil.send(sender, "<red>Unknown subcommand. Use /ucboard help.");
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("help", "title", "add", "remove", "clear", "enable", "disable", "reload").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        return List.of();
    }
}
