package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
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
import org.bukkit.event.entity.PlayerDeathEvent;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;

/**
 * Bounty system. <code>/bounty &lt;player&gt; &lt;amount&gt;</code> places coins on a player's head; whoever kills them collects the
 * total. Data lives in bounties.yml (existing bounties from the old features.yml are imported on first start).
 *
 * <p>Safety: the bounty is removed and saved BEFORE the payout, so a bounty can never be claimed twice; the same killer
 * cannot re-claim from the same victim inside {@code bounty.claim-cooldown-seconds}; clan-mates cannot claim from each other.</p>
 */
public final class BountyManager implements Listener, CommandExecutor, TabCompleter {
    private final UprisingCore plugin;
    private final File file;
    private final Map<UUID, Double> bounties = new LinkedHashMap<>();
    private final Map<UUID, String> names = new HashMap<>();
    /** killer -> (victim -> last claim time) for the anti-farming window. */
    private final Map<UUID, Map<UUID, Long>> lastClaim = new HashMap<>();

    public BountyManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "bounties.yml");
        load();
    }

    private void load() {
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection s = y.getConfigurationSection("bounties");
            if (s != null) for (String k : s.getKeys(false)) {
                try {
                    UUID u = UUID.fromString(k);
                    double v = s.getDouble(k + ".amount");
                    if (v > 0) { bounties.put(u, v); names.put(u, s.getString(k + ".name", "Unknown")); }
                } catch (IllegalArgumentException ignored) { }
            }
            return;
        }
        // one-time import from the legacy features.yml
        File legacy = new File(plugin.getDataFolder(), "features.yml");
        if (legacy.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(legacy);
            ConfigurationSection s = y.getConfigurationSection("bounties");
            if (s != null) for (String k : s.getKeys(false)) {
                try {
                    UUID u = UUID.fromString(k);
                    double v = s.getDouble(k);
                    if (v > 0) { bounties.put(u, v); names.put(u, Optional.ofNullable(Bukkit.getOfflinePlayer(u).getName()).orElse("Unknown")); }
                } catch (IllegalArgumentException ignored) { }
            }
            if (!bounties.isEmpty()) save();
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Double> e : bounties.entrySet()) {
            y.set("bounties." + e.getKey() + ".amount", e.getValue());
            y.set("bounties." + e.getKey() + ".name", names.getOrDefault(e.getKey(), "Unknown"));
        }
        plugin.getAsyncIO().write(file, y.saveToString());
    }

    public double get(UUID uuid) { return bounties.getOrDefault(uuid, 0.0); }

    /** Highest bounties first. */
    public List<Map.Entry<String, Double>> top(int limit) {
        List<Map.Entry<String, Double>> out = new ArrayList<>();
        for (Map.Entry<UUID, Double> e : bounties.entrySet()) out.add(Map.entry(names.getOrDefault(e.getKey(), "Unknown"), e.getValue()));
        out.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return out.subList(0, Math.min(limit, out.size()));
    }

    // ==================== placing ====================

    private boolean place(Player placer, UUID target, String targetName, double amount) {
        var cfg = plugin.getGameplayConfig().main();
        double min = Math.max(1, cfg.getDouble("bounty.min", 100));
        double max = Math.max(min, cfg.getDouble("bounty.max", 1_000_000));
        double maxTotal = Math.max(max, cfg.getDouble("bounty.max-total", 5_000_000));
        double tax = Math.min(90, Math.max(0, cfg.getDouble("bounty.tax-percent", 0)));
        if (target.equals(placer.getUniqueId())) { Msg.err(placer, "You cannot place a bounty on yourself."); return false; }
        if (amount < min || amount > max) { Msg.err(placer, "Bounties must be between " + Msg.num((long) min) + " and " + Msg.num((long) max) + " coins."); return false; }
        if (get(target) + amount > maxTotal) { Msg.err(placer, "That player's bounty cannot exceed " + Msg.num((long) maxTotal) + " coins."); return false; }
        if (!plugin.getEconomyManager().withdraw(placer.getUniqueId(), amount, TxType.BOUNTY_PLACED, "Bounty on " + targetName)) {
            Msg.err(placer, "You do not have enough coins."); return false;
        }
        double added = Math.floor(amount * (1 - tax / 100.0));
        bounties.merge(target, added, Double::sum);
        names.put(target, targetName);
        save();
        plugin.getProgressManager().add(placer.getUniqueId(), Stat.BOUNTIES_PLACED, 1);
        Bukkit.getServer().sendMessage(Msg.mm("<gold>☠ <yellow>" + Msg.esc(placer.getName()) + " <gray>placed a <gold>" + Msg.num((long) added)
            + " coin <gray>bounty on <red>" + Msg.esc(targetName) + "<gray>! Total: <gold>" + Msg.num((long) get(target))));
        return true;
    }

    // ==================== claiming ====================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;
        double amount = get(victim.getUniqueId());
        if (amount <= 0) return;
        var cfg = plugin.getGameplayConfig().main();
        long window = Math.max(0, cfg.getLong("bounty.claim-cooldown-seconds", 300)) * 1000L;
        Map<UUID, Long> per = lastClaim.computeIfAbsent(killer.getUniqueId(), k -> new HashMap<>());
        Long last = per.get(victim.getUniqueId());
        if (last != null && System.currentTimeMillis() - last < window) {
            Msg.err(killer, "You recently collected from this player - the bounty is not paid again so soon.");
            return;
        }
        if (cfg.getBoolean("bounty.block-same-clan", true) && plugin.getClanManager().sameClan(killer.getUniqueId(), victim.getUniqueId())) {
            Msg.err(killer, "You cannot claim a bounty on a clan-mate.");
            return;
        }
        // remove + persist FIRST, then pay: a bounty can never be paid twice
        bounties.remove(victim.getUniqueId());
        save();
        per.put(victim.getUniqueId(), System.currentTimeMillis());
        plugin.getEconomyManager().depositRaw(killer.getUniqueId(), amount, TxType.BOUNTY_CLAIM, "Bounty on " + victim.getName());
        plugin.getProgressManager().add(killer.getUniqueId(), Stat.BOUNTIES_CLAIMED, 1);
        Bukkit.getServer().sendMessage(Msg.mm("<gold>☠ <yellow>" + Msg.esc(killer.getName()) + " <gray>claimed <gold>" + Msg.num((long) amount)
            + " coins <gray>for eliminating <red>" + Msg.esc(victim.getName()) + "<gray>!"));
    }

    // ==================== command ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("list")) {
            if (!sender.hasPermission("uprisingcore.bounty")) { Msg.err(sender, "You do not have permission."); return true; }
            List<Map.Entry<String, Double>> top = top(10);
            Msg.send(sender, "<gold>Top bounties:");
            if (top.isEmpty()) Msg.raw(sender, "<gray> No active bounties.");
            int i = 1;
            for (Map.Entry<String, Double> e : top) Msg.raw(sender, "<gray> " + i++ + ". <white>" + Msg.esc(e.getKey()) + " <dark_gray>- <gold>" + Msg.num(e.getValue().longValue()) + " coins");
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            UUID u = plugin.findPlayerUuid(args[1]);
            if (u == null) { Msg.err(sender, "Unknown player."); return true; }
            Msg.send(sender, Msg.esc(args[1]) + " has a bounty of <gold>" + Msg.num((long) get(u)) + " coins<gray>.");
            return true;
        }
        if (!(sender instanceof Player p)) { Msg.err(sender, "Only players can place bounties."); return true; }
        if (!p.hasPermission("uprisingcore.bounty")) { Msg.err(p, "You do not have permission."); return true; }
        if (args.length != 2) { Msg.send(p, "Usage: /bounty <player> <amount> | /bounty list | /bounty check <player>"); return true; }
        UUID target = plugin.findPlayerUuid(args[0]);
        if (target == null) { Msg.err(p, "Unknown player (they must have joined before)."); return true; }
        double amount = PayCommand.parseAmount(args[1]);
        if (amount <= 0) { Msg.err(p, "Enter a whole-number amount above zero."); return true; }
        String name = Optional.ofNullable(Bukkit.getOfflinePlayer(target).getName()).orElse(args[0]);
        place(p, target, name, amount);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>(List.of("list", "check"));
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            return out;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("check")) {
            List<String> out = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
            return out;
        }
        return List.of();
    }
}
