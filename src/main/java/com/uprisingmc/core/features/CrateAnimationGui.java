package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Cosmetic "spinning" animation. The prize has ALREADY been paid when this opens, so closing the window early,
 * disconnecting or a crash cannot duplicate or lose anything.
 */
public final class CrateAnimationGui extends FeatureGui {
    private final CrateManager.Crate crate;
    private final CrateManager.CrateReward result;
    private final Runnable done;
    private BukkitTask task;
    private int step;
    private boolean finished;

    public CrateAnimationGui(UprisingCore plugin, Player viewer, CrateManager.Crate crate, CrateManager.CrateReward result, Runnable done) {
        super(plugin, viewer, 27, "<dark_red><bold>OPENING <gray>• " + crate.name);
        this.crate = crate;
        this.result = result;
        this.done = done;
        GuiUtils.fill(inventory, Material.BLACK_STAINED_GLASS_PANE);
        inventory.setItem(4, ItemParser.named(Material.HOPPER, "<yellow>▼", "<gray>Good luck!"));
    }

    public void start() {
        open();
        List<CrateManager.CrateReward> pool = crate.rewards;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!viewer.isOnline()) { finish(); return; }
            step++;
            if (step <= 24) {
                // shift the strip left and add a random prize on the right
                for (int s = 9; s < 17; s++) inventory.setItem(s, inventory.getItem(s + 1));
                inventory.setItem(17, pool.get(ThreadLocalRandom.current().nextInt(pool.size())).display().clone());
                viewer.playSound(viewer.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1f + step / 40f);
            } else {
                inventory.setItem(13, result.display().clone());
                viewer.playSound(viewer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                finish();
            }
        }, 2L, step < 12 ? 2L : 3L);
    }

    private void finish() {
        if (finished) return;
        finished = true;
        if (task != null) task.cancel();
        done.run();
    }

    @Override public void handleClick(InventoryClickEvent event) { }

    @Override
    public void onClose(InventoryCloseEvent event) {
        if (!finished) {
            // closing early just skips the animation; the prize was already paid
            finish();
        }
    }
}
