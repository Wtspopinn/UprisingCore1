package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

/**
 * Central statistics hub. Every gameplay action reports a (stat, amount) pair here; this class updates the lifetime
 * counter and then fans the change out to missions, achievements and seasonal pass XP.
 *
 * <p>For "max" stats ({@link Stat#MAX_STATS}) the amount is the observed value (e.g. the current killstreak) and the
 * stored value is the best seen. All other stats are running totals.</p>
 *
 * <p>Reward payouts can themselves report stats (coins earned, ...). Those follow-up updates are queued and processed
 * after the current one so rewards never recurse into each other or modify lists while they are iterated.</p>
 */
public final class ProgressManager {
    private final UprisingCore plugin;
    private final Deque<Runnable> queue = new ArrayDeque<>();
    private boolean processing;

    public ProgressManager(UprisingCore plugin) {
        this.plugin = plugin;
        // Playtime: one tick per minute for every online, non-AFK player.
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (plugin.getAfkManager() != null && plugin.getAfkManager().isAfk(p)) continue;
                add(p.getUniqueId(), Stat.PLAY_MINUTES, 1);
            }
        }, 1200L, 1200L);
    }

    public void add(Player player, String stat, long amount) { add(player.getUniqueId(), stat, amount); }

    public void add(UUID uuid, String stat, long amount) {
        if (amount <= 0) return;
        queue.add(() -> apply(uuid, stat, amount));
        if (processing) return;
        processing = true;
        try {
            Runnable r;
            while ((r = queue.poll()) != null) {
                try { r.run(); }
                catch (Exception e) { plugin.getLogger().warning("Progress update failed for " + stat + ": " + e); }
            }
        } finally { processing = false; }
    }

    private void apply(UUID uuid, String stat, long amount) {
        PlayerFeatures f = plugin.getFeatureStore().get(uuid);
        boolean isMax = Stat.MAX_STATS.contains(stat);
        long before = f.stat(stat);
        long after = isMax ? Math.max(before, amount) : before + amount;
        f.stats.put(stat, after);
        plugin.getFeatureStore().markDirty(f);
        Player online = Bukkit.getPlayer(uuid);

        plugin.getMissionManager().onStat(f, online, stat, amount, isMax);
        plugin.getAchievementManager().onStat(f, online, stat);
        if (!isMax) plugin.getPassManager().onStat(uuid, stat, amount);
    }

    /** Called by {@link LedgerManager} for every recorded coin movement. */
    public void onLedger(UUID uuid, TxType type, double signed) {
        if (signed > 0 && type.isEarned()) add(uuid, Stat.COINS_EARNED, (long) signed);
        else if (signed < 0) {
            switch (type) {
                case SHOP_PURCHASE, WEAPONSHOP_PURCHASE, KIT_PURCHASE, KEY_PURCHASE, TITLE_PURCHASE,
                     EFFECT_PURCHASE, CLAN_FEE -> add(uuid, Stat.COINS_SPENT, (long) -signed);
                default -> { }
            }
        }
    }
}
