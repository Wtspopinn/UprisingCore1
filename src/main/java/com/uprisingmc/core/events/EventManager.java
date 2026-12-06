package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.*;

/**
 * Manages all events, tracks the currently running event, and handles event lifecycle.
 */
public class EventManager implements Listener {

    private final UprisingCore plugin;

    // All registered events
    private final Map<String, CoreEvent> registeredEvents = new LinkedHashMap<>();

    // Currently running event (at most one at a time)
    private CoreEvent currentEvent;

    public EventManager(UprisingCore plugin) {
        this.plugin = plugin;
        registerBuiltInEvents();
    }

    private void registerBuiltInEvents() {
        register(new KOTHEvent(plugin));
        register(new DoubleCoinsEvent(plugin));
        register(new KillEvent(plugin));
    }

    public void register(CoreEvent event) {
        registeredEvents.put(event.getId(), event);
    }

    // ==================== Start / Stop ====================

    public boolean startEvent(String eventId) {
        CoreEvent event = registeredEvents.get(eventId.toLowerCase());
        if (event == null) return false;

        if (currentEvent != null && currentEvent.isRunning()) {
            MessageUtil.broadcast("<yellow>Stopping current event to start " + event.getName() + "...");
            currentEvent.stop(false);
        }

        currentEvent = event;
        event.start();
        return true;
    }

    public void stopCurrentEvent() {
        if (currentEvent != null && currentEvent.isRunning()) {
            currentEvent.stop(false);
        }
        currentEvent = null;
    }

    public boolean startRandomEvent() {
        List<CoreEvent> available = registeredEvents.values().stream()
            .filter(CoreEvent::isAutomatic)
            .filter(e -> !e.isRunning())
            .toList();
        if (available.isEmpty()) return false;

        CoreEvent chosen = available.get(new Random().nextInt(available.size()));
        return startEvent(chosen.getId());
    }

    // ==================== Kill Forwarding ====================

    /** Called by KillstreakManager when a PvP kill occurs */
    public void onPlayerKill(Player killer, Player victim) {
        if (currentEvent instanceof KillEvent ke && ke.isRunning()) {
            ke.onKill(killer, victim);
        }
    }

    // ==================== Events ====================

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // Show boss bar to newly joining player if event is running
        if (currentEvent != null && currentEvent.isRunning()) {
            currentEvent.showBossBarToPlayer(event.getPlayer());
        }
    }

    // ==================== Accessors ====================

    public CoreEvent getCurrentEvent()  { return currentEvent; }
    public boolean isEventRunning()     { return currentEvent != null && currentEvent.isRunning(); }

    public Map<String, CoreEvent> getRegisteredEvents() {
        return Collections.unmodifiableMap(registeredEvents);
    }

    public CoreEvent getEvent(String id) {
        return registeredEvents.get(id.toLowerCase());
    }

    public List<CoreEvent> getAutomaticEvents() {
        return registeredEvents.values().stream().filter(CoreEvent::isAutomatic).toList();
    }
}
