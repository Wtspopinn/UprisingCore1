package com.uprisingmc.core.features;

import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * State of one active trade between two players. Offered items are held HERE (removed from the owner's inventory) until
 * the trade completes or is cancelled, which is what makes duplication impossible. See {@link TradeManager}.
 */
public final class TradeSession {
    public enum Phase { EDITING, CONFIRMING, DONE }

    /** Offer slots per player (4x4 grid in the GUI). */
    public static final int OFFER_SLOTS = 16;

    final String id = UUID.randomUUID().toString();
    final UUID a, b;
    final ItemStack[] offerA = new ItemStack[OFFER_SLOTS];
    final ItemStack[] offerB = new ItemStack[OFFER_SLOTS];
    double coinsA, coinsB;
    final Set<UUID> ready = new HashSet<>();
    final Set<UUID> confirmed = new HashSet<>();
    Phase phase = Phase.EDITING;
    long confirmOpenedAt;
    TradeGui guiA, guiB;
    /** Player whose close event started the cancellation (their window must not be closed again from inside that event). */
    UUID closing;

    TradeSession(UUID a, UUID b) { this.a = a; this.b = b; }

    public UUID other(UUID me) { return me.equals(a) ? b : a; }
    public boolean involves(UUID u) { return a.equals(u) || b.equals(u); }
    public ItemStack[] offerOf(UUID u) { return u.equals(a) ? offerA : offerB; }
    public double coinsOf(UUID u) { return u.equals(a) ? coinsA : coinsB; }
    public void setCoins(UUID u, double v) { if (u.equals(a)) coinsA = v; else coinsB = v; }

    /** Any change to the offers invalidates readiness/confirmation (anti-scam). */
    void resetAgreement() { ready.clear(); confirmed.clear(); phase = Phase.EDITING; }

    boolean isEmpty() {
        if (coinsA > 0 || coinsB > 0) return false;
        for (ItemStack i : offerA) if (i != null) return false;
        for (ItemStack i : offerB) if (i != null) return false;
        return true;
    }
}
