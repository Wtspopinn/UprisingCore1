package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * /pass GUI. Nine tiers per page: free-track rewards (row 2), tier markers (row 3), premium-track rewards (row 4).
 * Clicking a reward claims it (all checks are re-validated server side in {@link PassManager#claim}).
 */
public final class PassGui extends FeatureGui {
    private static final int PER_PAGE = 9;
    private final int page;

    public PassGui(UprisingCore plugin, Player viewer, int page) {
        super(plugin, viewer, 54, "<dark_red><bold>SEASON PASS <gray>• <gold>Page " + (page + 1));
        this.page = page;
        render();
    }

    private void render() {
        PassManager pass = plugin.getPassManager();
        PlayerFeatures f = plugin.getFeatureStore().get(viewer);
        pass.ensureSeason(f);
        int tier = pass.tierForXp(f.passXp);
        boolean premium = pass.isPremium(viewer);
        inventory.clear();
        GuiUtils.fill(inventory, Material.BLACK_STAINED_GLASS_PANE);

        for (int i = 0; i < PER_PAGE; i++) {
            int t = page * PER_PAGE + i + 1;
            if (t > pass.maxTier()) break;
            int col = i;
            // Layout: row 1 = free track (slots 9-17), row 2 = tier markers (18-26), row 3 = premium track (27-35)
            inventory.setItem(9 + col, rewardItem(pass, f, t, tier, false, premium));
            inventory.setItem(18 + col, marker(pass, t, tier));
            inventory.setItem(27 + col, rewardItem(pass, f, t, tier, true, premium));
        }
        inventory.setItem(1, ItemParser.named(Material.LIME_STAINED_GLASS_PANE, "<green>Free Track <gray>(row 1)", "<gray>Rewards for everyone."));
        inventory.setItem(2, ItemParser.named(Material.PURPLE_STAINED_GLASS_PANE, "<light_purple>Premium Track <gray>(row 3)",
            premium ? "<green>You own the premium pass." : "<red>Requires the premium pass."));

        long into = f.passXp - (tier == 0 ? 0 : pass.xpForTier(tier));
        long need = tier >= pass.maxTier() ? 0 : pass.xpForTier(tier + 1) - (tier == 0 ? 0 : pass.xpForTier(tier));
        List<String> info = new ArrayList<>();
        info.add("<gray>Season: <white>" + pass.seasonName());
        info.add("<gray>Tier: <white>" + tier + "<gray>/<white>" + pass.maxTier());
        info.add(tier >= pass.maxTier() ? "<green>Max tier reached!" : "<gray>XP: <white>" + Msg.num(into) + "<gray>/<white>" + Msg.num(need));
        info.add("<gray>Total XP: <white>" + Msg.num(f.passXp));
        if (!pass.isSeasonActive()) info.add("<red>This season is not active - no XP is earned.");
        info.add("");
        info.add("<light_purple>Ender Chest unlocks at tier " + pass.enderChestTier());
        inventory.setItem(49, ItemParser.named(Material.NETHER_STAR, "<gold><bold>Season Pass", info));
        inventory.setItem(48, ItemParser.named(Material.WRITABLE_BOOK, "<yellow>Season Missions", "<gray>Complete missions for pass XP."));
        inventory.setItem(50, GuiUtils.closeButton());
        if (page > 0) inventory.setItem(45, GuiUtils.prevPageButton(page));
        if ((page + 1) * PER_PAGE < pass.maxTier()) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));
    }

    private ItemStack marker(PassManager pass, int t, int tier) {
        boolean reached = tier >= t;
        boolean ender = t == pass.enderChestTier();
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Requires <white>" + Msg.num(pass.xpForTier(t)) + " <gray>total XP");
        if (ender) { lore.add(""); lore.add("<light_purple>Unlocks Ender Chest access!"); }
        ItemStack it = ItemParser.named(ender ? Material.ENDER_CHEST : reached ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE,
            (reached ? "<green>" : "<red>") + "Tier " + t, lore);
        return reached ? ItemParser.glow(it) : it;
    }

    private ItemStack rewardItem(PassManager pass, PlayerFeatures f, int t, int tier, boolean premiumTrack, boolean ownsPremium) {
        Reward r = premiumTrack ? pass.premiumReward(t) : pass.freeReward(t);
        if (r.isEmpty()) return GuiUtils.glassPane(Material.GRAY_STAINED_GLASS_PANE, " ");
        boolean claimed = (premiumTrack ? f.passClaimedPremium : f.passClaimedFree).contains(t);
        boolean reached = tier >= t;
        List<String> lore = new ArrayList<>();
        lore.addAll(r.describe());
        lore.add("");
        if (claimed) lore.add("<dark_gray>Claimed");
        else if (!reached) lore.add("<red>Reach tier " + t + " to unlock");
        else if (premiumTrack && !ownsPremium) lore.add("<red>Premium pass required");
        else lore.add("<green>Click to claim!");
        ItemStack it = ItemParser.named(claimed ? Material.GRAY_DYE : r.iconMaterial(),
            (premiumTrack ? "<light_purple>" : "<green>") + "Tier " + t + (premiumTrack ? " Premium" : " Free"), lore);
        return (!claimed && reached && (!premiumTrack || ownsPremium)) ? ItemParser.glow(it) : it;
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 50) { viewer.closeInventory(); return; }
        if (slot == 48) { new MissionsGui(plugin, viewer, MissionManager.SEASON).open(); return; }
        if (slot == 45 && page > 0) { new PassGui(plugin, viewer, page - 1).open(); return; }
        if (slot == 53 && (page + 1) * PER_PAGE < plugin.getPassManager().maxTier()) { new PassGui(plugin, viewer, page + 1).open(); return; }
        boolean free = slot >= 9 && slot < 18, prem = slot >= 27 && slot < 36;
        if (!free && !prem) return;
        int tier = page * PER_PAGE + (slot % 9) + 1;
        plugin.getPassManager().claim(viewer, tier, prem);
        render();
    }
}
