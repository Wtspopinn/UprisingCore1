package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.TimeUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.UUID;

/** Player profile: combat stats, economy, clan, title, pass tier, achievements. Own profile has shortcut buttons. */
public final class ProfileGui extends FeatureGui {
    private final UUID target;
    private final boolean self;

    public ProfileGui(UprisingCore plugin, Player viewer, UUID target) {
        super(plugin, viewer, 45, "<dark_red><bold>PROFILE <gray>• <white>" + Msg.esc(String.valueOf(Bukkit.getOfflinePlayer(target).getName())));
        this.target = target;
        this.self = target.equals(viewer.getUniqueId());
        render();
    }

    private void render() {
        GuiUtils.fillBorder(inventory);
        String name = Bukkit.getOfflinePlayer(target).getName();
        PlayerData pd = plugin.getPlayerDataManager().getOrLoadOffline(target, name == null ? "Unknown" : name);
        PlayerFeatures f = plugin.getFeatureStore().get(target);
        ClanManager.Clan clan = plugin.getClanManager().clanOf(target);
        String title = plugin.getTitleManager().displayOf(f);
        boolean online = Bukkit.getPlayer(target) != null;

        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta sm = (SkullMeta) head.getItemMeta();
        sm.setOwningPlayer(Bukkit.getOfflinePlayer(target));
        sm.displayName(Msg.item("<gold><bold>" + Msg.esc(name == null ? "Unknown" : name)));
        sm.lore(java.util.List.of(
            Msg.item(online ? "<green>Online" : "<gray>Offline"),
            Msg.item("<gray>Title: " + (title.isEmpty() ? "<dark_gray>none" : title)),
            Msg.item("<gray>Clan: " + (clan == null ? "<dark_gray>none" : "<white>[" + Msg.esc(clan.tag) + "] " + Msg.esc(clan.name))),
            Msg.item("<gray>First joined: <white>" + new java.text.SimpleDateFormat("yyyy-MM-dd").format(new java.util.Date(pd.getFirstJoin())))));
        head.setItemMeta(sm);
        inventory.setItem(13, head);

        inventory.setItem(20, ItemParser.named(Material.DIAMOND_SWORD, "<red>Combat",
            "<gray>Kills: <white>" + pd.getKills(), "<gray>Deaths: <white>" + pd.getDeaths(), "<gray>K/D: <white>" + String.format("%.2f", pd.getKDR()),
            "<gray>Best streak: <white>" + pd.getHighestKillstreak()));
        inventory.setItem(22, ItemParser.named(Material.GOLD_INGOT, "<gold>Economy",
            "<gray>Coins: <white>" + Msg.num((long) pd.getCoins()), "<gray>Bounty on head: <white>" + Msg.num((long) plugin.getBountyManager().get(target)),
            "<gray>Playtime: <white>" + TimeUtil.formatDuration(pd.getPlaytimeMillis())));
        plugin.getPassManager().ensureSeason(f);
        inventory.setItem(24, ItemParser.named(Material.NETHER_STAR, "<aqua>Season Pass",
            "<gray>Tier: <white>" + plugin.getPassManager().tierForXp(f.passXp) + "<gray>/<white>" + plugin.getPassManager().maxTier(),
            "<gray>XP: <white>" + Msg.num(f.passXp), "<gray>Best tier ever: <white>" + f.passMaxTierEver));
        inventory.setItem(31, ItemParser.named(Material.BOOK, "<yellow>Achievements",
            "<gray>Unlocked: <white>" + f.achievements.size() + "<gray>/<white>" + plugin.getAchievementManager().all().size(),
            "<gray>Daily streak: <white>" + f.dailyStreak, "<gray>Crates opened: <white>" + f.stat(Stat.CRATES_OPENED)));

        if (self) {
            inventory.setItem(37, ItemParser.named(Material.WRITABLE_BOOK, "<yellow>Achievements", "<gray>Click to open."));
            inventory.setItem(38, ItemParser.named(Material.NAME_TAG, "<yellow>Titles", "<gray>Click to open."));
            inventory.setItem(39, ItemParser.named(Material.FIREWORK_ROCKET, "<yellow>Kill Effects", "<gray>Click to open."));
            inventory.setItem(41, ItemParser.named(Material.PAPER, "<yellow>Transactions", "<gray>Click to open."));
            inventory.setItem(42, ItemParser.named(Material.CLOCK, "<yellow>Missions", "<gray>Click to open."));
            inventory.setItem(43, ItemParser.named(Material.NETHER_STAR, "<yellow>Season Pass", "<gray>Click to open."));
        }
        inventory.setItem(40, GuiUtils.closeButton());
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 40) { viewer.closeInventory(); return; }
        if (!self) return;
        switch (slot) {
            case 37 -> new AchievementsGui(plugin, viewer, 0).open();
            case 38 -> new TitlesGui(plugin, viewer, 0).open();
            case 39 -> new KillEffectsGui(plugin, viewer, 0).open();
            case 41 -> new TransactionsGui(plugin, viewer, viewer.getUniqueId(), 0).open();
            case 42 -> new MissionsGui(plugin, viewer, MissionManager.DAILY).open();
            case 43 -> new PassGui(plugin, viewer, 0).open();
            default -> { }
        }
    }
}
