package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Christmas-themed Events management GUI for administrators.
 */
public class EventsGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;

    private final List<String> eventOrder = new ArrayList<>();

    public EventsGUI(UprisingCore plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 54,
            MM.deserialize("<red>🎄 Event Management 🎄"));
        populate();
    }

    private void populate() {
        inventory.clear();
        eventOrder.clear();
        GuiUtils.fillBorder(inventory);

        // Current event status (top bar)
        CoreEvent current = plugin.getEventManager().getCurrentEvent();
        String currentName = (current != null && current.isRunning())
            ? current.getName() : "None";
        String timeLeft = (current != null && current.isRunning())
            ? TimeUtil.toMMSS(current.getSecondsRemaining()) : "N/A";

        inventory.setItem(4, GuiUtils.named(Material.CLOCK,
            "<gold>⚙ Event Control",
            "<gray>Current Event: <white>" + currentName,
            "<gray>Time Remaining: <yellow>" + timeLeft,
            "<gray>Auto-Scheduler: <white>" + (plugin.getEventScheduler().isEnabled() ? "<green>ON" : "<red>OFF"),
            "<gray>Next Auto-Event: <white>" + TimeUtil.toMMSS(plugin.getEventScheduler().getSecondsUntilNext())));

        // Stop current event button
        inventory.setItem(2, GuiUtils.named(Material.RED_CONCRETE,
            "<red>⛔ Stop Current Event",
            "<gray>Stop the currently running event.",
            "",
            (current != null && current.isRunning()) ? "<yellow>Click to stop." : "<gray>No event running."));

        // Toggle scheduler button
        inventory.setItem(6, GuiUtils.named(Material.LEVER,
            plugin.getEventScheduler().isEnabled() ? "<red>🔴 Disable Auto-Scheduler" : "<green>🟢 Enable Auto-Scheduler",
            "<gray>Toggle automatic event rotation.",
            "<gray>Current: <white>" + (plugin.getEventScheduler().isEnabled() ? "<green>ENABLED" : "<red>DISABLED")));

        // Start random event button
        inventory.setItem(1, GuiUtils.named(Material.FIREWORK_ROCKET,
            "<green>▶ Start Random Event",
            "<gray>Start a random enabled event now."));

        // List all registered events
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);
        int idx = 0;

        for (CoreEvent event : plugin.getEventManager().getRegisteredEvents().values()) {
            if (idx >= contentSlots.size()) break;
            eventOrder.add(event.getId());

            List<String> lore = new ArrayList<>();
            lore.add("<gray>ID: <white>" + event.getId());
            lore.add("<gray>Description: <white>" + event.getDescription());
            lore.add("<gray>Duration: <white>" + event.getDurationSeconds() + "s");
            lore.add("<gray>Auto: <white>" + (event.isAutomatic() ? "<green>Yes" : "<red>No"));
            lore.add("<gray>Status: " + (event.isRunning() ? "<green>RUNNING" : "<gray>Idle"));
            lore.add("");
            lore.add("<green>Left-click <gray>to start");
            if (event.isRunning()) lore.add("<red>Right-click <gray>to stop");

            Material icon;
            if (event.getId().equals("koth"))         icon = Material.IRON_SWORD;
            else if (event.getId().equals("double-coins")) icon = Material.GOLD_INGOT;
            else                                       icon = Material.FIREWORK_STAR;

            var item = GuiUtils.named(icon,
                (event.isRunning() ? "<green>▶ " : "<gray>◼ ") + event.getName(),
                lore.toArray(new String[0]));
            if (event.isRunning()) GuiUtils.addGlow(item);
            inventory.setItem(contentSlots.get(idx), item);
            idx++;
        }

        inventory.setItem(49, GuiUtils.closeButton());
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();

        if (slot == 49) { viewer.closeInventory(); return; }

        // Stop current event
        if (slot == 2) {
            if (!viewer.hasPermission("uprisingcore.events.stop")) return;
            viewer.closeInventory();
            ConfirmGUI confirm = new ConfirmGUI(viewer,
                "Stop Current Event",
                "Stop the currently running event?",
                p -> {
                    plugin.getEventManager().stopCurrentEvent();
                    MessageUtil.send(p, "<green>Event stopped.");
                    new EventsGUI(plugin, p).open();
                },
                p -> new EventsGUI(plugin, p).open()
            );
            confirm.open();
            return;
        }

        // Toggle scheduler
        if (slot == 6) {
            if (!viewer.hasPermission("uprisingcore.events.start")) return;
            plugin.getEventScheduler().setEnabled(!plugin.getEventScheduler().isEnabled());
            MessageUtil.send(viewer, "<gold>Auto-scheduler is now "
                + (plugin.getEventScheduler().isEnabled() ? "<green>ENABLED" : "<red>DISABLED"));
            populate();
            return;
        }

        // Start random event
        if (slot == 1) {
            if (!viewer.hasPermission("uprisingcore.events.start")) return;
            viewer.closeInventory();
            boolean started = plugin.getEventManager().startRandomEvent();
            MessageUtil.send(viewer, started ? "<green>Random event started!" : "<red>No events available.");
            return;
        }

        // Event item clicks
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);
        int idx = contentSlots.indexOf(slot);
        if (idx < 0 || idx >= eventOrder.size()) return;

        String eventId = eventOrder.get(idx);
        CoreEvent coreEvent = plugin.getEventManager().getEvent(eventId);
        if (coreEvent == null) return;

        if (event.isLeftClick()) {
            if (!viewer.hasPermission("uprisingcore.events.start")) return;
            viewer.closeInventory();
            plugin.getEventManager().startEvent(eventId);
            MessageUtil.send(viewer, "<green>Started event: <white>" + coreEvent.getName());
        } else if (event.isRightClick() && coreEvent.isRunning()) {
            if (!viewer.hasPermission("uprisingcore.events.stop")) return;
            viewer.closeInventory();
            coreEvent.stop(false);
            MessageUtil.send(viewer, "<yellow>Stopped event: <white>" + coreEvent.getName());
        }
    }

    public void open() { viewer.openInventory(inventory); }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
