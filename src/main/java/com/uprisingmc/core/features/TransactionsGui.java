package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Paged coin transaction history (newest first). */
public final class TransactionsGui extends FeatureGui {
    private final UUID owner;
    private final int page;
    private final List<Integer> slots = GuiUtils.getContentSlots(54);
    private boolean hasNext;

    public TransactionsGui(UprisingCore plugin, Player viewer, UUID owner, int page) {
        super(plugin, viewer, 54, "<dark_red><bold>TRANSACTIONS <gray>• <white>" + Msg.esc(String.valueOf(Bukkit.getOfflinePlayer(owner).getName())));
        this.owner = owner;
        this.page = page;
        render();
    }

    private void render() {
        GuiUtils.fillBorder(inventory);
        List<LedgerManager.Tx> all = plugin.getLedgerManager().history(owner);
        int per = slots.size(), start = page * per;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        for (int i = start; i < Math.min(all.size(), start + per); i++) {
            LedgerManager.Tx t = all.get(i);
            boolean in = t.amount() > 0;
            List<String> lore = new ArrayList<>();
            lore.add("<gray>" + fmt.format(new Date(t.time())));
            if (!t.detail().isBlank()) lore.add("<gray>" + Msg.esc(t.detail()));
            if (t.balance() >= 0) lore.add("<gray>Balance after: <white>" + Msg.num((long) t.balance()));
            inventory.setItem(slots.get(i - start), ItemParser.named(in ? Material.LIME_DYE : Material.RED_DYE,
                (in ? "<green>+" : "<red>") + Msg.num((long) t.amount()) + " <gray>" + LedgerManager.typeLabel(t.type()), lore));
        }
        hasNext = start + per < all.size();
        inventory.setItem(49, ItemParser.named(Material.GOLD_INGOT, "<gold>Balance: <white>" + Msg.num((long) plugin.getEconomyManager().getBalance(owner)),
            "<gray>Entries: <white>" + all.size(), "<gray>Page: <white>" + (page + 1)));
        inventory.setItem(48, GuiUtils.closeButton());
        if (page > 0) inventory.setItem(45, GuiUtils.prevPageButton(page));
        if (hasNext) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 48) viewer.closeInventory();
        else if (slot == 45 && page > 0) new TransactionsGui(plugin, viewer, owner, page - 1).open();
        else if (slot == 53 && hasNext) new TransactionsGui(plugin, viewer, owner, page + 1).open();
    }
}
