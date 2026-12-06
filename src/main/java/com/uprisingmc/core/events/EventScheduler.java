package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

import java.util.Random;

/**
 * Automatically starts events at configurable random intervals.
 */
public class EventScheduler {

    private final UprisingCore plugin;
    private final EventManager eventManager;
    private BukkitTask schedulerTask;
    private int secondsUntilNextEvent;
    private boolean enabled;

    public EventScheduler(UprisingCore plugin, EventManager eventManager) {
        this.plugin = plugin;
        this.eventManager = eventManager;
        this.enabled = false;
        reset();
    }

    public void start() {
        if (schedulerTask != null) return;
        enabled = true;
        reset();

        schedulerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
        plugin.getLogger().info("[EventScheduler] Auto-event scheduler started. "
            + "Next event in ~" + secondsUntilNextEvent + "s");
    }

    public void stop() {
        enabled = false;
        if (schedulerTask != null) {
            schedulerTask.cancel();
            schedulerTask = null;
        }
    }

    private void tick() {
        if (!enabled) return;

        // Don't schedule while an event is already running
        if (eventManager.isEventRunning()) {
            reset();
            return;
        }

        secondsUntilNextEvent--;

        // Announce upcoming event
        if (secondsUntilNextEvent == 60) {
            MessageUtil.broadcast(plugin.getConfigManager().getMessage("events.upcoming-1min"));
        } else if (secondsUntilNextEvent == 30) {
            MessageUtil.broadcast(plugin.getConfigManager().getMessage("events.upcoming-30s"));
        } else if (secondsUntilNextEvent == 10) {
            MessageUtil.broadcast(plugin.getConfigManager().getMessage("events.upcoming-10s"));
        }

        if (secondsUntilNextEvent <= 0) {
            boolean started = eventManager.startRandomEvent();
            if (!started) {
                plugin.getLogger().info("[EventScheduler] No events available to start.");
            }
            reset();
        }
    }

    private void reset() {
        int min = plugin.getConfigManager().getEvents().getInt("scheduler.min-interval", 900);
        int max = plugin.getConfigManager().getEvents().getInt("scheduler.max-interval", 1200);
        secondsUntilNextEvent = min + new Random().nextInt(Math.max(1, max - min));
    }

    public void setEnabled(boolean enabled) {
        if (enabled && !this.enabled) start();
        else if (!enabled && this.enabled) stop();
    }

    public boolean isEnabled() { return enabled; }
    public int getSecondsUntilNext() { return secondsUntilNextEvent; }
}
