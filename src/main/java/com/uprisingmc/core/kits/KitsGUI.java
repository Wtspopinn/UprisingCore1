package com.uprisingmc.core.kits;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.GuiUtils;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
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
 * Christmas-themed kits browser GUI.
 * Shows all available kits with cooldown status, price, and claim button.
 */
public class KitsGUI implements InventoryHolder {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final UprisingCore plugin;
    private final Player viewer;
    private final Inventory inventory;
    private int page;
    private boolean hasNextPage;

    // Maps content slot index → kit ID
    private final List<String> kitOrder = new ArrayList<>();

    public KitsGUI(UprisingCore plugin, Player viewer, int page) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.page = page;
        this.inventory = Bukkit.createInventory(this, 54,
            MM.deserialize("<red>🎄 Kits 🎄"));
        populate();
    }

    private void populate() {
        inventory.clear();
        kitOrder.clear();
        GuiUtils.fillBorder(inventory);

        List<Kit> available = plugin.getKitManager().getEnabledKits().stream()
            .filter(k -> !k.requiresPermission() || viewer.hasPermission(k.getPermission())
                || viewer.hasPermission("uprisingcore.kits.admin"))
            .toList();

        int perPage = 28;
        int start = page * perPage;
        int end = Math.min(start + perPage, available.size());

        List<Integer> contentSlots = GuiUtils.getContentSlots(54);
        PlayerData data = plugin.getPlayerDataManager().getPlayerData(viewer);

        for (int i = start; i < end; i++) {
            Kit kit = available.get(i);
            int slotIdx = i - start;
            if (slotIdx >= contentSlots.size()) break;

            kitOrder.add(kit.getId());
            inventory.setItem(contentSlots.get(slotIdx), buildKitItem(kit, data));
        }

        // Navigation
        boolean hasPrev = page > 0;
        boolean hasNext = end < available.size();
        this.hasNextPage = hasNext;
        GuiUtils.placeNavigation(inventory, hasPrev, hasNext, page, "<gold>🎁 Kits");

        // Admin button: editor
        if (viewer.hasPermission("uprisingcore.kits.editor")) {
            inventory.setItem(47, GuiUtils.named(Material.WRITABLE_BOOK,
                "<gold>⚙ Kit Editor",
                "<gray>Click to open the kit editor."));
        }
    }

    private ItemStack buildKitItem(Kit kit, PlayerData data) {
        boolean onCooldown = data != null && data.isKitOnCooldown(kit.getId());
        boolean canAfford  = kit.isFree() || plugin.getEconomyManager().has(viewer, kit.getPrice());
        boolean hasPerms   = !kit.requiresPermission() || viewer.hasPermission(kit.getPermission());

        List<String> lore = new ArrayList<>();

        // Description
        for (String desc : kit.getDescription()) lore.add(desc);
        if (!kit.getDescription().isEmpty()) lore.add("");

        // Contents preview
        lore.add("<gray>Contents:");
        for (ItemStack item : kit.getContents()) {
            if (item != null && item.getType() != Material.AIR) {
                String itemName = getDisplayName(item);
                lore.add("  <dark_gray>• <white>" + itemName + " x" + item.getAmount());
            }
        }
        lore.add("");

        // Price
        if (kit.isFree()) {
            lore.add("<green>Price: FREE");
        } else {
            lore.add((canAfford ? "<green>" : "<red>") + "Price: "
                + plugin.getEconomyManager().format(kit.getPrice()));
        }

        // Cooldown
        if (kit.getCooldownSeconds() > 0) {
            if (onCooldown) {
                long remaining = data.getKitCooldownRemaining(kit.getId());
                lore.add("<red>⏱ Cooldown: " + TimeUtil.formatDuration(remaining));
            } else {
                lore.add("<green>✓ Ready to claim!");
            }
        } else {
            lore.add("<green>✓ No cooldown");
        }

        lore.add("");
        if (onCooldown) {
            lore.add("<dark_red>✗ On cooldown");
        } else if (!canAfford) {
            lore.add("<dark_red>✗ Cannot afford");
        } else if (!hasPerms) {
            lore.add("<dark_red>✗ No permission");
        } else {
            lore.add("<green>Click to claim!");
        }

        // Build the item
        ItemStack display = new ItemStack(kit.getIcon());
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            meta.displayName(MM.deserialize("<gold><bold>" + kit.getName()));
            List<net.kyori.adventure.text.Component> loreCmps = lore.stream()
                .map(MM::deserialize).toList();
            meta.lore(loreCmps);
            meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES,
                              org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            if (kit.getIconData() > 0) meta.setCustomModelData(kit.getIconData());
            display.setItemMeta(meta);
        }

        // Add glow if ready to claim
        if (!onCooldown && canAfford && hasPerms) {
            GuiUtils.addGlow(display);
        }

        return display;
    }

    private String getDisplayName(ItemStack item) {
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return MiniMessage.miniMessage().serialize(item.getItemMeta().displayName())
                .replaceAll("<[^>]+>", "");
        }
        return item.getType().name().replace("_", " ").toLowerCase();
    }

    public void handleClick(InventoryClickEvent event) {
        int slot = event.getSlot();
        List<Integer> contentSlots = GuiUtils.getContentSlots(54);

        // Navigation
        int base = 45;
        if (slot == base && page > 0) {
            new KitsGUI(plugin, viewer, page - 1).open(); return;
        }
        if (slot == base + 3) { viewer.closeInventory(); return; }
        if (slot == base + 8 && hasNextPage) {
            new KitsGUI(plugin, viewer, page + 1).open(); return;
        }

        // Editor button
        if (slot == 47 && viewer.hasPermission("uprisingcore.kits.editor")) {
            new KitsEditorGUI(plugin, viewer).open(); return;
        }

        // Kit click
        int idx = contentSlots.indexOf(slot);
        if (idx < 0 || idx >= kitOrder.size()) return;

        String kitId = kitOrder.get(idx);
        KitManager.ClaimResult result = plugin.getKitManager().claimKit(viewer, kitId);

        switch (result) {
            case SUCCESS -> {
                MessageUtil.send(viewer, plugin.getConfigManager().getMessage("kits.claimed",
                    "{kit}", plugin.getKitManager().getKit(kitId).getName()));
                viewer.closeInventory();
            }
            case ON_COOLDOWN -> {
                PlayerData data = plugin.getPlayerDataManager().getPlayerData(viewer);
                long rem = data != null ? data.getKitCooldownRemaining(kitId) : 0;
                MessageUtil.send(viewer, plugin.getConfigManager().getMessage("kits.on-cooldown",
                    "{time}", TimeUtil.formatDuration(rem)));
            }
            case CANNOT_AFFORD -> MessageUtil.send(viewer,
                plugin.getConfigManager().getMessage("kits.cannot-afford"));
            case NO_PERMISSION -> MessageUtil.send(viewer,
                plugin.getConfigManager().getMessage("kits.no-permission"));
            case INVENTORY_FULL -> MessageUtil.send(viewer,
                plugin.getConfigManager().getMessage("kits.inventory-full"));
            default -> {}
        }

        // Refresh GUI
        populate();
    }

    public void open() { viewer.openInventory(inventory); }

    @Override
    public @NotNull Inventory getInventory() { return inventory; }
}
