package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/**
 * Custom titles (titles.yml). A title is usable if it is a default, owned (reward / purchase / admin give) or its permission
 * node is held; otherwise it can be bought for coins when it has a price. Shown in /profile, via PlaceholderAPI
 * (%uprisingcore_title%) and, if {@code chat.enabled}, in chat as a prefix.
 */
public final class TitleManager implements CosmeticProvider, CommandExecutor, TabCompleter, Listener {
    private final UprisingCore plugin;
    private final Map<String, Cosmetic> titles = new LinkedHashMap<>();

    public TitleManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        titles.clear();
        YamlConfiguration cfg = plugin.getGameplayConfig().get("titles.yml");
        ConfigurationSection s = cfg.getConfigurationSection("titles");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection t = s.getConfigurationSection(id);
            if (t == null) continue;
            titles.put(id.toLowerCase(Locale.ROOT), new Cosmetic(id.toLowerCase(Locale.ROOT), t.getString("display", id), t.getString("description", ""),
                ItemParser.material(t.getString("icon", "NAME_TAG"), Material.NAME_TAG), Math.max(0, t.getDouble("price", 0)),
                t.getString("permission", ""), t.getBoolean("default", false), t.getString("hint", "")));
        }
    }

    public Cosmetic get(String id) { return id == null ? null : titles.get(id.toLowerCase(Locale.ROOT)); }

    /** MiniMessage display of the player's selected title, or "" if none/invalid. */
    public String displayOf(PlayerFeatures f) {
        Cosmetic c = get(f.selectedTitle);
        return c == null ? "" : c.display();
    }

    // ---- CosmeticProvider ----
    @Override public String guiTitle() { return "<dark_red><bold>TITLES"; }
    @Override public List<Cosmetic> all() { return new ArrayList<>(titles.values()); }

    @Override
    public boolean canUse(Player p, Cosmetic c) {
        if (c.isDefault()) return true;
        if (plugin.getFeatureStore().get(p).ownedTitles.contains(c.id())) return true;
        return !c.permission().isBlank() && p.hasPermission(c.permission());
    }

    @Override public boolean isSelected(PlayerFeatures f, Cosmetic c) { return c.id().equalsIgnoreCase(f.selectedTitle); }

    @Override
    public void select(Player p, Cosmetic c) {
        if (!canUse(p, c)) return;                                 // server-side validation
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        f.selectedTitle = c.id();
        plugin.getFeatureStore().markDirty(f);
        Msg.ok(p, "Title selected.");
    }

    @Override
    public void clear(Player p) {
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        f.selectedTitle = "";
        plugin.getFeatureStore().markDirty(f);
        Msg.ok(p, "Title cleared.");
    }

    @Override
    public boolean buy(Player p, Cosmetic c) {
        if (canUse(p, c) || c.price() <= 0) return false;
        if (!plugin.getEconomyManager().withdraw(p.getUniqueId(), c.price(), TxType.TITLE_PURCHASE, "Title " + c.id())) {
            Msg.err(p, "You need " + Msg.num((long) c.price()) + " coins."); return false;
        }
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        f.ownedTitles.add(c.id());
        f.selectedTitle = c.id();
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(p.getUniqueId());
        Msg.ok(p, "Title purchased and selected!");
        return true;
    }

    // ---- chat prefix (opt-in) ----
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        var cfg = plugin.getGameplayConfig().get("titles.yml");
        if (!cfg.getBoolean("chat.enabled", false)) return;
        Player p = event.getPlayer();
        PlayerFeatures f = plugin.getFeatureStore().get(p.getUniqueId());
        String t = displayOf(f);
        ClanManager.Clan clan = plugin.getClanManager().clanOf(p.getUniqueId());
        String prefix = (clan != null ? "<gray>[" + clan.tag + "] " : "") + (t.isEmpty() ? "" : t + " ");
        if (prefix.isEmpty()) return;
        event.renderer(ChatRenderer.viewerUnaware((source, name, message) ->
            Msg.mm(prefix).append(name).append(Component.text(": ")).append(message)));
    }

    // ---- command ----
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length >= 1 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))) {
            if (!sender.hasPermission("uprisingcore.titles.admin")) { Msg.err(sender, "You do not have permission."); return true; }
            if (args.length < 3) { Msg.err(sender, "Usage: /titles " + args[0] + " <player> <title>"); return true; }
            UUID u = plugin.findPlayerUuid(args[1]);
            Cosmetic c = get(args[2]);
            if (u == null || c == null) { Msg.err(sender, "Unknown player or title."); return true; }
            PlayerFeatures f = plugin.getFeatureStore().get(u);
            if (args[0].equalsIgnoreCase("give")) f.ownedTitles.add(c.id());
            else { f.ownedTitles.remove(c.id()); if (c.id().equalsIgnoreCase(f.selectedTitle)) f.selectedTitle = ""; }
            plugin.getFeatureStore().markDirty(f);
            Msg.ok(sender, "Done.");
            return true;
        }
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        if (!p.hasPermission("uprisingcore.titles")) { Msg.err(p, "You do not have permission."); return true; }
        if (args.length >= 1 && args[0].equalsIgnoreCase("clear")) { clear(p); return true; }
        if (args.length >= 2 && args[0].equalsIgnoreCase("select")) {
            Cosmetic c = get(args[1]);
            if (c == null || !canUse(p, c)) { Msg.err(p, "You cannot use that title."); return true; }
            select(p, c);
            return true;
        }
        new TitlesGui(plugin, p, 0).open();
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) return List.of("select", "clear", "give", "take");
        if (args.length == 2 && args[0].equalsIgnoreCase("select")) return new ArrayList<>(titles.keySet());
        if (args.length == 3 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))) return new ArrayList<>(titles.keySet());
        if (args.length == 2 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))) {
            List<String> n = new ArrayList<>(); for (Player p : Bukkit.getOnlinePlayers()) n.add(p.getName()); return n;
        }
        return List.of();
    }
}
