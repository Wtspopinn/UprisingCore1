package com.uprisingmc.core.economy;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.player.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.UUID;

/**
 * Internal economy API. Use this class throughout UprisingCore for all
 * coin transactions. It respects the active coin multiplier (e.g. double-coins event).
 */
public class EconomyManager {

    private final UprisingCore plugin;
    private final PlayerDataManager pdm;

    /** Current global coin multiplier. Set to 2.0 during double-coins events. */
    private double coinMultiplier = 1.0;

    public EconomyManager(UprisingCore plugin, PlayerDataManager pdm) {
        this.plugin = plugin;
        this.pdm = pdm;
    }

    // ==================== Balance Checks ====================

    public double getBalance(UUID uuid) {
        PlayerData data = pdm.getPlayerData(uuid);
        if (data != null) return data.getCoins();
        // Try offline
        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        PlayerData offline = pdm.getOrLoadOffline(op);
        return offline != null ? offline.getCoins() : 0;
    }

    public double getBalance(Player player) {
        return getBalance(player.getUniqueId());
    }

    public boolean has(UUID uuid, double amount) {
        return getBalance(uuid) >= amount;
    }

    public boolean has(Player player, double amount) {
        return has(player.getUniqueId(), amount);
    }

    // ==================== Coin Transactions ====================

    /** Transaction history sink (set by the gameplay systems; may be null before they start). */
    private com.uprisingmc.core.features.LedgerManager ledger;

    public void setLedger(com.uprisingmc.core.features.LedgerManager ledger) { this.ledger = ledger; }

    private void log(UUID uuid, com.uprisingmc.core.features.TxType type, double signed, PlayerData data, String detail) {
        if (ledger != null && data != null) ledger.record(uuid, type, signed, data.getCoins(), detail);
    }

    /**
     * Deposit coins, applying the active multiplier.
     * Use this for kill rewards, event rewards, etc.
     */
    public void deposit(UUID uuid, double amount) {
        deposit(uuid, amount, com.uprisingmc.core.features.TxType.OTHER_IN, "");
    }

    /** Deposit with the active multiplier and record the reason in the transaction history. */
    public void deposit(UUID uuid, double amount, com.uprisingmc.core.features.TxType type, String detail) {
        double actual = Math.floor(amount * coinMultiplier);
        if (actual <= 0) return;
        PlayerData data = pdm.getPlayerData(uuid);
        if (data == null) {
            data = pdm.getOrLoadOffline(Bukkit.getOfflinePlayer(uuid));
        }
        if (data != null) {
            data.addCoins(actual);
            pdm.markDirty(uuid);
            log(uuid, type, actual, data, detail);
        }
    }

    /**
     * Deposit coins WITHOUT applying the multiplier.
     * Use for admin commands and fixed rewards.
     */
    public void depositRaw(UUID uuid, double amount) {
        depositRaw(uuid, amount, com.uprisingmc.core.features.TxType.OTHER_IN, "");
    }

    /** Deposit without multiplier and record the reason in the transaction history. */
    public void depositRaw(UUID uuid, double amount, com.uprisingmc.core.features.TxType type, String detail) {
        if (amount <= 0) return;
        PlayerData data = pdm.getPlayerData(uuid);
        if (data == null) data = pdm.getOrLoadOffline(Bukkit.getOfflinePlayer(uuid));
        if (data != null) {
            data.addCoins(amount);
            pdm.markDirty(uuid);
            log(uuid, type, amount, data, detail);
        }
    }

    /**
     * Withdraw coins. Returns false if insufficient funds.
     */
    public boolean withdraw(UUID uuid, double amount) {
        return withdraw(uuid, amount, com.uprisingmc.core.features.TxType.OTHER_OUT, "");
    }

    /** Withdraw and record the reason in the transaction history. Returns false if insufficient funds. */
    public boolean withdraw(UUID uuid, double amount, com.uprisingmc.core.features.TxType type, String detail) {
        if (amount <= 0) return true;
        PlayerData data = pdm.getPlayerData(uuid);
        if (data == null) data = pdm.getOrLoadOffline(Bukkit.getOfflinePlayer(uuid));
        if (data == null) return false;
        if (!data.hasCoins(amount)) return false;
        data.removeCoins(amount);
        pdm.markDirty(uuid);
        log(uuid, type, -amount, data, detail);
        return true;
    }

    public boolean withdraw(Player player, double amount) {
        return withdraw(player.getUniqueId(), amount);
    }

    /**
     * Set a player's exact balance (admin override).
     */
    public void set(UUID uuid, double amount) {
        PlayerData data = pdm.getPlayerData(uuid);
        if (data == null) data = pdm.getOrLoadOffline(Bukkit.getOfflinePlayer(uuid));
        if (data != null) {
            double before = data.getCoins();
            data.setCoins(Math.max(0, amount));
            pdm.markDirty(uuid);
            log(uuid, com.uprisingmc.core.features.TxType.ADMIN_SET, data.getCoins() - before, data, "Balance set by admin");
        }
    }

    // ==================== Multiplier ====================

    public double getCoinMultiplier() { return coinMultiplier; }

    public void setCoinMultiplier(double multiplier) {
        this.coinMultiplier = Math.max(1.0, multiplier);
        plugin.getLogger().info("[Economy] Coin multiplier set to " + multiplier + "x");
    }

    public void resetCoinMultiplier() {
        this.coinMultiplier = 1.0;
    }

    public boolean isDoubleCoins() { return coinMultiplier > 1.0; }

    // ==================== Formatting ====================

    public String format(double amount) {
        return String.format("%.0f %s", amount,
            amount == 1 ? plugin.getConfigManager().getEconomy()
                .getString("currency.singular", "Coin")
                        : plugin.getConfigManager().getEconomy()
                .getString("currency.plural", "Coins"));
    }
}
