package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * One player's view of a {@link TradeSession}. The same inventory is re-rendered for both phases (editing, then the
 * confirmation screen), so no inventory close/open happens between phases.
 *
 * Layout (54 slots): left 4x4 = your offer, right 4x4 = their offer, row 5 = coin buttons, bottom row = ready/confirm/cancel.
 */
public final class TradeGui extends FeatureGui {
    static final int[] MINE = {0, 1, 2, 3, 9, 10, 11, 12, 18, 19, 20, 21, 27, 28, 29, 30};
    static final int[] THEIRS = {5, 6, 7, 8, 14, 15, 16, 17, 23, 24, 25, 26, 32, 33, 34, 35};
    private static final int COIN_100 = 36, COIN_1K = 37, COIN_10K = 38, COIN_CLEAR = 39, COIN_MINE = 40, COIN_THEIRS = 42;
    private static final int READY = 47, CANCEL = 49, STATUS = 51;
    private static final int CONFIRM = 47, BACK = 51;

    private final TradeManager manager;
    private final TradeSession session;
    private final UUID me;

    public TradeGui(UprisingCore plugin, Player viewer, TradeManager manager, TradeSession session) {
        super(plugin, viewer, 54, "<dark_red><bold>TRADE <gray>• <white>" + Msg.esc(String.valueOf(Bukkit.getOfflinePlayer(session.other(viewer.getUniqueId())).getName())));
        this.manager = manager;
        this.session = session;
        this.me = viewer.getUniqueId();
        render();
    }

    void render() {
        UUID other = session.other(me);
        String otherName = String.valueOf(Bukkit.getOfflinePlayer(other).getName());
        boolean confirming = session.phase == TradeSession.Phase.CONFIRMING;
        inventory.clear();
        ItemStack pane = ItemParser.named(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 54; i++) inventory.setItem(i, pane);
        inventory.setItem(4, ItemParser.named(Material.RED_STAINED_GLASS_PANE, "<red>◀ You  |  " + Msg.esc(otherName) + " ▶"));
        for (int r = 1; r < 4; r++) inventory.setItem(r * 9 + 4, ItemParser.named(Material.RED_STAINED_GLASS_PANE, " "));

        ItemStack[] mine = session.offerOf(me), theirs = session.offerOf(other);
        for (int i = 0; i < TradeSession.OFFER_SLOTS; i++) {
            inventory.setItem(MINE[i], mine[i] == null ? null : mine[i].clone());
            inventory.setItem(THEIRS[i], theirs[i] == null ? null : theirs[i].clone());
        }
        for (int i = 0; i < TradeSession.OFFER_SLOTS; i++) {
            if (mine[i] == null) inventory.setItem(MINE[i], ItemParser.named(Material.GRAY_STAINED_GLASS_PANE, "<gray>Empty", confirming ? "<dark_gray>-" : "<gray>Click an item in your inventory", "<gray>to offer it."));
            if (theirs[i] == null) inventory.setItem(THEIRS[i], ItemParser.named(Material.GRAY_STAINED_GLASS_PANE, "<dark_gray>Empty"));
        }

        if (!confirming) {
            inventory.setItem(COIN_100, ItemParser.named(Material.GOLD_NUGGET, "<gold>+100 coins", "<gray>Left-click: add", "<gray>Right-click: remove"));
            inventory.setItem(COIN_1K, ItemParser.named(Material.GOLD_INGOT, "<gold>+1,000 coins", "<gray>Left-click: add", "<gray>Right-click: remove"));
            inventory.setItem(COIN_10K, ItemParser.named(Material.GOLD_BLOCK, "<gold>+10,000 coins", "<gray>Left-click: add", "<gray>Right-click: remove"));
            inventory.setItem(COIN_CLEAR, ItemParser.named(Material.BARRIER, "<red>Clear coins"));
        }
        inventory.setItem(COIN_MINE, ItemParser.named(Material.EMERALD, "<green>You offer: <gold>" + Msg.num((long) session.coinsOf(me)) + " coins"));
        inventory.setItem(COIN_THEIRS, ItemParser.named(Material.EMERALD, "<yellow>" + Msg.esc(otherName) + " offers: <gold>" + Msg.num((long) session.coinsOf(other)) + " coins"));

        boolean iReady = session.ready.contains(me), theyReady = session.ready.contains(other);
        if (!confirming) {
            inventory.setItem(READY, iReady
                ? ItemParser.glow(ItemParser.named(Material.LIME_CONCRETE, "<green>You are READY", "<gray>Click to un-ready."))
                : ItemParser.named(Material.YELLOW_CONCRETE, "<yellow>Click when you are ready", "<gray>Both players must be ready."));
            inventory.setItem(STATUS, ItemParser.named(theyReady ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                theyReady ? "<green>" + Msg.esc(otherName) + " is ready" : "<red>" + Msg.esc(otherName) + " is not ready"));
        } else {
            boolean iConf = session.confirmed.contains(me), theyConf = session.confirmed.contains(other);
            inventory.setItem(CONFIRM, iConf
                ? ItemParser.glow(ItemParser.named(Material.LIME_CONCRETE, "<green>You confirmed", "<gray>Waiting for " + Msg.esc(otherName) + "..."))
                : ItemParser.named(Material.LIME_CONCRETE, "<green><bold>CONFIRM TRADE", "<gray>Check both sides carefully!", "<gray>This cannot be undone."));
            inventory.setItem(STATUS, ItemParser.named(theyConf ? Material.LIME_CONCRETE : Material.RED_CONCRETE,
                theyConf ? "<green>" + Msg.esc(otherName) + " confirmed" : "<red>" + Msg.esc(otherName) + " has not confirmed"));
            inventory.setItem(BACK, ItemParser.named(Material.ARROW, "<yellow>Back to editing", "<gray>Resets both confirmations."));
        }
        inventory.setItem(CANCEL, ItemParser.named(Material.RED_WOOL, "<red>Cancel trade", "<gray>Everything is returned."));
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        if (session.phase == TradeSession.Phase.DONE) return;
        int slot = event.getSlot();
        if (slot == CANCEL) { manager.cancel(session, viewer.getName() + " cancelled the trade."); return; }
        if (session.phase == TradeSession.Phase.CONFIRMING) {
            if (slot == CONFIRM) manager.confirm(session, viewer);
            else if (slot == BACK) manager.backToEditing(session, viewer);
            return;
        }
        // ---- editing ----
        for (int i = 0; i < MINE.length; i++) {
            if (MINE[i] == slot) { manager.removeOffer(session, viewer, i); return; }
        }
        switch (slot) {
            case COIN_100 -> manager.changeCoins(session, viewer, 100, event.isRightClick());
            case COIN_1K -> manager.changeCoins(session, viewer, 1000, event.isRightClick());
            case COIN_10K -> manager.changeCoins(session, viewer, 10000, event.isRightClick());
            case COIN_CLEAR -> manager.clearCoins(session, viewer);
            case READY -> manager.toggleReady(session, viewer);
            default -> { }
        }
    }

    @Override
    public void handleBottomClick(InventoryClickEvent event) {
        if (session.phase != TradeSession.Phase.EDITING) return;
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) return;
        manager.addOffer(session, viewer, event.getSlot());
    }

    @Override
    public void onClose(InventoryCloseEvent event) {
        manager.onGuiClosed(session, viewer);
    }
}
