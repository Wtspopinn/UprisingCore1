package com.uprisingmc.core.staff;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Manages staff tools: freeze, vanish, staff chat.
 * Also provides chat-input awaiting for admin GUIs (like kit name input).
 */
public class StaffManager implements Listener, CommandExecutor, TabCompleter {

    private final UprisingCore plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Set<UUID> frozenPlayers = new HashSet<>();
    private final Set<UUID> vanishedPlayers = new HashSet<>();
    private final Set<UUID> staffChatEnabled = ConcurrentHashMap.newKeySet();

    // Chat input awaiting: UUID → consumer that processes the next chat message
    private final Map<UUID, Consumer<String>> awaitingInput = new ConcurrentHashMap<>();

    public StaffManager(UprisingCore plugin) {
        this.plugin = plugin;
    }

    // ==================== Freeze ====================

    public void freeze(Player player) {
        frozenPlayers.add(player.getUniqueId());
        MessageUtil.send(player, plugin.getConfigManager().getMessage("freeze.frozen-notify"));
        MessageUtil.actionBar(player, plugin.getConfigManager().getRawMessage("freeze.frozen-action-bar"));
    }

    public void unfreeze(Player player) {
        frozenPlayers.remove(player.getUniqueId());
        MessageUtil.send(player, plugin.getConfigManager().getMessage("freeze.unfrozen-notify"));
    }

    public boolean isFrozen(Player player) {
        return frozenPlayers.contains(player.getUniqueId());
    }

    // ==================== Vanish ====================

    public void vanish(Player player) {
        vanishedPlayers.add(player.getUniqueId());
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.hasPermission("uprisingcore.vanish.see")) {
                online.hidePlayer(plugin, player);
            }
        }
        MessageUtil.actionBar(player, "<gray>⚡ You are now <dark_gray>VANISHED");
        MessageUtil.send(player, plugin.getConfigManager().getMessage("vanish.vanished"));
    }

    public void appear(Player player) {
        vanishedPlayers.remove(player.getUniqueId());
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.showPlayer(plugin, player);
        }
        MessageUtil.actionBar(player, "<green>⚡ You are now <green>VISIBLE");
        MessageUtil.send(player, plugin.getConfigManager().getMessage("vanish.appeared"));
    }

    public boolean isVanished(UUID uuid) { return vanishedPlayers.contains(uuid); }

    public void onJoin(Player player) {
        // Reapply vanish if the player was staff and had it active
        // (For simplicity we don't persist vanish across restarts)

        // Show vanished players to staff, hide from non-staff
        for (UUID vanishedUUID : vanishedPlayers) {
            Player vanished = Bukkit.getPlayer(vanishedUUID);
            if (vanished == null) continue;
            if (!player.hasPermission("uprisingcore.vanish.see")) {
                player.hidePlayer(plugin, vanished);
            }
        }
    }

    // ==================== Staff Chat ====================

    public void toggleStaffChat(Player player) {
        if (staffChatEnabled.contains(player.getUniqueId())) {
            staffChatEnabled.remove(player.getUniqueId());
            MessageUtil.send(player, plugin.getConfigManager().getMessage("staffchat.disabled"));
        } else {
            staffChatEnabled.add(player.getUniqueId());
            MessageUtil.send(player, plugin.getConfigManager().getMessage("staffchat.enabled"));
        }
    }

    public boolean isInStaffChat(UUID uuid) { return staffChatEnabled.contains(uuid); }

    public void sendStaffMessage(String senderName, String message) {
        String formatted = plugin.getConfigManager().getMessage("staffchat.format",
            "{sender}", senderName, "{message}", message);
        MessageUtil.broadcastStaff(formatted, "uprisingcore.staffchat");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // Check for awaited input
        Consumer<String> consumer = awaitingInput.remove(uuid);
        if (consumer != null) {
            event.setCancelled(true);
            String msg = event.getMessage();
            Bukkit.getScheduler().runTask(plugin, () -> consumer.accept(msg));
            return;
        }

        // Staff chat
        if (staffChatEnabled.contains(uuid)) {
            event.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () ->
                sendStaffMessage(player.getName(), event.getMessage()));
        }
    }

    @EventHandler
    public void onJoinEvent(PlayerJoinEvent event) {
        onJoin(event.getPlayer());
    }

    @EventHandler
    public void onQuitEvent(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        awaitingInput.remove(uuid);
        staffChatEnabled.remove(uuid);
        frozenPlayers.remove(uuid);
    }

    // ==================== Chat Input Awaiting ====================

    public void awaitChatInput(Player player, Consumer<String> consumer) {
        awaitingInput.put(player.getUniqueId(), consumer);
        MessageUtil.send(player, "<gray>(Type your response in chat, or type <red>cancel <gray>to cancel.)");
    }

    // ==================== Command Handler ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            MessageUtil.send(sender, "<red>Player-only command.");
            return true;
        }

        switch (cmd.getName().toLowerCase()) {
            case "freeze" -> {
                if (!player.hasPermission("uprisingcore.freeze")) {
                    MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length == 0) {
                    MessageUtil.send(player, "<red>Usage: /freeze <player>");
                    return true;
                }
                Player target = Bukkit.getPlayer(args[0]);
                if (target == null) {
                    MessageUtil.send(player, plugin.getConfigManager()
                        .getMessage("player-not-found", "{player}", args[0]));
                    return true;
                }
                if (isFrozen(target)) {
                    unfreeze(target);
                    MessageUtil.send(player, plugin.getConfigManager()
                        .getMessage("freeze.unfrozen-staff", "{player}", target.getName()));
                } else {
                    freeze(target);
                    MessageUtil.send(player, plugin.getConfigManager()
                        .getMessage("freeze.frozen-staff", "{player}", target.getName()));
                }
            }
            case "vanish" -> {
                if (!player.hasPermission("uprisingcore.vanish")) {
                    MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (isVanished(player.getUniqueId())) appear(player);
                else vanish(player);
            }
            case "staffchat", "sc" -> {
                if (!player.hasPermission("uprisingcore.staffchat")) {
                    MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                    return true;
                }
                if (args.length == 0) {
                    // Toggle staff chat mode
                    toggleStaffChat(player);
                } else {
                    // Send a one-off staff message
                    String msg = String.join(" ", args);
                    sendStaffMessage(player.getName(), msg);
                }
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        if (args.length == 1 && cmd.getName().equalsIgnoreCase("freeze")) {
            String partial = args[0].toLowerCase();
            return Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .filter(n -> n.toLowerCase().startsWith(partial))
                .collect(Collectors.toList());
        }
        return List.of();
    }
}
