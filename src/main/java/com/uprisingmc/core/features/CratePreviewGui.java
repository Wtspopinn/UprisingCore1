package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Read-only preview of a crate's prizes with rarity and drop chance. */
public final class CratePreviewGui extends FeatureGui {
    private final CrateManager.Crate crate;
    private final int page;
    private final List<Integer> slots = GuiUtils.getContentSlots(54);
    private boolean hasNext;

    public CratePreviewGui(UprisingCore plugin, Player viewer, CrateManager.Crate crate, int page) {
        super(plugin, viewer, 54, "<dark_red><bold>CRATE <gray>• " + crate.name);
        this.crate = crate;
        this.page = page;
        render();
    }

    private void render() {
        inventory.clear();
        GuiUtils.fillBorder(inventory);
        List<CrateManager.CrateReward> list = new ArrayList<>(crate.rewards);
        list.sort(Comparator.comparingDouble(CrateManager.CrateReward::weight)); // rarest first
        double total = Math.max(0.0001, crate.totalWeight());
        boolean showChances = plugin.getGameplayConfig().get("crates.yml").getBoolean("settings.show-chances", true);
        int per = slots.size(), start = page * per;
        for (int i = start; i < Math.min(list.size(), start + per); i++) {
            CrateManager.CrateReward r = list.get(i);
            ItemStack it = r.display().clone();
            ItemMeta meta = it.getItemMeta();
            List<net.kyori.adventure.text.Component> lore = new ArrayList<>();
            if (meta != null && meta.hasLore() && meta.lore() != null) lore.addAll(meta.lore());
            lore.add(Msg.item(""));
            lore.add(Msg.item("<gray>Rarity: " + plugin.getCrateManager().rarityName(r.rarity())));
            if (showChances) lore.add(Msg.item("<gray>Chance: <white>" + String.format("%.2f", r.weight() / total * 100) + "%"));
            for (String line : r.reward().describe()) lore.add(Msg.item(" " + line));
            if (meta != null) { meta.lore(lore); it.setItemMeta(meta); }
            inventory.setItem(slots.get(i - start), it);
        }
        hasNext = start + per < list.size();
        inventory.setItem(49, ItemParser.named(Material.TRIPWIRE_HOOK, "<yellow>" + crate.name, "<gray>Right-click the crate with a key", "<gray>to open it.", "", "<gray>Keys: <white>/shop <gray>→ Crate Keys"));
        inventory.setItem(48, GuiUtils.closeButton());
        if (page > 0) inventory.setItem(45, GuiUtils.prevPageButton(page));
        if (hasNext) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 48) viewer.closeInventory();
        else if (slot == 45 && page > 0) new CratePreviewGui(plugin, viewer, crate, page - 1).open();
        else if (slot == 53 && hasNext) new CratePreviewGui(plugin, viewer, crate, page + 1).open();
    }
}
