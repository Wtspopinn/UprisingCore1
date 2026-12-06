package com.uprisingmc.core.gui;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.kits.KitContentsEditor;
import com.uprisingmc.core.kits.KitsEditorGUI;
import com.uprisingmc.core.kits.KitsGUI;
import com.uprisingmc.core.punishment.PunishmentsGUI;
import com.uprisingmc.core.screenshare.ScreenShareGUI;
import com.uprisingmc.core.shop.ShopGUI;
import com.uprisingmc.core.weaponshop.WeaponShopGUI;
import com.uprisingmc.core.events.EventsGUI;
import com.uprisingmc.core.gui.ConfirmGUI;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * Central listener that routes all inventory click events to the correct GUI handler.
 * Also prevents item theft/duplication in all GUI inventories.
 */
public class GUIListener implements Listener {

    private final UprisingCore plugin;

    public GUIListener(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        Inventory topInv = event.getView().getTopInventory();
        InventoryHolder holder = topInv.getHolder();

        // === Shop GUI ===
        if (holder instanceof ShopGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }

        // === WeaponShop GUI ===
        if (holder instanceof WeaponShopGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) gui.handleClick(event);
            return;
        }

        // === Kits GUI (browser) ===
        if (holder instanceof KitsGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }

        // === Kits Editor GUI ===
        if (holder instanceof KitsEditorGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }

        // === Kit Contents Editor (allow free manipulation) ===
        if (holder instanceof KitContentsEditor) {
            // Let the player freely add/remove items - we save on close
            return;
        }

        // === Confirm GUI ===
        if (holder instanceof ConfirmGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }

        // === Punishments GUI ===
        if (holder instanceof PunishmentsGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }

        // === Screen Share GUI ===
        if (holder instanceof ScreenShareGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }

        // === Events GUI ===
        if (holder instanceof EventsGUI gui) {
            event.setCancelled(true);
            if (event.getClickedInventory() == topInv) {
                gui.handleClick(event);
            }
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = false)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player)) return;

        Inventory topInv = event.getView().getTopInventory();
        InventoryHolder holder = topInv.getHolder();

        // Cancel dragging in all our GUIs (except kit contents editor)
        if (holder instanceof ShopGUI
            || holder instanceof WeaponShopGUI
            || holder instanceof KitsGUI
            || holder instanceof KitsEditorGUI
            || holder instanceof ConfirmGUI
            || holder instanceof PunishmentsGUI
            || holder instanceof ScreenShareGUI
            || holder instanceof EventsGUI) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory topInv = event.getView().getTopInventory();
        InventoryHolder holder = topInv.getHolder();

        // === Kit Contents Editor: save on close ===
        if (holder instanceof KitContentsEditor editor) {
            editor.save();
            plugin.getKitManager().saveKits();
        }
    }
}
