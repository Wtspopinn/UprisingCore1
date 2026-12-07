package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Shared paged GUI for titles and kill effects: click to select/buy, right-click to preview. */
public abstract class CosmeticGui extends FeatureGui {
    private final CosmeticProvider provider;
    private final int page;
    private final List<Integer> slots = GuiUtils.getContentSlots(54);
    private final List<Cosmetic> shown = new ArrayList<>();
    private boolean hasNext;

    protected CosmeticGui(UprisingCore plugin, Player viewer, CosmeticProvider provider, int page) {
        super(plugin, viewer, 54, provider.guiTitle());
        this.provider = provider;
        this.page = page;
        render();
    }

    protected abstract CosmeticGui reopen(int page);

    private void render() {
        inventory.clear();
        shown.clear();
        GuiUtils.fillBorder(inventory);
        PlayerFeatures f = plugin.getFeatureStore().get(viewer);
        List<Cosmetic> all = provider.all();
        int per = slots.size(), start = page * per;
        for (int i = start; i < Math.min(all.size(), start + per); i++) {
            Cosmetic c = all.get(i);
            boolean usable = provider.canUse(viewer, c), selected = provider.isSelected(f, c);
            List<String> lore = new ArrayList<>();
            if (!c.description().isBlank()) lore.add("<gray>" + c.description());
            lore.add("");
            if (selected) lore.add("<green>Selected <gray>(click to deselect)");
            else if (usable) lore.add("<yellow>Click to select");
            else if (c.price() > 0) lore.add("<gold>Click to buy: " + Msg.num((long) c.price()) + " coins");
            else lore.add("<red>Locked" + (c.hint().isBlank() ? "" : " - " + c.hint()));
            lore.add("<dark_gray>Right-click: preview");
            ItemStack it = ItemParser.named(usable ? c.icon() : Material.GRAY_DYE, c.display(), lore);
            inventory.setItem(slots.get(i - start), selected ? ItemParser.glow(it) : it);
            shown.add(c);
        }
        hasNext = start + per < all.size();
        inventory.setItem(48, GuiUtils.closeButton());
        inventory.setItem(49, ItemParser.named(Material.BARRIER, "<red>Clear selection", "<gray>Remove your active choice."));
        if (page > 0) inventory.setItem(45, GuiUtils.prevPageButton(page));
        if (hasNext) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 48) { viewer.closeInventory(); return; }
        if (slot == 49) { provider.clear(viewer); reopen(page).open(); return; }
        if (slot == 45 && page > 0) { reopen(page - 1).open(); return; }
        if (slot == 53 && hasNext) { reopen(page + 1).open(); return; }
        int idx = slots.indexOf(slot);
        if (idx < 0 || idx >= shown.size()) return;
        Cosmetic c = shown.get(idx);
        if (event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT) { provider.preview(viewer, c); return; }
        PlayerFeatures f = plugin.getFeatureStore().get(viewer);
        if (provider.canUse(viewer, c)) {
            if (provider.isSelected(f, c)) provider.clear(viewer); else provider.select(viewer, c);
        } else if (c.price() > 0) {
            provider.buy(viewer, c);
        } else Msg.err(viewer, "That is locked." + (c.hint().isBlank() ? "" : " " + c.hint()));
        reopen(page).open();
    }
}
