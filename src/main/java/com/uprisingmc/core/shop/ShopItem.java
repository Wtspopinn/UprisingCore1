package com.uprisingmc.core.shop;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents a single item available in the shop.
 */
public class ShopItem {

    private String id;
    private String category;
    private Material material;
    private int amount;
    private double price;
    private String displayName;         // MiniMessage format
    private List<String> lore;          // MiniMessage format
    private Map<Enchantment, Integer> enchantments;
    private int customModelData;
    private boolean enabled;
    /** When non-null this entry sells a physical crate key for the given crate id (see CrateManager). */
    private String crateKey;

    public ShopItem(String id, String category, Material material, int amount, double price) {
        this.id = id;
        this.category = category;
        this.material = material;
        this.amount = amount;
        this.price = price;
        this.displayName = "";
        this.lore = List.of();
        this.enchantments = new LinkedHashMap<>();
        this.customModelData = 0;
        this.enabled = true;
    }

    /** Build the actual ItemStack for this shop item */
    public ItemStack buildItemStack() {
        if (crateKey != null && com.uprisingmc.core.UprisingCore.getInstance().getCrateManager() != null) {
            ItemStack key = com.uprisingmc.core.UprisingCore.getInstance().getCrateManager().createKey(crateKey, amount);
            if (key != null) return key;
        }
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (!displayName.isBlank()) {
                meta.displayName(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                    .deserialize(displayName));
            }
            if (!lore.isEmpty()) {
                meta.lore(lore.stream()
                    .map(l -> net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(l))
                    .toList());
            }
            for (Map.Entry<Enchantment, Integer> e : enchantments.entrySet()) {
                meta.addEnchant(e.getKey(), e.getValue(), true);
            }
            if (customModelData > 0) meta.setCustomModelData(customModelData);
            item.setItemMeta(meta);
        }
        return item;
    }

    // ==================== Getters / Setters ====================

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public Material getMaterial() { return material; }
    public void setMaterial(Material material) { this.material = material; }

    public int getAmount() { return amount; }
    public void setAmount(int amount) { this.amount = Math.max(1, amount); }

    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = Math.max(0, price); }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String name) { this.displayName = name == null ? "" : name; }

    public List<String> getLore() { return lore; }
    public void setLore(List<String> lore) { this.lore = lore == null ? List.of() : lore; }

    public Map<Enchantment, Integer> getEnchantments() { return enchantments; }
    public void setEnchantments(Map<Enchantment, Integer> enchantments) {
        this.enchantments = enchantments == null ? new LinkedHashMap<>() : enchantments;
    }

    public int getCustomModelData() { return customModelData; }
    public void setCustomModelData(int data) { this.customModelData = data; }

    public String getCrateKey() { return crateKey; }
    public void setCrateKey(String crateKey) { this.crateKey = (crateKey == null || crateKey.isBlank()) ? null : crateKey; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
}
