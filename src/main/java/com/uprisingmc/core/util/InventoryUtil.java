package com.uprisingmc.core.util;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public final class InventoryUtil {
    private InventoryUtil() {}
    public static boolean canFit(Inventory inventory, ItemStack item) {
        return canFitAll(inventory, new ItemStack[]{item});
    }
    public static boolean canFitAll(Inventory inventory, ItemStack[] items) {
        ItemStack[] contents = inventory.getStorageContents();
        for (int i = 0; i < contents.length; i++) if (contents[i] != null) contents[i] = contents[i].clone();
        for (ItemStack original : items) {
            if (original == null || original.getType().isAir()) continue;
            int remaining = original.getAmount();
            for (int i = 0; i < contents.length && remaining > 0; i++) {
                ItemStack existing = contents[i];
                if (existing == null || existing.getType().isAir()) {
                    int placed = Math.min(remaining, original.getMaxStackSize());
                    ItemStack copy = original.clone(); copy.setAmount(placed); contents[i] = copy; remaining -= placed;
                } else if (existing.isSimilar(original)) {
                    int room = Math.max(0, existing.getMaxStackSize() - existing.getAmount());
                    int placed = Math.min(remaining, room);
                    existing.setAmount(existing.getAmount() + placed); remaining -= placed;
                }
            }
            if (remaining > 0) return false;
        }
        return true;
    }
}
