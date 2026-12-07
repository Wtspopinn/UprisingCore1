package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;

/**
 * Leaderboards: coins, kills, killstreak, playtime, season pass XP, bounties and clans. Values are computed off the main
 * thread from the saved player files (overlaid with live online data) every {@code leaderboards.refresh-seconds},
 * so opening a leaderboard never blocks the server.
 */
public final class LeaderboardManager implements CommandExecutor, TabCompleter {
    public static final List<String> CATEGORIES = List.of("coins", "kills", "killstreak", "playtime", "pass", "bounty", "clans");

    private final UprisingCore plugin;
    private volatile Map<String, List<Map.Entry<String, Double>>> cache = new HashMap<>();
    private volatile long updated = 0;

    public LeaderboardManager(UprisingCore plugin) {
        this.plugin = plugin;
        long every = Math.max(30, plugin.getGameplayConfig().main().getLong("leaderboards.refresh-seconds", 120)) * 20L;
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 100L, every);
    }

    /** Snapshot live data on the main thread, then read files asynchronously. */
    public void refresh() {
        Map<UUID, double[]> live = new HashMap<>();
        Map<UUID, String> liveNames = new HashMap<>();
        for (PlayerData pd : plugin.getPlayerDataManager().getCache().values()) {
            live.put(pd.getUuid(), new double[]{pd.getCoins(), pd.getKills(), pd.getHighestKillstreak(), pd.getPlaytimeMillis() / 60000.0});
            liveNames.put(pd.getUuid(), pd.getName());
        }
        Map<UUID, Double> liveXp = new HashMap<>();
        for (PlayerFeatures f : plugin.getFeatureStore().cachedSnapshot()) liveXp.put(f.getUuid(), (double) f.passXp);
        List<Map.Entry<String, Double>> bounties = plugin.getBountyManager().top(10);
        List<Map.Entry<String, Double>> clans = plugin.getClanManager().topClans(10);
        File dataDir = new File(plugin.getDataFolder(), "playerdata");
        File featDir = plugin.getFeatureStore().getDirectory();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Map<UUID, double[]> vals = new HashMap<>(live);
            Map<UUID, String> names = new HashMap<>(liveNames);
            File[] files = dataDir.listFiles((d, n) -> n.endsWith(".yml"));
            if (files != null) for (File f : files) {
                UUID u = uuid(f.getName());
                if (u == null || vals.containsKey(u)) continue;
                YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
                vals.put(u, new double[]{y.getDouble("coins"), y.getInt("kills"), y.getInt("highest-killstreak"), y.getLong("playtime") / 60000.0});
                names.put(u, y.getString("name", "Unknown"));
            }
            Map<UUID, Double> xp = new HashMap<>(liveXp);
            File[] ff = featDir.listFiles((d, n) -> n.endsWith(".yml"));
            if (ff != null) for (File f : ff) {
                UUID u = uuid(f.getName());
                if (u == null || xp.containsKey(u)) continue;
                xp.put(u, YamlConfiguration.loadConfiguration(f).getDouble("pass.xp"));
            }
            Map<String, List<Map.Entry<String, Double>>> out = new HashMap<>();
            out.put("coins", top(vals, names, 0));
            out.put("kills", top(vals, names, 1));
            out.put("killstreak", top(vals, names, 2));
            out.put("playtime", top(vals, names, 3));
            List<Map.Entry<String, Double>> pass = new ArrayList<>();
            for (Map.Entry<UUID, Double> e : xp.entrySet()) if (e.getValue() > 0) pass.add(Map.entry(names.getOrDefault(e.getKey(), "Unknown"), e.getValue()));
            pass.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            out.put("pass", pass.subList(0, Math.min(10, pass.size())));
            out.put("bounty", bounties);
            out.put("clans", clans);
            cache = out;
            updated = System.currentTimeMillis();
        });
    }

    private static UUID uuid(String file) {
        try { return UUID.fromString(file.replace(".yml", "")); } catch (IllegalArgumentException e) { return null; }
    }

    private static List<Map.Entry<String, Double>> top(Map<UUID, double[]> vals, Map<UUID, String> names, int idx) {
        List<Map.Entry<String, Double>> l = new ArrayList<>();
        for (Map.Entry<UUID, double[]> e : vals.entrySet()) if (e.getValue()[idx] > 0) l.add(Map.entry(names.getOrDefault(e.getKey(), "Unknown"), e.getValue()[idx]));
        l.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return new ArrayList<>(l.subList(0, Math.min(10, l.size())));
    }

    public List<Map.Entry<String, Double>> get(String category) {
        List<Map.Entry<String, Double>> l = cache.get(category);
        if (category.equals("bounty")) return plugin.getBountyManager().top(10);   // always live
        if (category.equals("clans")) return plugin.getClanManager().topClans(10);
        return l == null ? List.of() : l;
    }

    public long lastUpdated() { return updated; }

    public static String label(String category) {
        return switch (category) {
            case "coins" -> "Richest players";
            case "kills" -> "Most kills";
            case "killstreak" -> "Best killstreak";
            case "playtime" -> "Most playtime";
            case "pass" -> "Season pass XP";
            case "bounty" -> "Highest bounties";
            case "clans" -> "Top clans (kills)";
            default -> category;
        };
    }

    public static String format(String category, double v) {
        return switch (category) {
            case "playtime" -> Msg.duration((long) (v * 60000));
            case "coins", "bounty" -> Msg.num((long) v) + " coins";
            case "pass" -> Msg.num((long) v) + " XP";
            default -> Msg.num((long) v);
        };
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("uprisingcore.leaderboard")) { Msg.err(sender, "You do not have permission."); return true; }
        if (args.length == 0 && sender instanceof Player p) { new LeaderboardGui(plugin, p, "coins").open(); return true; }
        String cat = args.length == 0 ? "coins" : args[0].toLowerCase(Locale.ROOT);
        if (!CATEGORIES.contains(cat)) { Msg.err(sender, "Usage: /leaderboard [" + String.join("|", CATEGORIES) + "]"); return true; }
        Msg.send(sender, "<gold>" + label(cat) + ":");
        int rank = 1;
        for (Map.Entry<String, Double> e : get(cat)) Msg.raw(sender, "<gray> " + rank++ + ". <white>" + Msg.esc(e.getKey()) + " <dark_gray>- <gold>" + format(cat, e.getValue()));
        if (get(cat).isEmpty()) Msg.raw(sender, "<gray> No data yet.");
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        return args.length == 1 ? CATEGORIES : List.of();
    }
}
