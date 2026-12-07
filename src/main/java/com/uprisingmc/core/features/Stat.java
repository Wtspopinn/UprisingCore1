package com.uprisingmc.core.features;

import java.util.Set;

/**
 * Names of the lifetime counters tracked in {@link PlayerFeatures#stats}. Missions, achievements and seasonal-pass
 * XP are all driven by these keys through {@link ProgressManager}, so config files reference them by name.
 */
public final class Stat {
    private Stat() {}

    public static final String KILLS = "KILLS";
    public static final String DEATHS = "DEATHS";
    /** "Max" stat: holds the best killstreak reached. */
    public static final String BEST_KILLSTREAK = "BEST_KILLSTREAK";
    public static final String COINS_EARNED = "COINS_EARNED";
    public static final String COINS_SPENT = "COINS_SPENT";
    public static final String CRATES_OPENED = "CRATES_OPENED";
    public static final String KEYS_BOUGHT = "KEYS_BOUGHT";
    public static final String DAILY_CLAIMS = "DAILY_CLAIMS";
    /** "Max" stat: best daily streak. */
    public static final String BEST_DAILY_STREAK = "BEST_DAILY_STREAK";
    public static final String PLAY_MINUTES = "PLAY_MINUTES";
    public static final String AFK_MINUTES = "AFK_MINUTES";
    public static final String BOUNTIES_PLACED = "BOUNTIES_PLACED";
    public static final String BOUNTIES_CLAIMED = "BOUNTIES_CLAIMED";
    public static final String PAYMENTS_SENT = "PAYMENTS_SENT";
    public static final String TRADES_COMPLETED = "TRADES_COMPLETED";
    public static final String MISSIONS_COMPLETED = "MISSIONS_COMPLETED";
    public static final String KITS_CLAIMED = "KITS_CLAIMED";
    public static final String SHOP_PURCHASES = "SHOP_PURCHASES";
    public static final String CLANS_JOINED = "CLANS_JOINED";
    /** "Max" stat: highest seasonal pass tier. */
    public static final String PASS_TIER = "PASS_TIER";
    public static final String ACHIEVEMENTS_UNLOCKED = "ACHIEVEMENTS_UNLOCKED";

    /** Stats where the stored value is the maximum seen rather than a running total. */
    public static final Set<String> MAX_STATS = Set.of(BEST_KILLSTREAK, BEST_DAILY_STREAK, PASS_TIER);
}
