package com.uprisingmc.core.punishment;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.TimeUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Christmas-themed GUI for viewing and managing bans.
 */
public class PunishmentsGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm");

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;
    private int page;
    private final Mode mode;

    public enum Mode { ACTIVE_BANS, HISTORY }

    public PunishmentsGUI(UprisingCore plugin, Player viewer, Mode mode, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.mode = mode;
        this.page = page;

        String title = mode == Mode.ACTIVE_BANS
            ? "<dark_red>🎄 Active Bans 🎄"
            : "<dark_red>🎄 Punishment History 🎄";
        this.inventory = Bukkit.createInventory(this, 54, MM.deserialize(title));
        populate();
    }

    private void populate() {
        inventory.clear();
        GuiUtils.fillBorder(inventory);

        List<Punishment> punishments = getDisplayedPunishments();

        int itemsPerPage = 28; // 4 rows × 7 columns
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, punishments.size());

        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        for (int i = start; i < end; i++) {
            Punishment p = punishments.get(i);
            int slotIndex = i - start;
            if (slotIndex >= contentSlots.size()) break;

            inventory.setItem(contentSlots.get(slotIndex), buildPunishmentItem(p));
        }

        // Navigation
        boolean hasPrev = page > 0;
        boolean hasNext = end < punishments.size();

        if (hasPrev) inventory.setItem(45, GuiUtils.prevPageButton(page));
        inventory.setItem(49, GuiUtils.named(Material.PAPER,
            "<gold>🎄 Punishments",
            "<gray>Mode: <white>" + (mode == Mode.ACTIVE_BANS ? "Active Bans" : "History"),
            "<gray>Page <white>" + (page + 1),
            "<gray>Total: <white>" + punishments.size()));
        if (hasNext) inventory.setItem(53, GuiUtils.nextPageButton(page + 2));
        inventory.setItem(48, GuiUtils.closeButton());

        // Mode toggle
        inventory.setItem(46, GuiUtils.named(Material.BOOK,
            mode == Mode.ACTIVE_BANS ? "<yellow>View History" : "<yellow>View Active Bans",
            "<gray>Click to switch view"));
    }

    private ItemStack buildPunishmentItem(Punishment p) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>Player: <white>" + p.getTargetName());
        lore.add("<gray>Reason: <white>" + p.getReason());
        lore.add("<gray>Staff: <red>" + p.getStaff());
        lore.add("<gray>Issued: <white>" + DATE_FMT.format(new Date(p.getIssuedAt())));
        lore.add("<gray>Expires: <yellow>" + TimeUtil.formatRemaining(p.getExpires()));
        lore.add("<gray>Type: <gold>" + p.getType().name());
        lore.add("");
        lore.add("<red>Left-click <gray>to unban");
        lore.add("<yellow>Right-click <gray>to view details");

        Material mat = switch (p.getType()) {
            case BAN     -> Material.BARRIER;
            case TEMPBAN -> Material.CLOCK;
            case KICK    -> Material.IRON_BOOTS;
            case SS_BAN  -> Material.ENDER_EYE;
        };

        return GuiUtils.named(mat,
            "<red>⛔ " + p.getTargetName(),
            lore.toArray(new String[0]));
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        ItemStack clicked = event.getCurrentItem();

        // Navigation
        if (slot == 45 && page > 0) {
            new PunishmentsGUI(plugin, viewer, mode, page - 1).open();
            return;
        }
        if (slot == 53 && (page + 1) * 28 < getDisplayedPunishments().size()) {
            new PunishmentsGUI(plugin, viewer, mode, page + 1).open();
            return;
        }
        if (slot == 48) { viewer.closeInventory(); return; }
        if (slot == 46) {
            Mode newMode = mode == Mode.ACTIVE_BANS ? Mode.HISTORY : Mode.ACTIVE_BANS;
            new PunishmentsGUI(plugin, viewer, newMode, 0).open();
            return;
        }

        // Click on a punishment entry → unban on left click
        if (clicked == null || clicked.getType() == Material.AIR) return;
        if (!GuiUtils.getContentSlots(54).contains(slot)) return;

        List<Punishment> bans = getDisplayedPunishments();
        int itemsPerPage = 28;
        int index = (page * itemsPerPage) + GuiUtils.getContentSlots(54).indexOf(slot);
        if (index < 0 || index >= bans.size()) return;

        Punishment target = bans.get(index);

        if (event.isRightClick()) {
            com.uprisingmc.core.util.MessageUtil.send(viewer, "<gold>Punishment details for <white>" + target.getTargetName());
            com.uprisingmc.core.util.MessageUtil.send(viewer, "<gray>Type: <yellow>" + target.getType() + " <dark_gray>| <gray>Active: " + (target.isActiveBan() ? "<green>Yes" : "<red>No"));
            com.uprisingmc.core.util.MessageUtil.send(viewer, "<gray>Reason: <white>" + target.getReason());
            com.uprisingmc.core.util.MessageUtil.send(viewer, "<gray>Staff: <white>" + target.getStaff());
            com.uprisingmc.core.util.MessageUtil.send(viewer, "<gray>Issued: <white>" + DATE_FMT.format(new Date(target.getIssuedAt())));
            return;
        }

        if (event.isLeftClick()) {
            if (mode != Mode.ACTIVE_BANS || !target.isActiveBan()) {
                com.uprisingmc.core.util.MessageUtil.send(viewer, "<red>Only active bans can be removed here.");
                return;
            }
            if (!viewer.hasPermission("uprisingcore.unban")) return;
            viewer.closeInventory();
            ConfirmGUI confirm = new ConfirmGUI(viewer,
                "Unban " + target.getTargetName(),
                "Unban player: <white>" + target.getTargetName(),
                p -> {
                    plugin.getPunishmentManager().unban(target.getTargetUuid());
                    com.uprisingmc.core.util.MessageUtil.send(p,
                        plugin.getConfigManager().getMessage("unban.success",
                            "{player}", target.getTargetName()));
                    new PunishmentsGUI(plugin, p, mode, page).open();
                },
                p -> new PunishmentsGUI(plugin, p, mode, page).open()
            );
            confirm.open();
        }
    }

    private List<Punishment> getDisplayedPunishments() {
        return mode == Mode.ACTIVE_BANS
            ? plugin.getPunishmentManager().getActiveBans()
            : plugin.getPunishmentManager().getAllPunishments();
    }

    public void open() {
        viewer.openInventory(inventory);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return inventory;
    }
}
