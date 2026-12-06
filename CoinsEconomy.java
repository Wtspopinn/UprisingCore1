package com.uprisingmc.core.economy;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;

import java.util.List;

/**
 * Implements the Vault Economy interface so other Vault-compatible plugins
 * (shops, job plugins, etc.) can use UprisingCore's coin system automatically.
 */
public class CoinsEconomy implements Economy {

    private final UprisingCore plugin;

    public CoinsEconomy(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean isEnabled() {
        return plugin.isEnabled();
    }

    @Override
    public String getName() {
        return "UprisingCoins";
    }

    @Override
    public boolean hasBankSupport() {
        return false;
    }

    @Override
    public int fractionalDigits() {
        return 0;
    }

    @Override
    public String format(double amount) {
        String name = amount == 1 ? currencyNameSingular() : currencyNamePlural();
        return String.format("%.0f %s", amount, name);
    }

    @Override
    public String currencyNamePlural() {
        return plugin.getConfigManager().getEconomy().getString("currency.plural", "Coins");
    }

    @Override
    public String currencyNameSingular() {
        return plugin.getConfigManager().getEconomy().getString("currency.singular", "Coin");
    }

    // ==================== Account Management ====================

    @Override
    public boolean hasAccount(String playerName) {
        return true; // All players have an account
    }

    @Override
    public boolean hasAccount(OfflinePlayer player) {
        return true;
    }

    @Override
    public boolean hasAccount(String playerName, String worldName) {
        return hasAccount(playerName);
    }

    @Override
    public boolean hasAccount(OfflinePlayer player, String worldName) {
        return hasAccount(player);
    }

    @Override
    public boolean createPlayerAccount(String playerName) {
        return true; // Auto-created on data load
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer player) {
        return true;
    }

    @Override
    public boolean createPlayerAccount(String playerName, String worldName) {
        return true;
    }

    @Override
    public boolean createPlayerAccount(OfflinePlayer player, String worldName) {
        return true;
    }

    // ==================== Balance Operations ====================

    @Override
    public double getBalance(String playerName) {
        for (PlayerData pd : plugin.getPlayerDataManager().getCache().values()) {
            if (pd.getName().equalsIgnoreCase(playerName)) return pd.getCoins();
        }
        return 0;
    }

    @Override
    public double getBalance(OfflinePlayer player) {
        PlayerData data = plugin.getPlayerDataManager().getOrLoadOffline(player);
        return data != null ? data.getCoins() : 0;
    }

    @Override
    public double getBalance(String playerName, String world) {
        return getBalance(playerName);
    }

    @Override
    public double getBalance(OfflinePlayer player, String world) {
        return getBalance(player);
    }

    @Override
    public boolean has(String playerName, double amount) {
        return getBalance(playerName) >= amount;
    }

    @Override
    public boolean has(OfflinePlayer player, double amount) {
        return getBalance(player) >= amount;
    }

    @Override
    public boolean has(String playerName, String worldName, double amount) {
        return has(playerName, amount);
    }

    @Override
    public boolean has(OfflinePlayer player, String worldName, double amount) {
        return has(player, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, double amount) {
        for (PlayerData pd : plugin.getPlayerDataManager().getCache().values()) {
            if (pd.getName().equalsIgnoreCase(playerName)) {
                return withdraw(pd, amount);
            }
        }
        return new EconomyResponse(0, 0,
            EconomyResponse.ResponseType.FAILURE, "Player not found");
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, double amount) {
        PlayerData data = plugin.getPlayerDataManager().getOrLoadOffline(player);
        if (data == null) {
            return new EconomyResponse(0, 0,
                EconomyResponse.ResponseType.FAILURE, "Player data not found");
        }
        return withdraw(data, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(String playerName, String worldName, double amount) {
        return withdrawPlayer(playerName, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(OfflinePlayer player, String worldName, double amount) {
        return withdrawPlayer(player, amount);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, double amount) {
        for (PlayerData pd : plugin.getPlayerDataManager().getCache().values()) {
            if (pd.getName().equalsIgnoreCase(playerName)) {
                return deposit(pd, amount);
            }
        }
        return new EconomyResponse(0, 0,
            EconomyResponse.ResponseType.FAILURE, "Player not found");
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, double amount) {
        PlayerData data = plugin.getPlayerDataManager().getOrLoadOffline(player);
        if (data == null) {
            return new EconomyResponse(0, 0,
                EconomyResponse.ResponseType.FAILURE, "Player data not found");
        }
        return deposit(data, amount);
    }

    @Override
    public EconomyResponse depositPlayer(String playerName, String worldName, double amount) {
        return depositPlayer(playerName, amount);
    }

    @Override
    public EconomyResponse depositPlayer(OfflinePlayer player, String worldName, double amount) {
        return depositPlayer(player, amount);
    }

    private EconomyResponse withdraw(PlayerData data, double amount) {
        if (amount < 0) {
            return new EconomyResponse(0, data.getCoins(),
                EconomyResponse.ResponseType.FAILURE, "Cannot withdraw negative amount");
        }
        if (data.getCoins() < amount) {
            return new EconomyResponse(0, data.getCoins(),
                EconomyResponse.ResponseType.FAILURE, "Insufficient funds");
        }
        data.removeCoins(amount);
        plugin.getPlayerDataManager().markDirty(data.getUuid());
        return new EconomyResponse(amount, data.getCoins(),
            EconomyResponse.ResponseType.SUCCESS, null);
    }

    private EconomyResponse deposit(PlayerData data, double amount) {
        if (amount < 0) {
            return new EconomyResponse(0, data.getCoins(),
                EconomyResponse.ResponseType.FAILURE, "Cannot deposit negative amount");
        }
        data.addCoins(amount);
        plugin.getPlayerDataManager().markDirty(data.getUuid());
        return new EconomyResponse(amount, data.getCoins(),
            EconomyResponse.ResponseType.SUCCESS, null);
    }

    // ==================== Bank Methods (unsupported) ====================

    private static final EconomyResponse NO_BANK =
        new EconomyResponse(0, 0, EconomyResponse.ResponseType.NOT_IMPLEMENTED, "No bank support");

    @Override public EconomyResponse createBank(String name, String player) { return NO_BANK; }
    @Override public EconomyResponse createBank(String name, OfflinePlayer player) { return NO_BANK; }
    @Override public EconomyResponse deleteBank(String name) { return NO_BANK; }
    @Override public EconomyResponse bankBalance(String name) { return NO_BANK; }
    @Override public EconomyResponse bankHas(String name, double amount) { return NO_BANK; }
    @Override public EconomyResponse bankWithdraw(String name, double amount) { return NO_BANK; }
    @Override public EconomyResponse bankDeposit(String name, double amount) { return NO_BANK; }
    @Override public EconomyResponse isBankOwner(String name, String playerName) { return NO_BANK; }
    @Override public EconomyResponse isBankOwner(String name, OfflinePlayer player) { return NO_BANK; }
    @Override public EconomyResponse isBankMember(String name, String playerName) { return NO_BANK; }
    @Override public EconomyResponse isBankMember(String name, OfflinePlayer player) { return NO_BANK; }
    @Override public List<String> getBanks() { return List.of(); }
}
