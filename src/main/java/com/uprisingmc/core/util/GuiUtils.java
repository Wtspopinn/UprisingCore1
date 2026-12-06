package com.uprisingmc.core.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Christmas-themed GUI utility class.
 * Provides consistent styling across all UprisingCore GUIs.
 */
public final class GuiUtils {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    // ==================== Christmas Theme Materials ====================
    public static final Material BORDER      = Material.RED_STAINED_GLASS_PANE;
    public static final Material ACCENT      = Material.GREEN_STAINED_GLASS_PANE;
    public static final Material HIGHLIGHT   = Material.YELLOW_STAINED_GLASS_PANE;
    public static final Material DARK_BORDER = Material.BLACK_STAINED_GLASS_PANE;
    public static final Material CLOSE_MAT   = Material.BARRIER;
    public static final Material BACK_MAT    = Material.ARROW;
    public static final Material NEXT_MAT    = Material.LIME_STAINED_GLASS_PANE;
    public static final Material PREV_MAT    = Material.RED_STAINED_GLASS_PANE;
    public static final Material INFO_MAT    = Material.PAPER;
    public static final Material CONFIRM_MAT = Material.LIME_CONCRETE;
    public static final Material CANCEL_MAT  = Material.RED_CONCRETE;

    private GuiUtils() {}

    // ==================== Item Builders ====================

    public static ItemStack named(Material mat, String mmName, String... mmLoreLines) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.displayName(MM.deserialize(mmName));

        List<Component> lore = new ArrayList<>();
        for (String line : mmLoreLines) {
            lore.add(MM.deserialize(line));
        }
        meta.lore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS,
                          ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemStack named(Material mat, String mmName, List<String> mmLoreLines) {
        return named(mat, mmName, mmLoreLines.toArray(new String[0]));
    }

    public static ItemStack glassPane(Material mat, String mmName) {
        return named(mat, mmName);
    }

    // ==================== Standard Buttons ====================

    public static ItemStack closeButton() {
        return named(CLOSE_MAT,
            "<red>✕ Close",
            "<gray>Click to close this menu.");
    }

    public static ItemStack backButton() {
        return named(BACK_MAT,
            "<yellow>← Back",
            "<gray>Click to go back.");
    }

    public static ItemStack nextPageButton(int nextPage) {
        return named(NEXT_MAT,
            "<green>Next Page →",
            "<gray>Go to page <white>" + nextPage);
    }

    public static ItemStack prevPageButton(int prevPage) {
        return named(PREV_MAT,
            "<red>← Previous Page",
            "<gray>Go to page <white>" + prevPage);
    }

    public static ItemStack confirmButton(String action) {
        return named(CONFIRM_MAT,
            "<green>✓ Confirm",
            "<gray>" + action,
            "",
            "<yellow>Click to confirm.");
    }

    public static ItemStack cancelButton() {
        return named(CANCEL_MAT,
            "<red>✗ Cancel",
            "<gray>Click to cancel.");
    }

    public static ItemStack infoItem(String title, String... lore) {
        return named(INFO_MAT, title, lore);
    }

    // ==================== GUI Layout ====================

    /**
     * Fill all 9 slots of the top and bottom rows with the border pane.
     * Also fills leftmost and rightmost columns.
     */
    public static void fillBorder(Inventory inv) {
        ItemStack border = glassPane(BORDER, " ");
        int size = inv.getSize();
        int rows = size / 9;

        for (int col = 0; col < 9; col++) {
            inv.setItem(col, border);                  // Top row
            inv.setItem(size - 9 + col, border);       // Bottom row
        }
        for (int row = 1; row < rows - 1; row++) {
            inv.setItem(row * 9, border);              // Left column
            inv.setItem(row * 9 + 8, border);          // Right column
        }
    }

    /**
     * Fill the entire inventory with a single glass pane.
     */
    public static void fill(Inventory inv, Material mat) {
        ItemStack pane = glassPane(mat, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            inv.setItem(i, pane);
        }
    }

    /**
     * Fill only empty slots with the given item.
     */
    public static void fillEmpty(Inventory inv, Material mat) {
        ItemStack pane = glassPane(mat, " ");
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) {
                inv.setItem(i, pane);
            }
        }
    }

    /**
     * Place standard navigation buttons in the bottom row.
     * Slot 45=back, 48=close, 49=info, 50=next, 53=extra
     */
    public static void placeNavigation(Inventory inv, boolean hasPrev, boolean hasNext,
                                       int currentPage, String infoTitle) {
        int base = inv.getSize() - 9;
        if (hasPrev) inv.setItem(base,     prevPageButton(currentPage));
        inv.setItem(base + 3, closeButton());
        if (infoTitle != null) {
            inv.setItem(base + 4, named(INFO_MAT, infoTitle,
                "<gray>Page <white>" + (currentPage + 1)));
        }
        if (hasNext) inv.setItem(base + 8, nextPageButton(currentPage + 2));
    }

    // ==================== Enchanted Glow ====================

    public static ItemStack addGlow(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.addEnchant(Enchantment.UNBREAKING, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    // ==================== Slot Utilities ====================

    /** All slots in a 54-slot inventory that form the border */
    public static List<Integer> getBorderSlots(int size) {
        List<Integer> slots = new ArrayList<>();
        int rows = size / 9;
        for (int col = 0; col < 9; col++) {
            slots.add(col);
            slots.add(size - 9 + col);
        }
        for (int row = 1; row < rows - 1; row++) {
            slots.add(row * 9);
            slots.add(row * 9 + 8);
        }
        return slots;
    }

    public static boolean isBorderSlot(int slot, int inventorySize) {
        int rows = inventorySize / 9;
        int row = slot / 9;
        int col = slot % 9;
        return row == 0 || row == rows - 1 || col == 0 || col == 8;
    }

    /** Inner content slots (not border) of a 54-slot inventory */
    public static List<Integer> getContentSlots(int size) {
        List<Integer> slots = new ArrayList<>();
        int rows = size / 9;
        for (int row = 1; row < rows - 1; row++) {
            for (int col = 1; col < 8; col++) {
                slots.add(row * 9 + col);
            }
        }
        return slots;
    }
}
