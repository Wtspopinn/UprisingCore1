package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.UUID;

/**
 * Applies a {@link Reward} to a player. Coin rewards use {@code depositRaw} (the double-coins event multiplier does not
 * apply to fixed rewards). Item rewards that do not fit are persisted in the pending-item queue, never dropped.
 */
public final class RewardService {
    private final UprisingCore plugin;

    public RewardService(UprisingCore plugin) { this.plugin = plugin; }

    public void grant(UUID uuid, Reward r, TxType type, String source) {
        if (r == null || r.isEmpty()) return;
        Player online = Bukkit.getPlayer(uuid);
        PlayerFeatures f = plugin.getFeatureStore().get(uuid);

        if (r.coins > 0) plugin.getEconomyManager().depositRaw(uuid, r.coins, type, source);
        if (r.passXp > 0) plugin.getPassManager().addXp(uuid, r.passXp, source);
        if (r.keyCrate != null) {
            ItemStack key = plugin.getCrateManager().createKey(r.keyCrate, r.keyAmount);
            if (key != null) deliver(uuid, online, key);
        }
        for (ItemStack item : r.items) deliver(uuid, online, item.clone());
        if (r.title != null) { f.ownedTitles.add(r.title); }
        if (r.killEffect != null) { f.ownedEffects.add(r.killEffect); }
        if (r.vaultSlots > 0) { f.bonusVaults += r.vaultSlots; }
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(uuid);

        for (String cmd : r.commands) {
            String name = online != null ? online.getName() : f.getName();
            String line = cmd.replace("{player}", name).replace("{uuid}", uuid.toString());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), line);
        }
    }

    private void deliver(UUID uuid, Player online, ItemStack item) {
        if (online != null) plugin.getFeatureStore().giveOrQueue(online, item);
        else plugin.getFeatureStore().queue(uuid, item);
    }
}
