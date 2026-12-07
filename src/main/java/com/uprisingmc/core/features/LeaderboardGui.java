package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;
import java.util.Map;

/** Leaderboard viewer: category buttons on the top row, top 10 below. */
public final class LeaderboardGui extends FeatureGui {
    private static final Material[] ICONS = {Material.GOLD_INGOT, Material.DIAMOND_SWORD, Material.BLAZE_POWDER, Material.CLOCK,
        Material.NETHER_STAR, Material.SKELETON_SKULL, Material.WHITE_BANNER};
    private static final int[] RANK_SLOTS = {19, 20, 21, 22, 23, 28, 29, 30, 31, 32};
    private final String category;

    public LeaderboardGui(UprisingCore plugin, Player viewer, String category) {
        super(plugin, viewer, 45, "<dark_red><bold>LEADERBOARD <gray>• <gold>" + LeaderboardManager.label(category));
        this.category = category;
        render();
    }

    private void render() {
        GuiUtils.fill(inventory, Material.BLACK_STAINED_GLASS_PANE);
        List<String> cats = LeaderboardManager.CATEGORIES;
        for (int i = 0; i < cats.size(); i++) {
            boolean sel = cats.get(i).equals(category);
            var it = ItemParser.named(ICONS[i], (sel ? "<gold><bold>" : "<yellow>") + LeaderboardManager.label(cats.get(i)), "<gray>Click to view.");
            inventory.setItem(9 + i, sel ? ItemParser.glow(it) : it);
        }
        List<Map.Entry<String, Double>> top = plugin.getLeaderboardManager().get(category);
        for (int i = 0; i < RANK_SLOTS.length; i++) {
            if (i < top.size()) {
                Map.Entry<String, Double> e = top.get(i);
                String color = i == 0 ? "<gold>" : i == 1 ? "<white>" : i == 2 ? "<#cd7f32>" : "<gray>";
                inventory.setItem(RANK_SLOTS[i], ItemParser.named(i < 3 ? Material.GOLD_BLOCK : Material.PAPER, color + "#" + (i + 1) + " " + Msg.esc(e.getKey()),
                    "<gray>" + LeaderboardManager.format(category, e.getValue())));
            } else inventory.setItem(RANK_SLOTS[i], ItemParser.named(Material.GRAY_DYE, "<dark_gray>#" + (i + 1) + " ---"));
        }
        long age = plugin.getLeaderboardManager().lastUpdated();
        inventory.setItem(40, ItemParser.named(Material.BARRIER, "<red>Close", age == 0 ? "<gray>Data is still loading..." : "<gray>Updated " + Msg.duration(System.currentTimeMillis() - age) + " ago"));
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 40) { viewer.closeInventory(); return; }
        int idx = slot - 9;
        if (idx >= 0 && idx < LeaderboardManager.CATEGORIES.size()) new LeaderboardGui(plugin, viewer, LeaderboardManager.CATEGORIES.get(idx)).open();
    }
}
