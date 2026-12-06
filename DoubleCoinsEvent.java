package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.TimeUtil;
import net.kyori.adventure.bossbar.BossBar;

public class DoubleCoinsEvent extends CoreEvent {

    private double multiplier;

    public DoubleCoinsEvent(UprisingCore plugin) {
        super(plugin);
        this.multiplier = plugin.getConfigManager().getEvents()
            .getDouble("events.double-coins.multiplier", 2.0);
    }

    @Override public String getId()          { return "double-coins"; }
    @Override public String getName()        { return "Double Coins"; }
    @Override public String getDescription() {
        return "All coin rewards are multiplied by " + multiplier + "x!";
    }

    @Override
    protected void onStart() {
        multiplier = plugin.getConfigManager().getEvents()
            .getDouble("events.double-coins.multiplier", 2.0);
        plugin.getEconomyManager().setCoinMultiplier(multiplier);

        showBossBar(
            "<gold>💰 Double Coins <gray>| <yellow>" + (int) multiplier + "x <gray>active! "
                + "<dark_gray>| <white>" + TimeUtil.toMMSS(secondsRemaining),
            1f, BossBar.Color.YELLOW
        );
    }

    @Override
    protected void onTick() {
        float progress = (float) secondsRemaining / getDurationSeconds();
        updateBossBar(
            "<gold>💰 Double Coins <gray>| <yellow>" + (int) multiplier + "x <gray>active! "
                + "<dark_gray>| <white>" + TimeUtil.toMMSS(secondsRemaining),
            progress
        );
    }

    @Override
    protected void onStop(boolean natural) {
        plugin.getEconomyManager().resetCoinMultiplier();
    }
}
