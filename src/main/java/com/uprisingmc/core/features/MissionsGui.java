package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** /missions GUI: three tabs (daily / weekly / season); click a completed mission to claim it. */
public final class MissionsGui extends FeatureGui {
    private static final int[] SLOTS = {19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private final String category;
    private final List<MissionManager.Mission> shown = new ArrayList<>();

    public MissionsGui(UprisingCore plugin, Player viewer, String category) {
        super(plugin, viewer, 54, "<dark_red><bold>MISSIONS <gray>• <gold>" + category.toUpperCase());
        this.category = category;
        render();
    }

    private void render() {
        inventory.clear();
        shown.clear();
        GuiUtils.fillBorder(inventory);
        PlayerFeatures f = plugin.getFeatureStore().get(viewer);
        inventory.setItem(2, tab(Material.CLOCK, "Daily Missions", MissionManager.DAILY));
        inventory.setItem(4, tab(Material.WRITABLE_BOOK, "Weekly Missions", MissionManager.WEEKLY));
        inventory.setItem(6, tab(Material.NETHER_STAR, "Season Missions", MissionManager.SEASON));
        List<MissionManager.Mission> list = plugin.getMissionManager().active(f, category);
        if (category.equals(MissionManager.SEASON) && !plugin.getPassManager().isSeasonActive())
            inventory.setItem(22, ItemParser.named(Material.BARRIER, "<red>No active season", "<gray>Season missions return with the next pass season."));
        else for (int i = 0; i < list.size() && i < SLOTS.length; i++) {
            MissionManager.Mission m = list.get(i);
            shown.add(m);
            inventory.setItem(SLOTS[i], missionItem(f, m));
        }
        inventory.setItem(49, GuiUtils.closeButton());
    }

    private ItemStack tab(Material mat, String name, String cat) {
        ItemStack it = ItemParser.named(mat, (cat.equals(category) ? "<gold><bold>" : "<yellow>") + name, "<gray>Click to view.");
        return cat.equals(category) ? ItemParser.glow(it) : it;
    }

    private ItemStack missionItem(PlayerFeatures f, MissionManager.Mission m) {
        MissionManager mm = plugin.getMissionManager();
        boolean done = mm.isComplete(f, m), claimed = mm.isClaimed(f, m);
        long prog = mm.progress(f, m);
        List<String> lore = new ArrayList<>();
        lore.add("<gray>" + m.description());
        lore.add("");
        lore.add("<gray>Progress: <white>" + Msg.num(prog) + "<gray>/<white>" + Msg.num(m.amount()) + " " + bar(prog, m.amount()));
        lore.add("");
        lore.add("<gray>Rewards:");
        for (String l : m.reward().describe()) lore.add(" " + l);
        lore.add("");
        lore.add(claimed ? "<dark_gray>Already claimed" : done ? "<green>Click to claim!" : "<red>Not completed");
        Material icon = claimed ? Material.GRAY_DYE : done ? Material.LIME_DYE : Material.PAPER;
        ItemStack it = ItemParser.named(icon, m.name(), lore);
        return done && !claimed ? ItemParser.glow(it) : it;
    }

    private String bar(long value, long max) {
        int filled = (int) Math.min(10, value * 10 / Math.max(1, max));
        return "<green>" + "|".repeat(filled) + "<dark_gray>" + "|".repeat(10 - filled);
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 49) { viewer.closeInventory(); return; }
        if (slot == 2) { new MissionsGui(plugin, viewer, MissionManager.DAILY).open(); return; }
        if (slot == 4) { new MissionsGui(plugin, viewer, MissionManager.WEEKLY).open(); return; }
        if (slot == 6) { new MissionsGui(plugin, viewer, MissionManager.SEASON).open(); return; }
        for (int i = 0; i < shown.size(); i++) {
            if (SLOTS[i] == slot) {
                plugin.getMissionManager().claim(viewer, category, shown.get(i).id());
                render();
                return;
            }
        }
    }
}
