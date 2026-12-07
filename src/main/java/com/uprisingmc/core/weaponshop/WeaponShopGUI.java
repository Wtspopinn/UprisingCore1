package com.uprisingmc.core.weaponshop;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.InventoryUtil;
import com.uprisingmc.core.util.MessageUtil;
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

/** Merchant-style trade screen backed by the persistent UprisingCore coin economy. */
public final class WeaponShopGUI implements InventoryHolder {
    private static final int PAGE_SIZE = 12;
    private static final int[] TRADE_SLOTS = {
        10, 11, 12, 19, 20, 21, 28, 29, 30, 37, 38, 39
    };
    private static final int COST_SLOT = 23;
    private static final int ARROW_SLOT = 24;
    private static final int RESULT_SLOT = 25;

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;
    private int page;
    private String selectedTradeId;
    private List<WeaponTrade> visibleTrades = new ArrayList<>();

    public WeaponShopGUI(UprisingCore plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 54,
            MiniMessage.miniMessage().deserialize("<dark_green>WeaponShop <gray>• <gold>Villager Trades"));
        populate();
    }

    private void populate() {
        inventory.clear();
        visibleTrades = new ArrayList<>(plugin.getWeaponShopManager().getTrades());
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, visibleTrades.size());
        List<WeaponTrade> pageTrades = new ArrayList<>(visibleTrades.subList(start, end));
        visibleTrades = pageTrades;

        // Soft glass framing keeps the left trade list and right trade preview visually separate.
        ItemStack pane = GuiUtils.named(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>");
        for (int slot = 0; slot < 54; slot++) inventory.setItem(slot, pane);

        for (int i = 0; i < visibleTrades.size(); i++) {
            WeaponTrade trade = visibleTrades.get(i);
            ItemStack display = trade.createItem();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(MiniMessage.miniMessage().deserialize("<gray>Price: <gold>" + plugin.getEconomyManager().format(trade.price())));
                lore.add(MiniMessage.miniMessage().deserialize("<yellow>Click to view this trade"));
                meta.lore(lore);
                display.setItemMeta(meta);
            }
            inventory.setItem(TRADE_SLOTS[i], display);
        }

        WeaponTrade selected = findSelectedTrade();
        if (selected == null && !visibleTrades.isEmpty()) {
            selected = visibleTrades.get(0);
            selectedTradeId = selected.id();
        }

        if (selected != null) {
            boolean canAfford = plugin.getEconomyManager().has(viewer, selected.price());
            inventory.setItem(COST_SLOT, GuiUtils.named(Material.EMERALD,
                "<green>Uprising Coins",
                "<gold>Cost: <yellow>" + plugin.getEconomyManager().format(selected.price()),
                canAfford ? "<green>You can afford this trade" : "<red>You need more coins"));
            inventory.setItem(ARROW_SLOT, GuiUtils.named(Material.ARROW, "<yellow>Trade"));

            ItemStack result = selected.createItem();
            ItemMeta resultMeta = result.getItemMeta();
            if (resultMeta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(MiniMessage.miniMessage().deserialize("<gray>Receive this item"));
                lore.add(MiniMessage.miniMessage().deserialize("<gold>Cost: <yellow>" + plugin.getEconomyManager().format(selected.price())));
                lore.add(MiniMessage.miniMessage().deserialize(canAfford ? "<green>Click to complete trade" : "<red>Not enough coins"));
                resultMeta.lore(lore);
                result.setItemMeta(resultMeta);
            }
            inventory.setItem(RESULT_SLOT, result);
        } else {
            inventory.setItem(COST_SLOT, GuiUtils.named(Material.BARRIER, "<red>No trades available"));
            inventory.setItem(ARROW_SLOT, GuiUtils.named(Material.ARROW, "<gray>Choose a trade"));
            inventory.setItem(RESULT_SLOT, GuiUtils.named(Material.BARRIER, "<red>No item selected"));
        }

        inventory.setItem(45, page > 0
            ? GuiUtils.named(Material.ARROW, "<yellow>Previous Page")
            : GuiUtils.named(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>"));
        inventory.setItem(47, GuiUtils.named(Material.GOLD_INGOT, "<gold>Your Balance",
            "<yellow>" + plugin.getEconomyManager().format(plugin.getEconomyManager().getBalance(viewer))));
        inventory.setItem(49, GuiUtils.named(Material.BOOK, "<gold>WeaponShop",
            "<gray>Select an offer on the left", "<gray>Then click the result to trade"));
        inventory.setItem(50, GuiUtils.closeButton());
        inventory.setItem(53, end < allTradeCount()
            ? GuiUtils.named(Material.ARROW, "<yellow>Next Page")
            : GuiUtils.named(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>"));
    }

    private int allTradeCount() {
        return plugin.getWeaponShopManager().getTrades().size();
    }

    private WeaponTrade findSelectedTrade() {
        if (selectedTradeId == null) return null;
        return plugin.getWeaponShopManager().get(selectedTradeId);
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot == 50) {
            viewer.closeInventory();
            return;
        }
        if (slot == 45 && page > 0) {
            page--;
            selectedTradeId = null;
            populate();
            return;
        }
        if (slot == 53 && (page + 1) * PAGE_SIZE < allTradeCount()) {
            page++;
            selectedTradeId = null;
            populate();
            return;
        }

        for (int i = 0; i < TRADE_SLOTS.length && i < visibleTrades.size(); i++) {
            if (TRADE_SLOTS[i] == slot) {
                selectedTradeId = visibleTrades.get(i).id();
                populate();
                return;
            }
        }

        if (slot != RESULT_SLOT) return;
        WeaponTrade trade = findSelectedTrade();
        if (trade == null) return;

        ItemStack purchase = trade.createItem();
        if (!InventoryUtil.canFit(viewer.getInventory(), purchase)) {
            MessageUtil.send(viewer, "<red>Your inventory is full. Make room before trading.");
            populate();
            return;
        }
        if (!plugin.getEconomyManager().withdraw(viewer.getUniqueId(), trade.price(), com.uprisingmc.core.features.TxType.WEAPONSHOP_PURCHASE, "WeaponShop")) {
            MessageUtil.send(viewer, "<red>You do not have enough coins for that trade.");
            populate();
            return;
        }

        viewer.getInventory().addItem(purchase);
        if (plugin.getProgressManager() != null) plugin.getProgressManager().add(viewer.getUniqueId(), com.uprisingmc.core.features.Stat.SHOP_PURCHASES, 1);
        MessageUtil.send(viewer, "<green>Trade completed! <yellow>-" + plugin.getEconomyManager().format(trade.price()));
        populate();
    }

    public void open() {
        viewer.openInventory(inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
