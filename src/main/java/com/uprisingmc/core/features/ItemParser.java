package com.uprisingmc.core.features;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Bukkit;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds ItemStacks from configuration maps and (de)serialises ItemStacks to Base64 for persistence.
 * <p>Config format: <code>{material: DIAMOND_SWORD, amount: 1, name: "&lt;aqua&gt;Blade", lore: [..], enchantments: {sharpness: 3}, glow: true}</code></p>
 */
public final class ItemParser {
    private ItemParser() {}

    public static ItemStack parse(Map<?, ?> map) {
        Material mat = material(String.valueOf(map.containsKey("material") ? map.get("material") : "STONE"), Material.STONE);
        int amount = 1;
        Object a = map.get("amount");
        if (a instanceof Number n) amount = Math.max(1, Math.min(n.intValue(), mat.getMaxStackSize()));
        ItemStack stack = new ItemStack(mat, amount);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        Object name = map.get("name");
        if (name != null) meta.displayName(Msg.item(String.valueOf(name)));
        Object lore = map.get("lore");
        if (lore instanceof List<?> list) {
            List<net.kyori.adventure.text.Component> out = new ArrayList<>();
            for (Object l : list) out.add(Msg.item(String.valueOf(l)));
            meta.lore(out);
        }
        Object ench = map.get("enchantments");
        if (ench instanceof ConfigurationSection ecs) ench = ecs.getValues(false);
        if (ench instanceof Map<?, ?> em) {
            for (Map.Entry<?, ?> e : em.entrySet()) {
                Enchantment enchantment = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(String.valueOf(e.getKey()).toLowerCase(Locale.ROOT)));
                if (enchantment != null && e.getValue() instanceof Number lvl) meta.addEnchant(enchantment, lvl.intValue(), true);
            }
        }
        Object cmd = map.get("custom-model-data");
        if (cmd instanceof Number n && n.intValue() > 0) meta.setCustomModelData(n.intValue());
        if (Boolean.TRUE.equals(map.get("glow"))) {
            meta.addEnchant(Enchantment.DURABILITY, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack parse(ConfigurationSection s) { return parse(s.getValues(false)); }

    /** Quick GUI item: name + lore lines (MiniMessage), non-italic, attributes hidden. */
    public static ItemStack named(Material mat, String name, String... lore) {
        return named(mat, name, java.util.Arrays.asList(lore));
    }

    public static ItemStack named(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.displayName(Msg.item(name));
        List<net.kyori.adventure.text.Component> out = new ArrayList<>();
        for (String l : lore) out.add(Msg.item(l));
        meta.lore(out);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_POTION_EFFECTS);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Add the enchant glint to an item (cosmetic). */
    public static ItemStack glow(ItemStack stack) {
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.addEnchant(Enchantment.DURABILITY, 1, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        stack.setItemMeta(meta);
        return stack;
    }

    public static Material material(String name, Material fallback) {
        Material m = Material.matchMaterial(name == null ? "" : name.trim());
        return m == null ? fallback : m;
    }

    // ---------- persistence ----------

    public static String encode(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        return Base64.getEncoder().encodeToString(item.serializeAsBytes());
    }

    public static ItemStack decode(String base64) {
        if (base64 == null || base64.isEmpty()) return null;
        try { return ItemStack.deserializeBytes(Base64.getDecoder().decode(base64)); }
        catch (Exception e) {
            Bukkit.getLogger().warning("[UprisingCore] Skipped an unreadable stored item: " + e.getMessage());
            return null;
        }
    }
}
