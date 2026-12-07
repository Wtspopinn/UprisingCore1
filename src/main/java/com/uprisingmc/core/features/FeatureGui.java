package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

/**
 * Base class for every gameplay GUI. {@link FeatureGuiListener} cancels all clicks/drags in these inventories
 * by default (so nothing can be taken out or shift-clicked in) and then routes the click to the GUI,
 * after verifying that the clicking player is the player the GUI was created for.
 */
public abstract class FeatureGui implements InventoryHolder {
    protected final UprisingCore plugin;
    protected final Player viewer;
    protected final Inventory inventory;

    protected FeatureGui(UprisingCore plugin, Player viewer, int size, String mmTitle) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, size, Msg.mm(mmTitle));
    }

    /** A click inside the GUI's own (top) inventory. The event is already cancelled. */
    public abstract void handleClick(InventoryClickEvent event);

    /** A click in the player's own inventory while this GUI is open. The event is already cancelled. */
    public void handleBottomClick(InventoryClickEvent event) { }

    public void onClose(InventoryCloseEvent event) { }

    public Player getViewer() { return viewer; }

    public void open() { viewer.openInventory(inventory); }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
