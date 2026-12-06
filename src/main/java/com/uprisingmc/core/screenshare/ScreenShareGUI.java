package com.uprisingmc.core.screenshare;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.MessageUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Screen-Share management GUI for staff members.
 */
public class ScreenShareGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;

    // Maps slot → suspect UUID for active sessions displayed
    private final List<UUID> sessionOrder = new ArrayList<>();

    public ScreenShareGUI(UprisingCore plugin, Player viewer) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, 54,
            MM.deserialize("<red>🎄 Screen Share Management 🎄"));
        populate();
    }

    private void populate() {
        inventory.clear();
        sessionOrder.clear();
        GuiUtils.fillBorder(inventory);

        // Info header (slot 4)
        inventory.setItem(4, GuiUtils.named(Material.ENDER_EYE,
            "<gold>🔍 Screen Share Manager",
            "<gray>Active Sessions: <white>" + plugin.getScreenShareManager().getActiveSessions().size(),
            "",
            "<yellow>Click a session to manage it."));

        // Set chamber location button (slot 7)
        inventory.setItem(7, GuiUtils.named(Material.COMPASS,
            "<green>📍 Set Screen Share Location",
            "<gray>Sets the SS teleport location to where you are standing.",
            "<yellow>Click to set."));

        // List active sessions
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);
        int idx = 0;

        for (Map.Entry<UUID, ScreenShareSession> entry
                : plugin.getScreenShareManager().getActiveSessions().entrySet()) {

            if (idx >= contentSlots.size()) break;
            ScreenShareSession session = entry.getValue();
            sessionOrder.add(entry.getKey());

            List<String> lore = new ArrayList<>();
            lore.add("<gray>Suspect: <white>" + session.getSuspectName());
            lore.add("<gray>Staff: <green>" + session.getStaffName());
            lore.add("<gray>Duration: <yellow>" + session.getFormattedElapsed());
            lore.add("");
            lore.add("<red>Left-click <gray>to end & release");
            lore.add("<dark_red>Right-click <gray>to end & punish");

            inventory.setItem(contentSlots.get(idx),
                GuiUtils.named(Material.PLAYER_HEAD,
                    "<red>⚠ " + session.getSuspectName() + " <gray>(SS Active)",
                    lore.toArray(new String[0])));
            idx++;
        }

        if (idx == 0) {
            inventory.setItem(contentSlots.get(0), GuiUtils.named(Material.GREEN_STAINED_GLASS_PANE,
                "<green>✓ No Active Sessions",
                "<gray>No players are currently being screen-shared."));
        }

        inventory.setItem(49, GuiUtils.closeButton());
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        ItemStack item = event.getCurrentItem();
        if (item == null) return;

        // Set chamber location
        if (slot == 7) {
            viewer.closeInventory();
            plugin.getScreenShareManager().setChamberLocation(viewer.getLocation());
            MessageUtil.send(viewer, plugin.getConfigManager().getMessage("ss.chamber-set",
                "{location}", viewer.getLocation().getBlockX() + ", " +
                    viewer.getLocation().getBlockY() + ", " +
                    viewer.getLocation().getBlockZ()));
            return;
        }

        if (slot == 49) { viewer.closeInventory(); return; }

        // Session management clicks
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);
        int idx = contentSlots.indexOf(slot);
        if (idx < 0 || idx >= sessionOrder.size()) return;

        UUID suspectUuid = sessionOrder.get(idx);
        ScreenShareSession session = plugin.getScreenShareManager().getSession(suspectUuid);
        if (session == null) return;

        if (event.isLeftClick()) {
            // End and release
            viewer.closeInventory();
            ConfirmGUI confirm = new ConfirmGUI(viewer,
                "End SS for " + session.getSuspectName(),
                "Release <white>" + session.getSuspectName() + " <gray>from screen share?",
                p -> {
                    plugin.getScreenShareManager().endSession(p, suspectUuid, false);
                    MessageUtil.send(p, plugin.getConfigManager().getMessage("ss.ended-staff",
                        "{player}", session.getSuspectName()));
                },
                p -> new ScreenShareGUI(plugin, p).open()
            );
            confirm.open();
        } else if (event.isRightClick()) {
            // End and punish
            viewer.closeInventory();
            ConfirmGUI confirm = new ConfirmGUI(viewer,
                "Punish " + session.getSuspectName(),
                "Ban <white>" + session.getSuspectName() + " <red>for failing SS?",
                p -> {
                    plugin.getScreenShareManager().endSession(p, suspectUuid, true);
                },
                p -> new ScreenShareGUI(plugin, p).open()
            );
            confirm.open();
        }
    }

    public void open() { viewer.openInventory(inventory); }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
