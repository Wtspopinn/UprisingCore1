package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** /daily calendar GUI: shows every streak day's reward; click the highlighted day to claim. */
public final class DailyGui extends FeatureGui {
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    private int todaySlot = -1;

    public DailyGui(UprisingCore plugin, Player viewer) {
        super(plugin, viewer, 45, "<dark_red><bold>DAILY REWARDS");
        render();
    }

    private void render() {
        inventory.clear();
        GuiUtils.fillBorder(inventory);
        DailyManager dm = plugin.getDailyManager();
        PlayerFeatures f = plugin.getFeatureStore().get(viewer);
        int cycle = Math.min(dm.cycleLength(), SLOTS.length);
        boolean can = dm.canClaim(f);
        int next = dm.nextDay(f);
        boolean continues = f.dailyLastClaim > 0 && System.currentTimeMillis() - f.dailyLastClaim <= dm.breakMillis();
        int currentDay = f.dailyLastClaim == 0 ? 0 : ((f.dailyStreak - 1) % dm.cycleLength()) + 1;
        for (int day = 1; day <= cycle; day++) {
            Reward r = dm.rewardForDay(day);
            boolean claimedThisCycle = continues && !can ? day <= currentDay : (continues && day < next);
            List<String> lore = new ArrayList<>(r.describe());
            lore.add("");
            ItemStack it;
            if (day == next && can) {
                lore.add("<green>Click to claim!");
                it = ItemParser.glow(ItemParser.named(r.iconMaterial(), "<green><bold>Day " + day + " <gray>(today)", lore));
                todaySlot = SLOTS[day - 1];
            } else if (claimedThisCycle) {
                lore.add("<dark_gray>Claimed");
                it = ItemParser.named(Material.GRAY_DYE, "<gray>Day " + day, lore);
            } else {
                lore.add(day == next ? "<yellow>Available in " + Msg.duration(dm.remainingMillis(f)) : "<gray>Upcoming");
                it = ItemParser.named(r.iconMaterial(), "<yellow>Day " + day, lore);
            }
            inventory.setItem(SLOTS[day - 1], it);
        }
        inventory.setItem(40, ItemParser.named(Material.CLOCK, "<gold>Streak: " + (continues || f.dailyStreak > 0 && !can ? f.dailyStreak : 0),
            "<gray>Claim every " + (dm.cooldownMillis() / 3_600_000L) + "h to keep your streak.",
            "<gray>Miss " + (dm.breakMillis() / 3_600_000L) + "h and it resets.", "", can ? "<green>Reward ready!" : "<yellow>Next in " + Msg.duration(dm.remainingMillis(f))));
        inventory.setItem(36, GuiUtils.closeButton());
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 36) { viewer.closeInventory(); return; }
        if (slot == todaySlot) {
            plugin.getDailyManager().claim(viewer);
            todaySlot = -1;
            render();
        }
    }
}
