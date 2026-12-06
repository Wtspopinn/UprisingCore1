package com.uprisingmc.core.player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Holds all persistent data for a single player.
 * Loaded on join, saved on quit, and cached while online.
 */
public class PlayerData {

    private final UUID uuid;
    private String name;

    // Economy
    private double coins;

    // Statistics
    private int kills;
    private int deaths;
    private long playtimeMillis;
    private long sessionStartMillis;

    // Killstreak
    private int currentKillstreak;
    private int highestKillstreak;

    // Kit cooldowns: kitId → timestamp when cooldown expires
    private final Map<String, Long> kitCooldowns;

    // Timestamps
    private long firstJoin;
    private long lastSeen;

    // Flags
    private boolean frozen;
    private boolean inStaffMode;
    private boolean combatTagged;

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
        this.coins = 0;
        this.kills = 0;
        this.deaths = 0;
        this.playtimeMillis = 0;
        this.currentKillstreak = 0;
        this.highestKillstreak = 0;
        this.kitCooldowns = new HashMap<>();
        this.firstJoin = System.currentTimeMillis();
        this.lastSeen = System.currentTimeMillis();
        this.frozen = false;
        this.inStaffMode = false;
        this.combatTagged = false;
    }

    // ==================== Session Management ====================

    public void startSession() {
        this.sessionStartMillis = System.currentTimeMillis();
    }

    public void endSession() {
        if (sessionStartMillis > 0) {
            playtimeMillis += System.currentTimeMillis() - sessionStartMillis;
            sessionStartMillis = 0;
        }
        lastSeen = System.currentTimeMillis();
    }

    // ==================== Coin Methods ====================

    public double getCoins() { return coins; }
    public void setCoins(double amount) { this.coins = Math.max(0, amount); }
    public void addCoins(double amount) { this.coins = Math.max(0, coins + amount); }
    public void removeCoins(double amount) { this.coins = Math.max(0, coins - amount); }
    public boolean hasCoins(double amount) { return coins >= amount; }

    // ==================== Kill/Death Methods ====================

    public int getKills() { return kills; }
    public void setKills(int kills) { this.kills = kills; }
    public void addKill() { this.kills++; }

    public int getDeaths() { return deaths; }
    public void setDeaths(int deaths) { this.deaths = deaths; }
    public void addDeath() { this.deaths++; }

    public double getKDR() {
        return deaths == 0 ? kills : Math.round((double) kills / deaths * 100.0) / 100.0;
    }

    // ==================== Killstreak Methods ====================

    public int getCurrentKillstreak() { return currentKillstreak; }
    public void setCurrentKillstreak(int streak) { this.currentKillstreak = streak; }
    public void incrementKillstreak() {
        currentKillstreak++;
        if (currentKillstreak > highestKillstreak) {
            highestKillstreak = currentKillstreak;
        }
    }
    public void resetKillstreak() { this.currentKillstreak = 0; }

    public int getHighestKillstreak() { return highestKillstreak; }
    public void setHighestKillstreak(int highest) { this.highestKillstreak = highest; }

    // ==================== Playtime Methods ====================

    public long getPlaytimeMillis() {
        if (sessionStartMillis > 0) {
            return playtimeMillis + (System.currentTimeMillis() - sessionStartMillis);
        }
        return playtimeMillis;
    }
    public void setPlaytimeMillis(long millis) { this.playtimeMillis = millis; }

    // ==================== Kit Cooldown Methods ====================

    public Map<String, Long> getKitCooldowns() { return kitCooldowns; }

    public boolean isKitOnCooldown(String kitId) {
        Long expiry = kitCooldowns.get(kitId);
        return expiry != null && System.currentTimeMillis() < expiry;
    }

    public long getKitCooldownExpiry(String kitId) {
        return kitCooldowns.getOrDefault(kitId, 0L);
    }

    public void setKitCooldown(String kitId, long durationSeconds) {
        kitCooldowns.put(kitId, System.currentTimeMillis() + (durationSeconds * 1000L));
    }

    public long getKitCooldownRemaining(String kitId) {
        Long expiry = kitCooldowns.get(kitId);
        if (expiry == null) return 0;
        long remaining = expiry - System.currentTimeMillis();
        return Math.max(0, remaining);
    }

    // ==================== Misc Getters/Setters ====================

    public UUID getUuid() { return uuid; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public long getFirstJoin() { return firstJoin; }
    public void setFirstJoin(long firstJoin) { this.firstJoin = firstJoin; }

    public long getLastSeen() { return lastSeen; }
    public void setLastSeen(long lastSeen) { this.lastSeen = lastSeen; }

    public boolean isFrozen() { return frozen; }
    public void setFrozen(boolean frozen) { this.frozen = frozen; }

    public boolean isInStaffMode() { return inStaffMode; }
    public void setInStaffMode(boolean inStaffMode) { this.inStaffMode = inStaffMode; }

    public boolean isCombatTagged() { return combatTagged; }
    public void setCombatTagged(boolean combatTagged) { this.combatTagged = combatTagged; }
}
