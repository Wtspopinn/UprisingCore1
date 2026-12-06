package com.uprisingmc.core.weaponshop;

import com.uprisingmc.core.UprisingCore;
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

/** Villager-trade-inspired purchase menu using Uprising coins. */
public final class WeaponShopGUI implements InventoryHolder {
    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;
    private final List<String> order = new ArrayList<>();
    private int page = 0;
    private static final int PAGE_SIZE = 28;
    private static final int[] SLOTS = {10,11,12,13,14,15,16,19,20,21,22,23,24,25,28,29,30,31,32,33,34,37,38,39,40,41,42,43};
    public WeaponShopGUI(UprisingCore plugin, Player viewer) {
        this.plugin = plugin; this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 54, MiniMessage.miniMessage().deserialize("<dark_green>WeaponShop <gray>• <gold>Coin Trades"));
        populate();
    }
    private void populate() {
        inventory.clear(); order.clear();
        List<WeaponTrade> allTrades = new ArrayList<>(plugin.getWeaponShopManager().getTrades());
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, allTrades.size());
        int i = 0;
        for (int index = start; index < end; index++) {
            WeaponTrade trade = allTrades.get(index);
            order.add(trade.id());
            ItemStack display = trade.createItem();
            ItemMeta meta = display.getItemMeta();
            if (meta != null) {
                List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
                lore.add(MiniMessage.miniMessage().deserialize("<gray>Trade offer"));
                lore.add(MiniMessage.miniMessage().deserialize("<gold>Cost: <yellow>" + plugin.getEconomyManager().format(trade.price())));
                lore.add(MiniMessage.miniMessage().deserialize(plugin.getEconomyManager().has(viewer, trade.price()) ? "<green>Click to trade" : "<red>Not enough coins"));
                meta.lore(lore); display.setItemMeta(meta);
            }
            inventory.setItem(SLOTS[i++], display);
        }
        inventory.setItem(49, GuiUtils.named(Material.GOLD_INGOT, "<gold>Your Coins", "<yellow>" + plugin.getEconomyManager().format(plugin.getEconomyManager().getBalance(viewer))));
        if (page > 0) inventory.setItem(45, GuiUtils.named(Material.ARROW, "<yellow>Previous Page"));
        inventory.setItem(48, GuiUtils.named(Material.BOOK, "<gold>WeaponShop Trades", "<gray>Page " + (page + 1), "<gray>Admins: /weaponshop add|edit|remove"));
        inventory.setItem(50, GuiUtils.closeButton());
        if (end < allTrades.size()) inventory.setItem(53, GuiUtils.named(Material.ARROW, "<yellow>Next Page"));
    }
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 50) { viewer.closeInventory(); return; }
        if (slot == 45 && page > 0) { page--; populate(); return; }
        if (slot == 53) {
            int maxPage = Math.max(0, (plugin.getWeaponShopManager().getTrades().size() - 1) / PAGE_SIZE);
            if (page < maxPage) { page++; populate(); }
            return;
        }
        for (int i = 0; i < SLOTS.length && i < order.size(); i++) {
            if (SLOTS[i] != slot) continue;
            WeaponTrade trade = plugin.getWeaponShopManager().get(order.get(i));
            if (trade == null) { populate(); return; }
            ItemStack purchase = trade.createItem();
            if (!InventoryUtil.canFit(viewer.getInventory(), purchase)) {
                MessageUtil.send(viewer, "<red>Your inventory is full. Make room before trading."); populate(); return;
            }
            if (!plugin.getEconomyManager().withdraw(viewer.getUniqueId(), trade.price())) {
                MessageUtil.send(viewer, "<red>You do not have enough coins for that trade."); populate(); return;
            }
            viewer.getInventory().addItem(purchase);
            MessageUtil.send(viewer, "<green>Trade completed! <yellow>-" + plugin.getEconomyManager().format(trade.price()));
            populate(); return;
        }
    }
    public void open() { viewer.openInventory(inventory); }
    @Override public @NotNull Inventory getInventory() { return inventory; }
}
