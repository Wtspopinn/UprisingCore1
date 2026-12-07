package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.GuiUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** /achievements GUI (paged). Hidden achievements show as "???" until unlocked. */
public final class AchievementsGui extends FeatureGui {
    private final int page;
    private boolean hasNext;
    private final List<Integer> slots = GuiUtils.getContentSlots(54);

    public AchievementsGui(UprisingCore plugin, Player viewer, int page) {
        super(plugin, viewer, 54, "<dark_red><bold>ACHIEVEMENTS");
        this.page = page;
        render();
    }

    private void render() {
        inventory.clear();
        GuiUtils.fillBorder(inventory);
        PlayerFeatures f = plugin.getFeatureStore().get(viewer);
        List<AchievementManager.Achievement> list = new ArrayList<>(plugin.getAchievementManager().all());
        int per = slots.size();
        int start = page * per;
        for (int i = start; i < Math.min(list.size(), start + per); i++) {
            AchievementManager.Achievement a = list.get(i);
            boolean done = f.achievements.contains(a.id());
            ItemStack it;
            if (!done && a.hidden()) {
                it = ItemParser.named(Material.GRAY_DYE, "<dark_gray>???", "<gray>A hidden achievement.");
            } else {
                long prog = Math.min(a.amount(), f.stat(a.stat()));
                List<String> lore = new ArrayList<>();
                lore.add("<gray>" + a.description());
                lore.add("");
                if (done) lore.add("<green>Unlocked");
                else lore.add("<gray>Progress: <white>" + Msg.num(prog) + "<gray>/<white>" + Msg.num(a.amount()));
                lore.add("");
                lore.add("<gray>Reward:");
                for (String l : a.reward().describe()) lore.add(" " + l);
                it = ItemParser.named(done ? a.icon() : Material.GRAY_DYE, (done ? "<green>" : "<gray>") + a.name(), lore);
                if (done) ItemParser.glow(it);
            }
            inventory.setItem(slots.get(i - start), it);
        }
        int total = list.size();
        int unlocked = (int) list.stream().filter(a -> f.achievements.contains(a.id())).count();
        inventory.setItem(49, ItemParser.named(Material.BOOK, "<gold>Achievements", "<gray>Unlocked: <white>" + unlocked + "<gray>/<white>" + total));
        inventory.setItem(48, GuiUtils.closeButton());
        if (page > 0) inventory.setItem(45, GuiUtils.prevPageButton(page));
        hasNext = start + per < list.size();
        if (hasNext) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));
    }

    @Override
    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        if (slot == 48) viewer.closeInventory();
        else if (slot == 45 && page > 0) new AchievementsGui(plugin, viewer, page - 1).open();
        else if (slot == 53 && hasNext)
            new AchievementsGui(plugin, viewer, page + 1).open();
    }
}
