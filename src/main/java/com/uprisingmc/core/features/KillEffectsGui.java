package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.entity.Player;

/** /killeffects GUI. */
public final class KillEffectsGui extends CosmeticGui {
    private final int page;
    public KillEffectsGui(UprisingCore plugin, Player viewer, int page) {
        super(plugin, viewer, plugin.getKillEffectManager(), page);
        this.page = page;
    }
    @Override protected CosmeticGui reopen(int page) { return new KillEffectsGui(plugin, viewer, page); }
}
