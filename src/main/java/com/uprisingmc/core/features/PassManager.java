package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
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
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

/**
 * Seasonal Pass (seasonpass.yml): XP, tiers, free/premium reward tracks, season missions and the Ender Chest unlock.
 *
 * <h3>Ender Chest rule</h3>
 * Ender Chest access is ONLY granted by the pass. A player may open an Ender Chest when their pass tier is at least
 * {@code enderchest.required-tier} (admin-configurable: config file or <code>/pass admin ectier &lt;n&gt;</code>).
 * With {@code enderchest.keep-across-seasons: true} the best tier ever reached also counts. No /enderchest command is
 * registered by UprisingCore; other plugins' enderchest commands are blocked (configurable), and the vanilla Ender Chest
 * inventory is cancelled for everyone who has not unlocked it. Staff inspection of another player's chest needs
 * {@code uprisingcore.staff.echest}; {@code uprisingcore.pass.enderchest.bypass} (default: nobody) exists for emergencies.
 *
 * <h3>Seasons</h3>
 * XP is only earned while today is within season.start/season.end. When {@code season.id} changes, each player's XP and claims
 * reset the next time they are seen (their best tier ever is kept).
 */
public final class PassManager implements CommandExecutor, TabCompleter, Listener {
    private final UprisingCore plugin;
    private final Map<Integer, Reward[]> tierRewards = new TreeMap<>();
    private final Map<String, Double> xpSources = new HashMap<>();
    private final Map<UUID, Double> fractional = new HashMap<>();
    private YamlConfiguration cfg;

    public PassManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        cfg = plugin.getGameplayConfig().get("seasonpass.yml");
        tierRewards.clear();
        ConfigurationSection tiers = cfg.getConfigurationSection("tiers");
        if (tiers != null) for (String key : tiers.getKeys(false)) {
            try {
                int tier = Integer.parseInt(key);
                ConfigurationSection t = tiers.getConfigurationSection(key);
                if (t == null) continue;
                tierRewards.put(tier, new Reward[]{Reward.parse(t.getConfigurationSection("free")), Reward.parse(t.getConfigurationSection("premium"))});
            } catch (NumberFormatException ignored) { }
        }
        xpSources.clear();
        ConfigurationSection src = cfg.getConfigurationSection("xp-sources");
        if (src != null) for (String k : src.getKeys(false)) xpSources.put(k.toUpperCase(Locale.ROOT), src.getDouble(k));
    }

    // ==================== season ====================

    public boolean isEnabled() { return cfg.getBoolean("enabled", true); }
    public String seasonId() { return cfg.getString("season.id", "season-1"); }
    public String seasonName() { return cfg.getString("season.name", "Season"); }
    public int maxTier() { return Math.max(1, cfg.getInt("max-tier", 30)); }
    public Reward freeReward(int tier) { Reward[] r = tierRewards.get(tier); return r == null ? new Reward() : r[0]; }
    public Reward premiumReward(int tier) { Reward[] r = tierRewards.get(tier); return r == null ? new Reward() : r[1]; }

    public boolean isSeasonActive() {
        if (!isEnabled()) return false;
        try {
            ZoneId zone = ZoneId.of(cfg.getString("season.timezone", "UTC"));
            LocalDate today = LocalDate.now(zone);
            String start = cfg.getString("season.start", "");
            String end = cfg.getString("season.end", "");
            if (!start.isBlank() && today.isBefore(LocalDate.parse(start))) return false;
            if (!end.isBlank() && today.isAfter(LocalDate.parse(end))) return false;
            return true;
        } catch (Exception e) {
            plugin.getLogger().warning("Invalid season dates in seasonpass.yml: " + e.getMessage());
            return true;
        }
    }

    /** XP needed to REACH the given tier (cumulative). */
    public long xpForTier(int tier) {
        long base = Math.max(1, cfg.getLong("xp-per-tier", 500));
        long inc = Math.max(0, cfg.getLong("xp-increase-per-tier", 0));
        long total = 0;
        for (int i = 1; i <= tier; i++) total += base + inc * (i - 1);
        return total;
    }

    public int tierForXp(long xp) {
        int tier = 0;
        while (tier < maxTier() && xp >= xpForTier(tier + 1)) tier++;
        return tier;
    }

    /** Roll the player over into the current season if needed. */
    public void ensureSeason(PlayerFeatures f) {
        String id = seasonId();
        if (id.equals(f.passSeason)) return;
        f.passMaxTierEver = Math.max(f.passMaxTierEver, tierForXp(f.passXp));
        f.passSeason = id;
        f.passXp = 0;
        f.passClaimedFree.clear();
        f.passClaimedPremium.clear();
        plugin.getMissionManager().resetSeason(f);
        plugin.getFeatureStore().markDirty(f);
    }

    public int getTier(UUID uuid) {
        PlayerFeatures f = plugin.getFeatureStore().get(uuid);
        ensureSeason(f);
        return tierForXp(f.passXp);
    }

    public boolean isPremium(Player p) { return p.hasPermission(cfg.getString("premium-permission", "uprisingcore.pass.premium")); }

    // ==================== xp ====================

    public void onStat(UUID uuid, String stat, long amount) {
        Double rate = xpSources.get(stat);
        if (rate == null || rate <= 0) return;
        double gain = rate * amount;
        Player online = Bukkit.getPlayer(uuid);
        if (online != null && isPremium(online)) gain *= 1.0 + cfg.getDouble("premium-xp-bonus-percent", 0) / 100.0;
        gain += fractional.getOrDefault(uuid, 0.0);
        long whole = (long) Math.floor(gain);
        fractional.put(uuid, gain - whole);
        if (whole > 0) addXp(uuid, whole, stat, false);
    }

    /** Add pass XP (respects the season window). */
    public void addXp(UUID uuid, long amount, String source) { addXp(uuid, amount, source, false); }

    /** Add pass XP; {@code force} ignores the season window (admin command). */
    public void addXp(UUID uuid, long amount, String source, boolean force) {
        if (amount <= 0 || !isEnabled()) return;
        if (!force && !isSeasonActive()) return;
        PlayerFeatures f = plugin.getFeatureStore().get(uuid);
        ensureSeason(f);
        int before = tierForXp(f.passXp);
        f.passXp += amount;
        afterXpChange(uuid, f, before);
    }

    private void afterXpChange(UUID uuid, PlayerFeatures f, int tierBefore) {
        int after = tierForXp(f.passXp);
        f.passMaxTierEver = Math.max(f.passMaxTierEver, after);
        plugin.getFeatureStore().markDirty(f);
        if (after > tierBefore) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                Msg.send(p, "<aqua>Season pass tier up! <white>Tier " + after + " <gray>- use <white>/pass <gray>to claim rewards.");
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
                int need = enderChestTier();
                if (tierBefore < need && after >= need) Msg.send(p, "<light_purple>Ender Chest unlocked! <gray>You can now open Ender Chests.");
            }
            plugin.getProgressManager().add(uuid, Stat.PASS_TIER, after);
        }
    }

    public void setXp(UUID uuid, long xp) {
        PlayerFeatures f = plugin.getFeatureStore().get(uuid);
        ensureSeason(f);
        int before = tierForXp(f.passXp);
        f.passXp = Math.max(0, xp);
        afterXpChange(uuid, f, before);
    }

    // ==================== claims ====================

    public boolean claim(Player player, int tier, boolean premium) {
        PlayerFeatures f = plugin.getFeatureStore().get(player);
        ensureSeason(f);
        if (tier < 1 || tier > maxTier()) return false;
        if (tierForXp(f.passXp) < tier) { Msg.err(player, "You have not reached tier " + tier + " yet."); return false; }
        if (premium && !isPremium(player)) { Msg.err(player, "The premium track requires the premium pass."); return false; }
        Set<Integer> claimed = premium ? f.passClaimedPremium : f.passClaimedFree;
        if (claimed.contains(tier)) { Msg.err(player, "You already claimed that reward."); return false; }
        Reward r = premium ? premiumReward(tier) : freeReward(tier);
        if (r.isEmpty()) { Msg.err(player, "There is no reward on that tier."); return false; }
        claimed.add(tier);                      // flag + save BEFORE paying out: a reward can never be claimed twice
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(player.getUniqueId());
        plugin.getRewardService().grant(player.getUniqueId(), r, TxType.PASS_REWARD, "Pass tier " + tier + (premium ? " (premium)" : ""));
        Msg.ok(player, "Claimed tier " + tier + (premium ? " premium" : "") + " reward!");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        return true;
    }

    // ==================== ender chest ====================

    public int enderChestTier() { return Math.max(0, cfg.getInt("enderchest.required-tier", 10)); }

    public void setEnderChestTier(int tier) {
        cfg.set("enderchest.required-tier", Math.max(0, tier));
        plugin.getGameplayConfig().save("seasonpass.yml");
    }

    public boolean hasEnderChestAccess(Player p) {
        if (p.hasPermission("uprisingcore.pass.enderchest.bypass")) return true;
        if (!isEnabled()) return false;
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        ensureSeason(f);
        int need = enderChestTier();
        if (tierForXp(f.passXp) >= need) return true;
        return cfg.getBoolean("enderchest.keep-across-seasons", true) && f.passMaxTierEver >= need;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getInventory().getType() != InventoryType.ENDER_CHEST) return;
        if (!(event.getPlayer() instanceof Player viewer)) return;
        InventoryHolder holder = event.getInventory().getHolder();
        // Staff inspecting someone else's chest
        if (holder instanceof Player owner && !owner.getUniqueId().equals(viewer.getUniqueId())
            && viewer.hasPermission("uprisingcore.staff.echest")) return;
        if (hasEnderChestAccess(viewer)) {
            if (plugin.getCombatManager() != null && plugin.getCombatManager().isTagged(viewer)
                && plugin.getGameplayConfig().main().getBoolean("combat.block-enderchest", true)) {
                event.setCancelled(true);
                Msg.err(viewer, "You cannot open your Ender Chest while in combat.");
            }
            return;
        }
        event.setCancelled(true);
        Msg.err(viewer, "Ender Chests unlock at Season Pass tier <white>" + enderChestTier() + "<red>. Use <white>/pass<red>.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) return;
        if (event.getClickedBlock().getType() != Material.ENDER_CHEST) return;
        Player p = event.getPlayer();
        if (!hasEnderChestAccess(p) && !p.isSneaking()) {
            event.setCancelled(true);
            Msg.err(p, "Ender Chests unlock at Season Pass tier <white>" + enderChestTier() + "<red>. Use <white>/pass<red>.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!cfg.getBoolean("enderchest.block-commands", true)) return;
        String root = event.getMessage().substring(1).split("\\s+")[0].toLowerCase(Locale.ROOT);
        for (String blocked : cfg.getStringList("enderchest.blocked-commands")) {
            if (root.equals(blocked.toLowerCase(Locale.ROOT))) {
                if (event.getPlayer().hasPermission("uprisingcore.pass.enderchest.bypass")) return;
                event.setCancelled(true);
                Msg.err(event.getPlayer(), "There is no Ender Chest command. Unlock Ender Chests with the Season Pass (tier "
                    + enderChestTier() + ") and open a physical Ender Chest.");
                return;
            }
        }
    }

    // ==================== command ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("admin")) return admin(sender, args);
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only (use /pass admin from console)."); return true; }
        if (!p.hasPermission("uprisingcore.pass")) { Msg.err(p, "You do not have permission."); return true; }
        if (!isEnabled()) { Msg.err(p, "The season pass is disabled."); return true; }
        new PassGui(plugin, p, 0).open();
        return true;
    }

    private boolean admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission("uprisingcore.pass.admin")) { Msg.err(sender, "You do not have permission."); return true; }
        if (args.length < 2) {
            Msg.send(sender, "Usage: /pass admin <addxp|setxp|settier|info|reset> <player> [n] | ectier [n] | reload");
            return true;
        }
        String sub = args[1].toLowerCase(Locale.ROOT);
        if (sub.equals("reload")) { plugin.getGameplayConfig().reload(); load(); Msg.ok(sender, "Season pass config reloaded."); return true; }
        if (sub.equals("ectier")) {
            if (args.length < 3) { Msg.send(sender, "Ender Chest unlocks at pass tier <white>" + enderChestTier() + "<gray> (max tier " + maxTier() + "). Set with /pass admin ectier <n>"); return true; }
            Integer n = parseInt(args[2]);
            if (n == null || n < 0 || n > maxTier()) { Msg.err(sender, "Tier must be between 0 and " + maxTier() + "."); return true; }
            setEnderChestTier(n);
            Msg.ok(sender, "Ender Chest now requires pass tier " + n + ".");
            return true;
        }
        if (args.length < 3) { Msg.err(sender, "Specify a player."); return true; }
        UUID target = plugin.findPlayerUuid(args[2]);
        if (target == null) { Msg.err(sender, "Unknown player (they must have joined before)."); return true; }
        PlayerFeatures f = plugin.getFeatureStore().get(target);
        ensureSeason(f);
        switch (sub) {
            case "addxp" -> {
                Long n = args.length > 3 ? parseLong(args[3]) : null;
                if (n == null || n <= 0) { Msg.err(sender, "Usage: /pass admin addxp <player> <amount>"); return true; }
                addXp(target, n, "admin", true);
                Msg.ok(sender, "Added " + n + " XP to " + f.getName() + ".");
            }
            case "setxp" -> {
                Long n = args.length > 3 ? parseLong(args[3]) : null;
                if (n == null || n < 0) { Msg.err(sender, "Usage: /pass admin setxp <player> <amount>"); return true; }
                setXp(target, n);
                Msg.ok(sender, "Set " + f.getName() + " to " + n + " XP.");
            }
            case "settier" -> {
                Integer n = args.length > 3 ? parseInt(args[3]) : null;
                if (n == null || n < 0 || n > maxTier()) { Msg.err(sender, "Usage: /pass admin settier <player> <0-" + maxTier() + ">"); return true; }
                setXp(target, n == 0 ? 0 : xpForTier(n));
                Msg.ok(sender, "Set " + f.getName() + " to tier " + n + ".");
            }
            case "reset" -> {
                f.passXp = 0; f.passClaimedFree.clear(); f.passClaimedPremium.clear();
                plugin.getFeatureStore().markDirty(f);
                Msg.ok(sender, "Reset " + f.getName() + "'s pass progress.");
            }
            case "info" -> Msg.send(sender, f.getName() + ": tier <white>" + tierForXp(f.passXp) + "<gray>, XP <white>" + f.passXp
                + "<gray>, best tier ever <white>" + f.passMaxTierEver + "<gray>, claimed free/premium <white>" + f.passClaimedFree.size() + "/" + f.passClaimedPremium.size());
            default -> Msg.err(sender, "Unknown admin subcommand.");
        }
        return true;
    }

    private static Integer parseInt(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return null; } }
    private static Long parseLong(String s) { try { return Long.parseLong(s); } catch (NumberFormatException e) { return null; } }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("uprisingcore.pass.admin")) return List.of();
        if (args.length == 1) return List.of("admin");
        if (args.length == 2) return List.of("addxp", "setxp", "settier", "info", "reset", "ectier", "reload");
        if (args.length == 3 && !List.of("ectier", "reload").contains(args[1].toLowerCase(Locale.ROOT))) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) names.add(p.getName());
            return names;
        }
        return List.of();
    }
}
