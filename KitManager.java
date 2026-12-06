package com.uprisingmc.core.kits;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.logging.Level;

/**
 * Manages all kits: loading from kits.yml, saving, and claim logic.
 */
public class KitManager {

    private final UprisingCore plugin;
    private final Map<String, Kit> kits = new LinkedHashMap<>();

    public KitManager(UprisingCore plugin) {
        this.plugin = plugin;
        loadKits();
    }

    // ==================== Load / Save ====================

    public void loadKits() {
        kits.clear();
        FileConfiguration cfg = plugin.getConfigManager().getKits();
        ConfigurationSection section = cfg.getConfigurationSection("kits");
        if (section == null) {
            loadDefaults();
            return;
        }

        for (String id : section.getKeys(false)) {
            try {
                Kit kit = deserializeKit(id, section.getConfigurationSection(id));
                kits.put(id.toLowerCase(), kit);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Failed to load kit: " + id, e);
            }
        }
        plugin.getLogger().info("[KitManager] Loaded " + kits.size() + " kits.");
    }

    public void saveKits() {
        FileConfiguration cfg = plugin.getConfigManager().getKits();
        cfg.set("kits", null);

        for (Kit kit : kits.values()) {
            String path = "kits." + kit.getId();
            cfg.set(path + ".name",          kit.getName());
            cfg.set(path + ".icon",          kit.getIcon().name());
            cfg.set(path + ".icon-data",     kit.getIconData());
            cfg.set(path + ".price",         kit.getPrice());
            cfg.set(path + ".cooldown",      kit.getCooldownSeconds());
            cfg.set(path + ".permission",    kit.getPermission());
            cfg.set(path + ".max-claims",    kit.getMaxClaims());
            cfg.set(path + ".death-claim",   kit.isDeathClaim());
            cfg.set(path + ".enabled",       kit.isEnabled());
            cfg.set(path + ".description",   kit.getDescription());

            // Serialize contents
            ItemStack[] contents = kit.getContents();
            List<Map<String, Object>> itemList = new ArrayList<>();
            for (ItemStack item : contents) {
                if (item != null && item.getType() != Material.AIR) {
                    itemList.add(serializeItem(item));
                }
            }
            cfg.set(path + ".contents", itemList);
        }

        plugin.getConfigManager().saveKits();
    }

    public void reload() {
        loadKits();
    }

    private void loadDefaults() {
        // Create a default "Starter" kit
        Kit starter = new Kit("starter");
        starter.setName("Starter Kit");
        starter.setIcon(Material.CHEST);
        starter.setPrice(0);
        starter.setCooldownSeconds(86400); // 24 hours
        starter.setDescription(List.of("<gray>Your starter gear to get going!"));
        starter.setContents(new ItemStack[]{
            new ItemStack(Material.STONE_SWORD),
            new ItemStack(Material.COOKED_BEEF, 16),
            new ItemStack(Material.OAK_LOG, 32)
        });
        kits.put("starter", starter);
        saveKits();
    }

    // ==================== Kit Claiming ====================

    public enum ClaimResult {
        SUCCESS, NO_PERMISSION, ON_COOLDOWN, CANNOT_AFFORD, MAX_CLAIMS_REACHED,
        INVENTORY_FULL, NOT_FOUND, DISABLED
    }

    public ClaimResult claimKit(Player player, String kitId) {
        Kit kit = kits.get(kitId.toLowerCase());
        if (kit == null) return ClaimResult.NOT_FOUND;
        if (!kit.isEnabled()) return ClaimResult.DISABLED;

        // Permission check
        if (kit.requiresPermission() && !player.hasPermission(kit.getPermission())
            && !player.hasPermission("uprisingcore.kits.admin")) {
            return ClaimResult.NO_PERMISSION;
        }

        // Cooldown check
        PlayerData data = plugin.getPlayerDataManager().getPlayerData(player);
        if (data == null) return ClaimResult.NOT_FOUND;

        if (!player.hasPermission("uprisingcore.kits.bypass.cooldown")
            && data.isKitOnCooldown(kit.getId())) {
            return ClaimResult.ON_COOLDOWN;
        }

        // Cost check
        if (!kit.isFree() && !player.hasPermission("uprisingcore.kits.bypass.cost")) {
            if (!plugin.getEconomyManager().has(player, kit.getPrice())) {
                return ClaimResult.CANNOT_AFFORD;
            }
        }

        // Inventory space check
        if (!hasInventorySpace(player, kit.getContents())) {
            return ClaimResult.INVENTORY_FULL;
        }

        // Deduct cost
        if (!kit.isFree() && !player.hasPermission("uprisingcore.kits.bypass.cost")) {
            plugin.getEconomyManager().withdraw(player.getUniqueId(), kit.getPrice());
        }

        // Give items
        for (ItemStack item : kit.getContents()) {
            if (item != null && item.getType() != Material.AIR) {
                player.getInventory().addItem(item.clone());
            }
        }

        // Set cooldown
        if (kit.getCooldownSeconds() > 0) {
            data.setKitCooldown(kit.getId(), kit.getCooldownSeconds());
        }

        plugin.getPlayerDataManager().markDirty(player.getUniqueId());
        return ClaimResult.SUCCESS;
    }

    // ==================== CRUD ====================

    public void addKit(Kit kit) {
        kits.put(kit.getId().toLowerCase(), kit);
        saveKits();
    }

    public void removeKit(String id) {
        kits.remove(id.toLowerCase());
        saveKits();
    }

    public Kit getKit(String id) {
        return kits.get(id.toLowerCase());
    }

    public Collection<Kit> getKits() {
        return Collections.unmodifiableCollection(kits.values());
    }

    public List<Kit> getEnabledKits() {
        return kits.values().stream().filter(Kit::isEnabled).toList();
    }

    // ==================== Helpers ====================

    private boolean hasInventorySpace(Player player, ItemStack[] items) {
        // Simple check: count non-null items
        int needed = 0;
        for (ItemStack item : items) {
            if (item != null && item.getType() != Material.AIR) needed++;
        }
        int free = 0;
        for (ItemStack slot : player.getInventory().getStorageContents()) {
            if (slot == null || slot.getType() == Material.AIR) free++;
        }
        return free >= needed;
    }

    @SuppressWarnings("unchecked")
    private Kit deserializeKit(String id, ConfigurationSection s) {
        Kit kit = new Kit(id);
        kit.setName(s.getString("name", id));
        String iconStr = s.getString("icon", "CHEST");
        try { kit.setIcon(Material.valueOf(iconStr)); }
        catch (IllegalArgumentException e) { kit.setIcon(Material.CHEST); }
        kit.setIconData(s.getInt("icon-data", 0));
        kit.setPrice(s.getDouble("price", 0));
        kit.setCooldownSeconds(s.getLong("cooldown", 3600));
        kit.setPermission(s.getString("permission", ""));
        kit.setMaxClaims(s.getInt("max-claims", -1));
        kit.setDeathClaim(s.getBoolean("death-claim", false));
        kit.setEnabled(s.getBoolean("enabled", true));
        kit.setDescription(s.getStringList("description"));

        List<Map<?, ?>> rawItems = s.getMapList("contents");
        List<ItemStack> items = new ArrayList<>();
        for (Map<?, ?> raw : rawItems) {
            ItemStack item = deserializeItem((Map<String, Object>) raw);
            if (item != null) items.add(item);
        }
        kit.setContents(items.toArray(new ItemStack[0]));
        return kit;
    }

    private Map<String, Object> serializeItem(ItemStack item) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("material", item.getType().name());
        map.put("amount", item.getAmount());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (meta.hasDisplayName()) {
                map.put("name", net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                    .serialize(meta.displayName()));
            }
            if (!meta.getEnchants().isEmpty()) {
                Map<String, Integer> enchMap = new LinkedHashMap<>();
                meta.getEnchants().forEach((e, l) -> enchMap.put(e.getKey().getKey(), l));
                map.put("enchantments", enchMap);
            }
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    private ItemStack deserializeItem(Map<String, Object> map) {
        try {
            Material mat = Material.valueOf((String) map.get("material"));
            int amount = ((Number) map.getOrDefault("amount", 1)).intValue();
            ItemStack item = new ItemStack(mat, amount);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (map.containsKey("name")) {
                    meta.displayName(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                        .deserialize((String) map.get("name")));
                }
                if (map.containsKey("enchantments")) {
                    Map<String, Object> enchMap = (Map<String, Object>) map.get("enchantments");
                    for (Map.Entry<String, Object> e : enchMap.entrySet()) {
                        Enchantment ench = org.bukkit.Registry.ENCHANTMENT.get(
                            org.bukkit.NamespacedKey.minecraft(e.getKey()));
                        if (ench != null) meta.addEnchant(ench,
                            ((Number) e.getValue()).intValue(), true);
                    }
                }
                item.setItemMeta(meta);
            }
            return item;
        } catch (Exception e) {
            plugin.getLogger().warning("[KitManager] Failed to deserialize item: " + map);
            return null;
        }
    }
}
