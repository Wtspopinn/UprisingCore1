package com.uprisingmc.core.shop;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.InventoryUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Christmas-themed shop GUI with categories, pages, and purchase confirmation.
 */
public class ShopGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;

    // "categories" for the category selector, or a category ID for items
    private String mode;   // "categories" or category id
    private int page;
    private boolean hasNextPage;

    private final List<String> categoryOrder = new ArrayList<>();
    private final List<String> itemOrder = new ArrayList<>();

    public ShopGUI(UprisingCore plugin, Player viewer) {
        this(plugin, viewer, "categories", 0);
    }

    public ShopGUI(UprisingCore plugin, Player viewer, String mode, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.mode = mode;
        this.page = page;
        this.inventory = Bukkit.createInventory(this, 54,
            MM.deserialize("<dark_red><bold>UPRISING <gray>• <gold>COIN MARKET"));
        populate();
    }

    private void populate() {
        inventory.clear();
        categoryOrder.clear();
        itemOrder.clear();
        GuiUtils.fillBorder(inventory);

        if (mode.equals("categories")) {
            populateCategories();
        } else {
            populateItems();
        }
    }

    private void populateCategories() {
        List<String> cats = plugin.getShopManager().getCategoryIds();
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        for (int i = 0; i < Math.min(cats.size(), contentSlots.size()); i++) {
            String catId = cats.get(i);
            categoryOrder.add(catId);
            String catName = plugin.getShopManager().getCategoryName(catId);
            Material catIcon = plugin.getShopManager().getCategoryIcon(catId);
            int itemCount = plugin.getShopManager().getItems(catId).size();

            ItemStack display = GuiUtils.named(catIcon,
                catName,
                "<gray>" + itemCount + " items available",
                "",
                "<gray>Browse available items", "", "<yellow>Click to view offers");
            GuiUtils.addGlow(display);
            inventory.setItem(contentSlots.get(i), display);
        }

        // Balance display
        double balance = plugin.getEconomyManager().getBalance(viewer);
        inventory.setItem(49, GuiUtils.named(Material.GOLD_INGOT,
            "<gold>✦ Your Coin Balance",
            "<yellow>" + plugin.getEconomyManager().format(balance)));

        inventory.setItem(48, GuiUtils.closeButton());
    }

    private void populateItems() {
        List<ShopItem> shopItems = plugin.getShopManager().getItems(mode);
        int perPage = 28;
        int start = page * perPage;
        int end = Math.min(start + perPage, shopItems.size());

        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        for (int i = start; i < end; i++) {
            ShopItem si = shopItems.get(i);
            int slotIdx = i - start;
            if (slotIdx >= contentSlots.size()) break;

            itemOrder.add(si.getId());
            inventory.setItem(contentSlots.get(slotIdx), buildShopItemDisplay(si));
        }

        // Navigation buttons
        boolean hasPrev = page > 0;
        boolean hasNext = end < shopItems.size();
        this.hasNextPage = hasNext;

        if (hasPrev) inventory.setItem(45, GuiUtils.prevPageButton(page));
        if (hasNext) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));

        // Back to categories
        inventory.setItem(46, GuiUtils.named(Material.ARROW,
            "<gold>← Back to Categories",
            "<gray>Return to the market categories."));

        // Balance display
        double balance = plugin.getEconomyManager().getBalance(viewer);
        inventory.setItem(49, GuiUtils.named(Material.GOLD_INGOT,
            "<gold>✦ Your Coin Balance",
            "<yellow>" + plugin.getEconomyManager().format(balance),
            "",
            "<gray>Category: <white>" + plugin.getShopManager().getCategoryName(mode),
            "<gray>Page: <white>" + (page + 1)));

        inventory.setItem(48, GuiUtils.closeButton());
    }

    private ItemStack buildShopItemDisplay(ShopItem si) {
        boolean canAfford = plugin.getEconomyManager().has(viewer, si.getPrice());

        // Build lore with price info appended
        List<String> lore = new ArrayList<>(si.getLore());
        if (!lore.isEmpty()) lore.add("");
        lore.add("<gray>Price: " + (canAfford ? "<green>" : "<red>")
            + plugin.getEconomyManager().format(si.getPrice()));
        lore.add("<gray>Amount: <white>" + si.getAmount());
        lore.add("");
        lore.add(canAfford ? "<green>Click to purchase!" : "<red>Cannot afford!");

        ItemStack base = si.buildItemStack();
        ItemMeta meta = base.getItemMeta();
        if (meta != null) {
            List<net.kyori.adventure.text.Component> loreCmps = lore.stream()
                .map(MM::deserialize).toList();
            // Merge with existing lore
            List<net.kyori.adventure.text.Component> existingLore =
                meta.hasLore() ? new ArrayList<>(meta.lore()) : new ArrayList<>();
            if (existingLore.isEmpty()) {
                meta.lore(loreCmps);
            } else {
                existingLore.add(MM.deserialize(""));
                existingLore.addAll(loreCmps.subList(si.getLore().size(), loreCmps.size()));
                meta.lore(existingLore);
            }
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES,
                              org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            base.setItemMeta(meta);
        }
        if (canAfford) GuiUtils.addGlow(base);
        return base;
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        if (mode.equals("categories")) {
            // Close button
            if (slot == 48) { viewer.closeInventory(); return; }

            // Category selection
            int idx = contentSlots.indexOf(slot);
            if (idx >= 0 && idx < categoryOrder.size()) {
                String catId = categoryOrder.get(idx);
                new ShopGUI(plugin, viewer, catId, 0).open();
            }
        } else {
            // Items mode
            if (slot == 48) { viewer.closeInventory(); return; }
            if (slot == 46) { new ShopGUI(plugin, viewer, "categories", 0).open(); return; }
            if (slot == 45 && page > 0) { new ShopGUI(plugin, viewer, mode, page - 1).open(); return; }
            if (slot == 53 && hasNextPage) { new ShopGUI(plugin, viewer, mode, page + 1).open(); return; }

            int idx = contentSlots.indexOf(slot);
            if (idx < 0 || idx >= itemOrder.size()) return;

            String itemId = itemOrder.get(idx);
            ShopItem si = plugin.getShopManager().getItem(mode, itemId);
            if (si == null) return;

            viewer.closeInventory();
            String desc = "Buy <white>" + si.getAmount() + "x " +
                si.getMaterial().name().replace("_", " ").toLowerCase() +
                " <gray>for <gold>" + plugin.getEconomyManager().format(si.getPrice());

            ConfirmGUI confirm = new ConfirmGUI(viewer,
                "Purchase " + si.getMaterial().name(),
                desc,
                p -> {
                    ItemStack purchase = si.buildItemStack();
                    if (!InventoryUtil.canFit(p.getInventory(), purchase)) {
                        MessageUtil.send(p, "<red>Your inventory does not have enough space for this item.");
                        new ShopGUI(plugin, p, mode, page).open();
                        return;
                    }
                    if (!plugin.getEconomyManager().withdraw(p.getUniqueId(), si.getPrice(), si.getCrateKey() != null ? com.uprisingmc.core.features.TxType.KEY_PURCHASE : com.uprisingmc.core.features.TxType.SHOP_PURCHASE, si.getMaterial().name())) {
                        MessageUtil.send(p, plugin.getConfigManager().getMessage("shop.cannot-afford"));
                        new ShopGUI(plugin, p, mode, page).open();
                        return;
                    }
                    p.getInventory().addItem(purchase);
                    if (plugin.getProgressManager() != null) plugin.getProgressManager().add(p.getUniqueId(), si.getCrateKey() != null ? com.uprisingmc.core.features.Stat.KEYS_BOUGHT : com.uprisingmc.core.features.Stat.SHOP_PURCHASES, 1);
                    MessageUtil.send(p, plugin.getConfigManager().getMessage("shop.purchased",
                        "{item}", si.getMaterial().name().replace("_", " "),
                        "{amount}", String.valueOf(si.getAmount()),
                        "{price}", plugin.getEconomyManager().format(si.getPrice())));
                    new ShopGUI(plugin, p, mode, page).open();
                },
                p -> new ShopGUI(plugin, p, mode, page).open()
            );
            confirm.open();
        }
    }

    public void open() { viewer.openInventory(inventory); }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
