package com.uprisingmc.core.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Utility class for sending MiniMessage-formatted messages.
 */
public final class MessageUtil {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private MessageUtil() {}

    /** Parse a MiniMessage string into a Component */
    public static Component parse(String mmString) {
        return MM.deserialize(mmString);
    }

    /** Send a parsed MiniMessage string to a sender */
    public static void send(CommandSender sender, String mmString) {
        sender.sendMessage(MM.deserialize(mmString));
    }

    /** Send a parsed MiniMessage string with replacements */
    public static void send(CommandSender sender, String mmString, String... replacements) {
        String msg = mmString;
        for (int i = 0; i < replacements.length - 1; i += 2) {
            msg = msg.replace(replacements[i], replacements[i + 1]);
        }
        sender.sendMessage(MM.deserialize(msg));
    }

    /** Broadcast a MiniMessage string to all players */
    public static void broadcast(String mmString) {
        Component comp = MM.deserialize(mmString);
        Bukkit.getServer().sendMessage(comp);
    }

    /** Broadcast only to players with a specific permission */
    public static void broadcastStaff(String mmString, String permission) {
        Component comp = MM.deserialize(mmString);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.hasPermission(permission)) {
                p.sendMessage(comp);
            }
        }
        Bukkit.getConsoleSender().sendMessage(comp);
    }

    /** Send an action bar message */
    public static void actionBar(Player player, String mmString) {
        player.sendActionBar(MM.deserialize(mmString));
    }

    /** Replace common placeholders in a message */
    public static String replacePlaceholders(String msg, String player, String value) {
        return msg.replace("{player}", player).replace("{value}", value);
    }
}
