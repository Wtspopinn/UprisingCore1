package com.uprisingmc.core.kits;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Allows admins to freely edit a kit's contents by placing items in an open inventory.
 * On close (handled by GUIListener), the contents are automatically saved to the kit.
 */
public class KitContentsEditor implements InventoryHolder {

    private final Kit kit;
    private final Player admin;
    private final Inventory inventory;

    public KitContentsEditor(Kit kit, Player admin) {
        this.kit = kit;
        this.admin = admin;

        this.inventory = Bukkit.createInventory(this, 36,
            MiniMessage.miniMessage().deserialize(
                "<gold>🎁 Kit Contents: <white>" + kit.getName()));

        // Load current kit items into the inventory
        ItemStack[] contents = kit.getContents();
        for (int i = 0; i < Math.min(contents.length, 36); i++) {
            if (contents[i] != null && contents[i].getType() != Material.AIR) {
                inventory.setItem(i, contents[i].clone());
            }
        }
    }

    /**
     * Called by GUIListener on inventory close.
     * Saves whatever is in the inventory as the new kit contents.
     */
    public void save() {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : inventory.getContents()) {
            if (item != null && item.getType() != Material.AIR) {
                items.add(item.clone());
            }
        }
        kit.setContents(items.toArray(new ItemStack[0]));
        // Note: GUIListener calls plugin.getKitManager().saveKits() after this
    }

    public void open() {
        admin.openInventory(inventory);
        admin.sendMessage(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
            .deserialize("<gold>Place items to add them to the kit. Close the inventory to save."));
    }

    public Kit getKit() { return kit; }
    public Player getAdmin() { return admin; }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
