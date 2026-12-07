package com.uprisingmc.core.features;

import org.bukkit.entity.Player;

import java.util.List;

/** What {@link CosmeticGui} needs from a cosmetic system (implemented by {@link TitleManager} and {@link KillEffectManager}). */
public interface CosmeticProvider {
    String guiTitle();
    List<Cosmetic> all();
    boolean canUse(Player p, Cosmetic c);
    boolean isSelected(PlayerFeatures f, Cosmetic c);
    void select(Player p, Cosmetic c);
    void clear(Player p);
    boolean buy(Player p, Cosmetic c);
    /** Right-click preview; may do nothing. */
    default void preview(Player p, Cosmetic c) { }
}
