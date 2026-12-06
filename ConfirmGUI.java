package com.uprisingmc.core.gui;

import com.uprisingmc.core.util.GuiUtils;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

/**
 * Reusable Christmas-themed confirmation GUI.
 * Shows a confirm (green) and cancel (red) button with a description.
 * On confirm: runs the confirmAction. On cancel: runs the cancelAction.
 */
public class ConfirmGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final Player player;
    private final Inventory inventory;
    private final Consumer<Player> confirmAction;
    private final Consumer<Player> cancelAction;

    public ConfirmGUI(Player player, String title, String description,
                      Consumer<Player> confirmAction, Consumer<Player> cancelAction) {
        this.player = player;
        this.confirmAction = confirmAction;
        this.cancelAction = cancelAction;

        this.inventory = Bukkit.createInventory(this, 27,
            MM.deserialize("<red>🎄 <dark_red>Confirm Action <red>🎄"));

        build(description);
    }

    private void build(String description) {
        GuiUtils.fill(inventory, Material.BLACK_STAINED_GLASS_PANE);

        // Title display (slot 4)
        inventory.setItem(4, GuiUtils.named(Material.PAPER,
            "<gold>⚠ Confirmation Required",
            "<gray>" + description));

        // Confirm button (slot 11 - left)
        inventory.setItem(11, GuiUtils.confirmButton(description));

        // Spacer (slot 13)
        inventory.setItem(13, GuiUtils.glassPane(Material.YELLOW_STAINED_GLASS_PANE, " "));

        // Cancel button (slot 15 - right)
        inventory.setItem(15, GuiUtils.cancelButton());
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 11) {
            player.closeInventory();
            confirmAction.accept(player);
        } else if (slot == 15) {
            player.closeInventory();
            if (cancelAction != null) cancelAction.accept(player);
        }
    }

    public void open() {
        player.openInventory(inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
