package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Daily rewards with a streak calendar (gameplay.yml &rarr; daily.*). A reward can be claimed every
 * {@code daily.cooldown-hours}; claiming again within {@code daily.streak-break-hours} continues the streak,
 * otherwise the streak restarts. Rewards use the shared {@link Reward} format per streak day and the calendar repeats.
 * If no calendar entry exists the old {@code features.daily-reward} coin amount from config.yml is paid.
 * The claim timestamp is saved BEFORE the reward is paid, so it cannot be claimed twice.
 */
public final class DailyManager implements CommandExecutor {
    private final UprisingCore plugin;

    public DailyManager(UprisingCore plugin) { this.plugin = plugin; }

    public long cooldownMillis() { return Math.max(1, plugin.getGameplayConfig().main().getLong("daily.cooldown-hours", 24)) * 3_600_000L; }
    public long breakMillis() { return Math.max(1, plugin.getGameplayConfig().main().getLong("daily.streak-break-hours", 48)) * 3_600_000L; }

    public int cycleLength() {
        ConfigurationSection s = plugin.getGameplayConfig().main().getConfigurationSection("daily.rewards");
        int max = 0;
        if (s != null) for (String k : s.getKeys(false)) { try { max = Math.max(max, Integer.parseInt(k)); } catch (NumberFormatException ignored) { } }
        return Math.max(1, max);
    }

    public Reward rewardForDay(int day) {
        ConfigurationSection s = plugin.getGameplayConfig().main().getConfigurationSection("daily.rewards." + day);
        if (s == null) {
            Reward r = new Reward();
            r.coins = Math.max(1, plugin.getConfig().getDouble("features.daily-reward", 100));
            return r;
        }
        return Reward.parse(s);
    }

    public boolean canClaim(PlayerFeatures f) { return System.currentTimeMillis() - f.dailyLastClaim >= cooldownMillis(); }

    public long remainingMillis(PlayerFeatures f) { return Math.max(0, cooldownMillis() - (System.currentTimeMillis() - f.dailyLastClaim)); }

    /** Streak day (1-based, within the calendar) the player will receive on their next claim. */
    public int nextDay(PlayerFeatures f) {
        boolean continues = f.dailyLastClaim > 0 && System.currentTimeMillis() - f.dailyLastClaim <= breakMillis();
        int streak = continues ? f.dailyStreak + 1 : 1;
        return ((streak - 1) % cycleLength()) + 1;
    }

    public boolean claim(Player p) {
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        long now = System.currentTimeMillis();
        if (!canClaim(f)) { Msg.err(p, "Your next daily reward is in " + Msg.duration(remainingMillis(f)) + "."); return false; }
        boolean continues = f.dailyLastClaim > 0 && now - f.dailyLastClaim <= breakMillis();
        f.dailyStreak = continues ? f.dailyStreak + 1 : 1;
        f.dailyLastClaim = now;
        int day = ((f.dailyStreak - 1) % cycleLength()) + 1;
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(p.getUniqueId());                 // save first, then pay
        plugin.getRewardService().grant(p.getUniqueId(), rewardForDay(day), TxType.DAILY_REWARD, "Daily day " + day);
        plugin.getProgressManager().add(p.getUniqueId(), Stat.DAILY_CLAIMS, 1);
        plugin.getProgressManager().add(p.getUniqueId(), Stat.BEST_DAILY_STREAK, f.dailyStreak);
        Msg.ok(p, "Daily reward claimed! Streak: " + f.dailyStreak + " day(s).");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
        return true;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { Msg.err(sender, "Only players can claim daily rewards."); return true; }
        if (!p.hasPermission("uprisingcore.daily")) { Msg.err(p, "You do not have permission."); return true; }
        if (args.length > 0 && args[0].equalsIgnoreCase("claim")) { claim(p); return true; }
        new DailyGui(plugin, p).open();
        return true;
    }
}
