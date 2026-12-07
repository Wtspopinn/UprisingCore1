package com.uprisingmc.core.features;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

/**
 * Central, validating router for all {@link FeatureGui} inventories.
 * <ul>
 *   <li>Every click and drag is cancelled first (no item theft, no shift-click duplication, no hotbar swaps).</li>
 *   <li>The click is forwarded only if the clicker is the GUI's own viewer.</li>
 * </ul>
 */
public final class FeatureGuiListener implements Listener {

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof FeatureGui gui)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!player.getUniqueId().equals(gui.getViewer().getUniqueId())) return;
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) return;
        if (clicked == top) gui.handleClick(event);
        else gui.handleBottomClick(event);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof FeatureGui) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getView().getTopInventory().getHolder(false) instanceof FeatureGui gui) gui.onClose(event);
    }
}
