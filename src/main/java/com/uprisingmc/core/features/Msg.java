package com.uprisingmc.core.features;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.CommandSender;

import java.text.NumberFormat;
import java.util.Locale;

/**
 * Message helpers shared by every gameplay system (MiniMessage formatting, prefix, number/time formatting).
 * <p>All player-controlled text must pass through {@link #esc(String)} before being embedded in a MiniMessage string.</p>
 */
public final class Msg {
    public static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<dark_gray>[<red>Uprising<dark_gray>] <gray>";

    private Msg() {}

    /** Parse a MiniMessage string into a non-italic Component (for item names/lore). */
    public static Component item(String mm) {
        return MM.deserialize(mm).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    public static Component mm(String mm) { return MM.deserialize(mm); }

    /** Escape player-provided text so it can never inject MiniMessage tags. */
    public static String esc(String text) { return text == null ? "" : MM.escapeTags(text); }

    public static void send(CommandSender to, String mm) { to.sendMessage(MM.deserialize(PREFIX + mm)); }
    public static void raw(CommandSender to, String mm) { to.sendMessage(MM.deserialize(mm)); }
    public static void ok(CommandSender to, String mm) { send(to, "<green>" + mm); }
    public static void err(CommandSender to, String mm) { send(to, "<red>" + mm); }

    public static String num(long value) { return NumberFormat.getIntegerInstance(Locale.US).format(value); }

    /** Format milliseconds as e.g. "2d 3h", "4h 12m", "35s". */
    public static String duration(long millis) {
        long s = Math.max(0, millis / 1000);
        long d = s / 86400, h = (s % 86400) / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (d > 0) return d + "d " + h + "h";
        if (h > 0) return h + "h " + m + "m";
        if (m > 0) return m + "m " + sec + "s";
        return sec + "s";
    }
}
