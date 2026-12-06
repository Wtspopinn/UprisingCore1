package com.uprisingmc.core.weaponshop;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public record WeaponTrade(String id, Material material, int amount, double price, String name) {
    public ItemStack createItem() {
        ItemStack item = new ItemStack(material, Math.max(1, Math.min(amount, material.getMaxStackSize())));
        var meta = item.getItemMeta();
        if (meta != null && name != null && !name.isBlank()) {
            meta.displayName(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize(name));
            item.setItemMeta(meta);
        }
        return item;
    }
}
