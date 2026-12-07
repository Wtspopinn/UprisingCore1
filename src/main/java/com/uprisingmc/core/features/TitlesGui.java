package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.entity.Player;

/** /titles GUI. */
public final class TitlesGui extends CosmeticGui {
    private final int page;
    public TitlesGui(UprisingCore plugin, Player viewer, int page) {
        super(plugin, viewer, plugin.getTitleManager(), page);
        this.page = page;
    }
    @Override protected CosmeticGui reopen(int page) { return new TitlesGui(plugin, viewer, page); }
}
