package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 * Abstract base class for all UprisingCore events.
 * Subclasses implement the specific event logic.
 */
public abstract class CoreEvent {

    protected final UprisingCore plugin;
    protected boolean running;
    protected BukkitTask task;
    protected BossBar bossBar;
    protected int secondsRemaining;

    protected CoreEvent(UprisingCore plugin) {
        this.plugin = plugin;
        this.running = false;
    }

    // ==================== Abstract Methods ====================

    public abstract String getId();
    public abstract String getName();
    public abstract String getDescription();

    protected abstract void onStart();
    protected abstract void onStop(boolean natural);
    protected abstract void onTick();

    // ==================== Lifecycle ====================

    public final void start() {
        if (running) return;
        running = true;
        secondsRemaining = getDurationSeconds();

        // Announce start
        String startMsg = plugin.getConfigManager().getEvents()
            .getString("events." + getId() + ".start-message",
                "<gold>🎄 <yellow><bold>" + getName() + " <reset><gold>has begun!");
        MessageUtil.broadcast(startMsg);

        onStart();

        // Tick every second
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (secondsRemaining <= 0) {
                stop(true);
                return;
            }
            onTick();
            secondsRemaining--;
        }, 20L, 20L);
    }

    public final void stop(boolean natural) {
        if (!running) return;
        running = false;

        if (task != null) {
            task.cancel();
            task = null;
        }

        hideBossBar();

        String stopMsg;
        if (natural) {
            stopMsg = plugin.getConfigManager().getEvents()
                .getString("events." + getId() + ".end-message",
                    "<gold>🎄 <yellow><bold>" + getName() + " <reset><gold>has ended!");
        } else {
            stopMsg = "<gray>Event <yellow>" + getName() + " <gray>was stopped by an admin.";
        }
        MessageUtil.broadcast(stopMsg);

        onStop(natural);
    }

    // ==================== Boss Bar ====================

    protected void showBossBar(String title, float progress, BossBar.Color color) {
        hideBossBar();
        bossBar = BossBar.bossBar(
            net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(title),
            Math.max(0f, Math.min(1f, progress)),
            color,
            BossBar.Overlay.PROGRESS
        );
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.showBossBar(bossBar);
        }
    }

    protected void updateBossBar(String title, float progress) {
        if (bossBar == null) return;
        bossBar.name(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(title));
        bossBar.progress(Math.max(0f, Math.min(1f, progress)));
    }

    protected void hideBossBar() {
        if (bossBar == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(bossBar);
        }
        bossBar = null;
    }

    protected void showBossBarToPlayer(Player player) {
        if (bossBar != null) player.showBossBar(bossBar);
    }

    // ==================== Participant Notifications ====================

    protected void broadcast(String mmMessage) {
        MessageUtil.broadcast(mmMessage);
    }

    // ==================== Coin Reward ====================

    protected void rewardCoins(Player player, double amount) {
        plugin.getEconomyManager().deposit(player.getUniqueId(), amount, com.uprisingmc.core.features.TxType.EVENT_REWARD, "Event win");
        MessageUtil.send(player, "<gold>🎁 You received <yellow>"
            + plugin.getEconomyManager().format(amount) + " <gold>for winning the event!");
    }

    // ==================== Config Helpers ====================

    public int getDurationSeconds() {
        return plugin.getConfigManager().getEvents()
            .getInt("events." + getId() + ".duration", 300);
    }

    public boolean isAutomatic() {
        return plugin.getConfigManager().getEvents()
            .getBoolean("events." + getId() + ".automatic", true);
    }

    // ==================== Getters ====================

    public boolean isRunning() { return running; }
    public int getSecondsRemaining() { return secondsRemaining; }
    public BossBar getBossBar() { return bossBar; }
}
