package com.uprisingmc.core.kits;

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
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Christmas-themed Kit Editor GUI for administrators.
 * Shows all kits with options to create, edit, and delete them.
 */
public class KitsEditorGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;
    private int page;
    private boolean hasNextPage;

    private final List<String> kitOrder = new ArrayList<>();

    public KitsEditorGUI(UprisingCore plugin, Player viewer) {
        this(plugin, viewer, 0);
    }

    public KitsEditorGUI(UprisingCore plugin, Player viewer, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.page = page;
        this.inventory = Bukkit.createInventory(this, 54,
            MM.deserialize("<dark_red>🎄 Kit Editor 🎄"));
        populate();
    }

    private void populate() {
        inventory.clear();
        kitOrder.clear();
        GuiUtils.fillBorder(inventory);

        List<Kit> allKits = new ArrayList<>(plugin.getKitManager().getKits());
        int perPage = 21; // 3 rows × 7
        int start = page * perPage;
        int end = Math.min(start + perPage, allKits.size());

        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        for (int i = start; i < end; i++) {
            Kit kit = allKits.get(i);
            int slotIdx = i - start;
            if (slotIdx >= contentSlots.size()) break;

            kitOrder.add(kit.getId());
            inventory.setItem(contentSlots.get(slotIdx), buildEditorKitItem(kit));
        }

        // Create new kit button
        inventory.setItem(46, GuiUtils.named(Material.EMERALD,
            "<green>✚ Create New Kit",
            "<gray>Click to create a new kit.",
            "<yellow>You will be prompted to enter a name."));

        // Navigation
        boolean hasPrev = page > 0;
        boolean hasNext = end < allKits.size();
        this.hasNextPage = hasNext;
        GuiUtils.placeNavigation(inventory, hasPrev, hasNext, page, "<gold>⚙ Kit Editor");
    }

    private ItemStack buildEditorKitItem(Kit kit) {
        List<String> lore = new ArrayList<>();
        lore.add("<gray>ID: <white>" + kit.getId());
        lore.add("<gray>Price: <gold>" + (kit.isFree() ? "FREE" :
            plugin.getEconomyManager().format(kit.getPrice())));
        lore.add("<gray>Cooldown: <white>" + kit.getCooldownSeconds() + "s");
        lore.add("<gray>Items: <white>" + kit.getContents().length);
        lore.add("<gray>Permission: <white>" + (kit.requiresPermission() ? kit.getPermission() : "None"));
        lore.add("<gray>Enabled: " + (kit.isEnabled() ? "<green>Yes" : "<red>No"));
        lore.add("");
        lore.add("<yellow>Left-click <gray>to edit contents");
        lore.add("<green>Right-click <gray>to toggle enabled");
        lore.add("<red>Shift+Right-click <gray>to delete");

        ItemStack display = new ItemStack(kit.getIcon());
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            meta.displayName(MM.deserialize("<gold>⚙ " + kit.getName()));
            meta.lore(lore.stream().map(MM::deserialize).toList());
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES,
                              org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            display.setItemMeta(meta);
        }
        return display;
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        // Navigation
        int base = 45;
        if (slot == base && page > 0) { new KitsEditorGUI(plugin, viewer, page - 1).open(); return; }
        if (slot == base + 3) { viewer.closeInventory(); return; }
        if (slot == base + 8 && hasNextPage) { new KitsEditorGUI(plugin, viewer, page + 1).open(); return; }

        // Create new kit
        if (slot == 46) {
            viewer.closeInventory();
            MessageUtil.send(viewer, "<gold>Enter the kit ID in chat (e.g. <white>warrior<gold>):");
            plugin.getStaffManager().awaitChatInput(viewer, input -> {
                if (input.equalsIgnoreCase("cancel")) {
                    MessageUtil.send(viewer, "<yellow>Kit creation cancelled.");
                    new KitsEditorGUI(plugin, viewer, page).open();
                    return;
                }
                if (input.isEmpty() || input.contains(" ")) {
                    MessageUtil.send(viewer, "<red>Invalid kit ID. No spaces allowed.");
                    new KitsEditorGUI(plugin, viewer, 0).open();
                    return;
                }
                String id = input.toLowerCase();
                if (plugin.getKitManager().getKit(id) != null) {
                    MessageUtil.send(viewer, "<red>A kit with that ID already exists.");
                    new KitsEditorGUI(plugin, viewer, 0).open();
                    return;
                }
                Kit newKit = new Kit(id);
                newKit.setName(id);
                plugin.getKitManager().addKit(newKit);
                MessageUtil.send(viewer, "<green>Kit '<white>" + id + "<green>' created!");
                new KitsEditorGUI(plugin, viewer, 0).open();
            });
            return;
        }

        // Kit item clicks
        int idx = contentSlots.indexOf(slot);
        if (idx < 0 || idx >= kitOrder.size()) return;

        String kitId = kitOrder.get(idx);
        Kit kit = plugin.getKitManager().getKit(kitId);
        if (kit == null) return;

        if (event.isShiftClick() && event.isRightClick()) {
            // Delete
            viewer.closeInventory();
            ConfirmGUI confirm = new ConfirmGUI(viewer,
                "Delete " + kit.getName(),
                "Delete kit: <red>" + kit.getName(),
                p -> {
                    plugin.getKitManager().removeKit(kitId);
                    MessageUtil.send(p, "<green>Kit deleted: <white>" + kit.getName());
                    new KitsEditorGUI(plugin, p, 0).open();
                },
                p -> new KitsEditorGUI(plugin, p, page).open()
            );
            confirm.open();
        } else if (event.isRightClick()) {
            // Toggle enabled
            kit.setEnabled(!kit.isEnabled());
            plugin.getKitManager().saveKits();
            MessageUtil.send(viewer, "<yellow>Kit '" + kit.getName() + "' is now "
                + (kit.isEnabled() ? "<green>ENABLED" : "<red>DISABLED"));
            populate();
        } else if (event.isLeftClick()) {
            // Open contents editor
            viewer.closeInventory();
            new KitContentsEditor(kit, viewer).open();
        }
    }

    public void open() { viewer.openInventory(inventory); }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
