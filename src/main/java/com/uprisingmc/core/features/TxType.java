package com.uprisingmc.core.features;

/**
 * Categories of coin movements recorded in the transaction history ({@link LedgerManager}).
 * {@code earned} marks gameplay income that counts towards the COINS_EARNED stat.
 */
public enum TxType {
    KILL_REWARD("Kill reward", true),
    KILLSTREAK_BONUS("Killstreak bonus", true),
    EVENT_REWARD("Event reward", true),
    AFK_REWARD("AFK reward", true),
    DAILY_REWARD("Daily reward", true),
    MISSION_REWARD("Mission reward", true),
    ACHIEVEMENT_REWARD("Achievement reward", true),
    PASS_REWARD("Season pass reward", true),
    CRATE_REWARD("Crate reward", true),
    BOUNTY_CLAIM("Bounty claimed", true),
    PAY_RECEIVED("Payment received", false),
    PAY_SENT("Payment sent", false),
    TRADE_RECEIVED("Trade (received)", false),
    TRADE_SENT("Trade (paid)", false),
    BOUNTY_PLACED("Bounty placed", false),
    BOUNTY_REFUND("Bounty refund", false),
    SHOP_PURCHASE("Shop purchase", false),
    WEAPONSHOP_PURCHASE("WeaponShop purchase", false),
    KIT_PURCHASE("Kit purchase", false),
    KEY_PURCHASE("Crate key purchase", false),
    TITLE_PURCHASE("Title purchase", false),
    EFFECT_PURCHASE("Kill effect purchase", false),
    CLAN_FEE("Clan fee", false),
    CLAN_BANK("Clan bank", false),
    ADMIN_GIVE("Admin give", false),
    ADMIN_TAKE("Admin take", false),
    ADMIN_SET("Admin set", false),
    OTHER_IN("Other income", false),
    OTHER_OUT("Other spending", false);

    private final String label;
    private final boolean earned;

    TxType(String label, boolean earned) { this.label = label; this.earned = earned; }

    public String label() { return label; }
    public boolean isEarned() { return earned; }
}
