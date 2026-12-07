package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/** /pv menu: one chest icon per unlocked vault. */
public final class VaultMenuGui extends FeatureGui {
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};

    public VaultMenuGui(UprisingCore plugin, Player viewer) {
        super(plugin, viewer, 36, "<dark_red><bold>YOUR VAULTS");
        GuiUtils.fill(inventory, Material.BLACK_STAINED_GLASS_PANE);
        int count = plugin.getVaultManager().vaultCount(viewer.getUniqueId());
        for (int i = 0; i < Math.min(count, SLOTS.length); i++)
            inventory.setItem(SLOTS[i], ItemParser.named(Material.CHEST, "<gold>Vault #" + (i + 1), "<gray>Click to open."));
        inventory.setItem(31, GuiUtils.closeButton());
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 31) { viewer.closeInventory(); return; }
        for (int i = 0; i < SLOTS.length; i++) {
            if (SLOTS[i] == slot && event.getCurrentItem() != null && event.getCurrentItem().getType() == Material.CHEST) {
                viewer.closeInventory();
                plugin.getVaultManager().openVault(viewer, viewer.getUniqueId(), i + 1);
                return;
            }
        }
    }
}
