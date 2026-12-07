package com.uprisingmc.core.shop;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;

import java.util.*;
import java.util.logging.Level;

/**
 * Manages all shop categories and items loaded from shop.yml.
 */
public class ShopManager {

    private final UprisingCore plugin;

    // categoryId → display name
    private final Map<String, String> categories = new LinkedHashMap<>();
    // categoryId → icon material
    private final Map<String, Material> categoryIcons = new LinkedHashMap<>();
    // categoryId → list of ShopItems
    private final Map<String, List<ShopItem>> items = new LinkedHashMap<>();

    public ShopManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        categories.clear();
        categoryIcons.clear();
        items.clear();

        FileConfiguration cfg = plugin.getConfigManager().getShop();
        ConfigurationSection catSection = cfg.getConfigurationSection("categories");
        if (catSection == null) { loadDefaults(); return; }

        for (String catId : catSection.getKeys(false)) {
            ConfigurationSection cat = catSection.getConfigurationSection(catId);
            if (cat == null) continue;
            String catName = cat.getString("name", catId);
            categories.put(catId, catName);
            String iconStr = cat.getString("icon", "CHEST");
            try { categoryIcons.put(catId, Material.valueOf(iconStr)); }
            catch (Exception e) { categoryIcons.put(catId, Material.CHEST); }
            items.put(catId, new ArrayList<>());

            ConfigurationSection itemsSection = cat.getConfigurationSection("items");
            if (itemsSection == null) continue;

            for (String itemId : itemsSection.getKeys(false)) {
                try {
                    ShopItem si = deserializeItem(itemId, catId,
                        itemsSection.getConfigurationSection(itemId));
                    if (si != null) items.get(catId).add(si);
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING,
                        "Failed to load shop item: " + catId + "." + itemId, e);
                }
            }
        }
        plugin.getLogger().info("[ShopManager] Loaded " + categories.size() + " categories, "
            + items.values().stream().mapToInt(List::size).sum() + " items.");
    }

    public void reload() { load(); }

    public void saveShop() {
        FileConfiguration cfg = plugin.getConfigManager().getShop();
        cfg.set("categories", null);
        for (String catId : categories.keySet()) {
            String base = "categories." + catId;
            cfg.set(base + ".name", categories.get(catId));
            cfg.set(base + ".icon", categoryIcons.getOrDefault(catId, Material.CHEST).name());
            List<ShopItem> catItems = items.getOrDefault(catId, List.of());
            for (ShopItem si : catItems) {
                String iBase = base + ".items." + si.getId();
                cfg.set(iBase + ".material", si.getMaterial().name());
                cfg.set(iBase + ".amount", si.getAmount());
                cfg.set(iBase + ".price", si.getPrice());
                cfg.set(iBase + ".name", si.getDisplayName());
                cfg.set(iBase + ".lore", si.getLore());
                cfg.set(iBase + ".enabled", si.isEnabled());
                if (si.getCrateKey() != null) cfg.set(iBase + ".crate-key", si.getCrateKey());
            }
        }
        plugin.getConfigManager().saveShop();
    }

    // ==================== Accessors ====================

    public List<String> getCategoryIds() {
        return new ArrayList<>(categories.keySet());
    }

    public String getCategoryName(String catId) {
        return categories.getOrDefault(catId, catId);
    }

    public Material getCategoryIcon(String catId) {
        return categoryIcons.getOrDefault(catId, Material.CHEST);
    }

    public List<ShopItem> getItems(String catId) {
        return items.getOrDefault(catId, List.of()).stream()
            .filter(ShopItem::isEnabled).toList();
    }

    public ShopItem getItem(String catId, String itemId) {
        return items.getOrDefault(catId, List.of()).stream()
            .filter(si -> si.getId().equalsIgnoreCase(itemId))
            .findFirst().orElse(null);
    }

    // ==================== Deserialization ====================

    @SuppressWarnings("unchecked")
    private ShopItem deserializeItem(String id, String catId, ConfigurationSection s) {
        if (s == null) return null;
        Material mat = Material.valueOf(s.getString("material", "STONE").toUpperCase());
        int amount = s.getInt("amount", 1);
        double price = s.getDouble("price", 100);
        ShopItem si = new ShopItem(id, catId, mat, amount, price);
        si.setDisplayName(s.getString("name", ""));
        si.setLore(s.getStringList("lore"));
        si.setEnabled(s.getBoolean("enabled", true));
        si.setCustomModelData(s.getInt("custom-model-data", 0));
        si.setCrateKey(s.getString("crate-key", null));

        ConfigurationSection enchSection = s.getConfigurationSection("enchantments");
        if (enchSection != null) {
            Map<Enchantment, Integer> enchMap = new LinkedHashMap<>();
            for (String enchKey : enchSection.getKeys(false)) {
                Enchantment ench = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(enchKey.toLowerCase()));
                if (ench != null) enchMap.put(ench, enchSection.getInt(enchKey, 1));
            }
            si.setEnchantments(enchMap);
        }
        return si;
    }

    // ==================== Defaults ====================

    private void loadDefaults() {
        // Weapons
        categories.put("weapons", "<red>⚔ Weapons");
        categoryIcons.put("weapons", Material.DIAMOND_SWORD);
        List<ShopItem> weapons = new ArrayList<>();
        ShopItem sword = new ShopItem("diamond_sword", "weapons", Material.DIAMOND_SWORD, 1, 500);
        sword.setDisplayName("<aqua>⚔ Diamond Sword");
        sword.setLore(List.of("<gray>A powerful sword.", "<yellow>Price: 500 Coins"));
        weapons.add(sword);
        items.put("weapons", weapons);

        // Armor
        categories.put("armor", "<blue>🛡 Armor");
        categoryIcons.put("armor", Material.DIAMOND_CHESTPLATE);
        List<ShopItem> armor = new ArrayList<>();
        ShopItem chest = new ShopItem("diamond_chestplate", "armor", Material.DIAMOND_CHESTPLATE, 1, 750);
        chest.setDisplayName("<aqua>🛡 Diamond Chestplate");
        chest.setLore(List.of("<gray>Heavy-duty protection.", "<yellow>Price: 750 Coins"));
        armor.add(chest);
        items.put("armor", armor);

        // Food
        categories.put("food", "<green>🍖 Food");
        categoryIcons.put("food", Material.COOKED_BEEF);
        List<ShopItem> food = new ArrayList<>();
        ShopItem steak = new ShopItem("steak", "food", Material.COOKED_BEEF, 16, 50);
        steak.setDisplayName("<yellow>🍖 Steak x16");
        steak.setLore(List.of("<gray>Keeps you fed.", "<yellow>Price: 50 Coins"));
        food.add(steak);
        items.put("food", food);

        // Potions
        categories.put("potions", "<purple>⚗ Potions");
        categoryIcons.put("potions", Material.SPLASH_POTION);
        items.put("potions", new ArrayList<>());

        // Tools
        categories.put("tools", "<gray>🔧 Tools");
        categoryIcons.put("tools", Material.DIAMOND_PICKAXE);
        items.put("tools", new ArrayList<>());

        // Special
        categories.put("special", "<gold>⭐ Special");
        categoryIcons.put("special", Material.NETHER_STAR);
        items.put("special", new ArrayList<>());

        saveShop();
    }
}
