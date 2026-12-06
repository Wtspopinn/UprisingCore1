package com.uprisingmc.core.commands;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.events.EventsGUI;
import com.uprisingmc.core.punishment.PunishmentsGUI;
import com.uprisingmc.core.screenshare.ScreenShareGUI;
import com.uprisingmc.core.shop.ShopGUI;
import com.uprisingmc.core.kits.KitsGUI;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Handles the main /uprisingcore (alias: /uc) command and all its subcommands.
 */
public class MainCommand implements CommandExecutor, TabCompleter {

    private final UprisingCore plugin;

    public MainCommand(UprisingCore plugin) {
        this.plugin = plugin;
    }

    private static final List<String> TOP_SUBS = List.of(
        "help", "reload", "shop", "kits", "bans", "unbans",
        "screenshare", "events", "invsee", "echest", "broadcast",
        "koth"
    );

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {

        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase()) {

            case "help" -> sendHelp(sender);

            case "reload" -> {
                if (!sender.hasPermission("uprisingcore.reload")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                plugin.reload();
                MessageUtil.send(sender, plugin.getConfigManager().getMessage("reload.success"));
            }

            case "shop" -> {
                requirePlayer(sender, player -> {
                    if (!player.hasPermission("uprisingcore.shop")) {
                        MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                        return;
                    }
                    new ShopGUI(plugin, player).open();
                });
            }

            case "kits" -> {
                requirePlayer(sender, player -> {
                    if (!player.hasPermission("uprisingcore.kits")) {
                        MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                        return;
                    }
                    new KitsGUI(plugin, player, 0).open();
                });
            }

            case "bans" -> {
                requirePlayer(sender, player -> {
                    if (!player.hasPermission("uprisingcore.punishment.view")) {
                        MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                        return;
                    }
                    new PunishmentsGUI(plugin, player, PunishmentsGUI.Mode.ACTIVE_BANS, 0).open();
                });
            }

            case "unbans" -> {
                requirePlayer(sender, player -> {
                    if (!player.hasPermission("uprisingcore.punishment.view")) {
                        MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                        return;
                    }
                    new PunishmentsGUI(plugin, player, PunishmentsGUI.Mode.HISTORY, 0).open();
                });
            }

            case "screenshare", "ss" -> {
                requirePlayer(sender, player -> {
                    if (!player.hasPermission("uprisingcore.screenshare")) {
                        MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                        return;
                    }
                    new ScreenShareGUI(plugin, player).open();
                });
            }

            case "events" -> {
                // Sub-subcommands: start, stop, list, create
                if (args.length == 1) {
                    requirePlayer(sender, player -> {
                        if (!player.hasPermission("uprisingcore.events.start")) {
                            MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                            return;
                        }
                        new EventsGUI(plugin, player).open();
                    });
                } else {
                    switch (args[1].toLowerCase()) {
                        case "start" -> {
                            if (!sender.hasPermission("uprisingcore.events.start")) {
                                MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                                return true;
                            }
                            if (args.length < 3) {
                                MessageUtil.send(sender, "<red>Usage: /uc events start <event>");
                                return true;
                            }
                            boolean started = plugin.getEventManager().startEvent(args[2]);
                            if (started) MessageUtil.send(sender, "<green>Event started: <white>" + args[2]);
                            else MessageUtil.send(sender, "<red>Event not found: " + args[2]);
                        }
                        case "stop" -> {
                            if (!sender.hasPermission("uprisingcore.events.stop")) {
                                MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                                return true;
                            }
                            plugin.getEventManager().stopCurrentEvent();
                            MessageUtil.send(sender, "<yellow>Current event stopped.");
                        }
                        case "list" -> {
                            MessageUtil.send(sender, "<gold>🎄 Available Events:");
                            for (var entry : plugin.getEventManager().getRegisteredEvents().entrySet()) {
                                var ev = entry.getValue();
                                MessageUtil.send(sender,
                                    "<gray>  • <white>" + ev.getId()
                                    + " <dark_gray>(" + ev.getName() + ") "
                                    + (ev.isRunning() ? "<green>[RUNNING]" : "<gray>[Idle]"));
                            }
                        }
                        default -> MessageUtil.send(sender,
                            "<red>Usage: /uc events [start <name>|stop|list]");
                    }
                }
            }

            case "invsee" -> {
                if (!sender.hasPermission("uprisingcore.staff.invsee")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                requirePlayer(sender, staff -> {
                    if (args.length < 2) {
                        MessageUtil.send(staff, "<red>Usage: /uc invsee <player>");
                        return;
                    }
                    Player target = org.bukkit.Bukkit.getPlayer(args[1]);
                    if (target == null) {
                        MessageUtil.send(staff, plugin.getConfigManager()
                            .getMessage("player-not-found", "{player}", args[1]));
                        return;
                    }
                    staff.openInventory(target.getInventory());
                });
            }

            case "echest" -> {
                if (!sender.hasPermission("uprisingcore.staff.echest")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                requirePlayer(sender, staff -> {
                    if (args.length < 2) {
                        MessageUtil.send(staff, "<red>Usage: /uc echest <player>");
                        return;
                    }
                    Player target = org.bukkit.Bukkit.getPlayer(args[1]);
                    if (target == null) {
                        MessageUtil.send(staff, plugin.getConfigManager()
                            .getMessage("player-not-found", "{player}", args[1]));
                        return;
                    }
                    staff.openInventory(target.getEnderChest());
                    MessageUtil.send(staff, "<yellow>Viewing " + target.getName() + "'s ender chest.");
                });
            }

            case "broadcast", "bc" -> {
                if (!sender.hasPermission("uprisingcore.admin")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length < 2) {
                    MessageUtil.send(sender, "<red>Usage: /uc broadcast <message>");
                    return true;
                }
                StringBuilder sb = new StringBuilder();
                for (int i = 1; i < args.length; i++) {
                    if (i > 1) sb.append(" ");
                    sb.append(args[i]);
                }
                String msg = plugin.getConfigManager().getMessage("broadcast.format",
                    "{message}", sb.toString());
                MessageUtil.broadcast(msg);
            }

            case "koth" -> {
                if (!sender.hasPermission("uprisingcore.events.edit")) {
                    MessageUtil.send(sender, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                requirePlayer(sender, staff -> {
                    if (args.length < 2) {
                        MessageUtil.send(staff, "<red>Usage: /uc koth <setpos1|setpos2>");
                        return;
                    }
                    var koth = (com.uprisingmc.core.events.KOTHEvent)
                        plugin.getEventManager().getEvent("koth");
                    if (koth == null) { MessageUtil.send(staff, "<red>KOTH event not found."); return; }
                    switch (args[1].toLowerCase()) {
                        case "setpos1" -> {
                            koth.setRegionMin(staff.getLocation());
                            MessageUtil.send(staff, "<green>KOTH pos1 set to your location.");
                        }
                        case "setpos2" -> {
                            koth.setRegionMax(staff.getLocation());
                            MessageUtil.send(staff, "<green>KOTH pos2 set to your location.");
                        }
                        default -> MessageUtil.send(staff, "<red>Usage: /uc koth <setpos1|setpos2>");
                    }
                });
            }

            default -> {
                MessageUtil.send(sender, "<red>Unknown subcommand. Use /uc help for a list.");
            }
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        MessageUtil.send(sender, "<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        MessageUtil.send(sender, "       <red>🎄 <gold><bold>UprisingCore Help <red>🎄");
        MessageUtil.send(sender, "<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        MessageUtil.send(sender, "<yellow>/uc reload <gray>- Reload configuration");
        MessageUtil.send(sender, "<yellow>/uc shop <gray>- Open the shop");
        MessageUtil.send(sender, "<yellow>/uc kits <gray>- Open the kits GUI");
        MessageUtil.send(sender, "<yellow>/uc bans <gray>- Manage active bans");
        MessageUtil.send(sender, "<yellow>/uc screenshare <gray>- SS management");
        MessageUtil.send(sender, "<yellow>/uc events [start|stop|list] <gray>- Event management");
        MessageUtil.send(sender, "<yellow>/uc invsee <player> <gray>- Inspect inventory");
        MessageUtil.send(sender, "<yellow>/uc echest <player> <gray>- Inspect ender chest");
        MessageUtil.send(sender, "<yellow>/uc broadcast <msg> <gray>- Server broadcast");
        MessageUtil.send(sender, "<yellow>/uc koth <setpos1|setpos2> <gray>- Set KOTH region");
        MessageUtil.send(sender, "<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
        MessageUtil.send(sender, "<yellow>/coins <gray>- Manage coins");
        MessageUtil.send(sender, "<yellow>/kits <gray>- Browse/claim kits");
        MessageUtil.send(sender, "<yellow>/shop <gray>- Open shop");
        MessageUtil.send(sender, "<yellow>/ban /tempban /unban /kick <gray>- Punishments");
        MessageUtil.send(sender, "<yellow>/ss <player> <gray>- Start screen share");
        MessageUtil.send(sender, "<yellow>/freeze <player> <gray>- Freeze/unfreeze");
        MessageUtil.send(sender, "<yellow>/vanish <gray>- Toggle vanish");
        MessageUtil.send(sender, "<yellow>/staffchat <gray>- Toggle/send staff chat");
        MessageUtil.send(sender, "<dark_gray>━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━");
    }

    private void requirePlayer(CommandSender sender, java.util.function.Consumer<Player> action) {
        if (!(sender instanceof Player player)) {
            MessageUtil.send(sender, "<red>This sub-command requires a player.");
            return;
        }
        action.accept(player);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            TOP_SUBS.stream().filter(s -> s.startsWith(partial)).forEach(completions::add);
        } else if (args.length == 2) {
            switch (args[0].toLowerCase()) {
                case "events" -> List.of("start", "stop", "list", "create")
                    .stream().filter(s -> s.startsWith(args[1].toLowerCase()))
                    .forEach(completions::add);
                case "invsee", "echest" -> org.bukkit.Bukkit.getOnlinePlayers()
                    .stream().map(Player::getName)
                    .filter(n -> n.toLowerCase().startsWith(args[1].toLowerCase()))
                    .forEach(completions::add);
                case "koth" -> List.of("setpos1", "setpos2")
                    .stream().filter(s -> s.startsWith(args[1].toLowerCase()))
                    .forEach(completions::add);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("events")
                   && args[1].equalsIgnoreCase("start")) {
            plugin.getEventManager().getRegisteredEvents().keySet()
                .stream().filter(id -> id.startsWith(args[2].toLowerCase()))
                .forEach(completions::add);
        }
        return completions;
    }
}
