package com.uprisingmc.core.kits;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Represents a claimable kit with configurable items, price, cooldown, and permissions.
 */
public class Kit {

    private String id;
    private String name;
    private Material icon;
    private int iconData;        // custom model data
    private double price;        // 0 = free
    private long cooldownSeconds;// 0 = no cooldown
    private String permission;   // "" = no permission needed
    private int maxClaims;       // -1 = unlimited
    private boolean deathClaim;  // allow claim after death?
    private boolean enabled;
    private ItemStack[] contents;
    private List<String> description;

    public Kit(String id) {
        this.id = id;
        this.name = id;
        this.icon = Material.CHEST;
        this.iconData = 0;
        this.price = 0;
        this.cooldownSeconds = 3600;
        this.permission = "";
        this.maxClaims = -1;
        this.deathClaim = false;
        this.enabled = true;
        this.contents = new ItemStack[0];
        this.description = new ArrayList<>();
    }

    // ==================== Getters / Setters ====================

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Material getIcon() { return icon; }
    public void setIcon(Material icon) { this.icon = icon; }

    public int getIconData() { return iconData; }
    public void setIconData(int iconData) { this.iconData = iconData; }

    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = Math.max(0, price); }

    public long getCooldownSeconds() { return cooldownSeconds; }
    public void setCooldownSeconds(long secs) { this.cooldownSeconds = Math.max(0, secs); }

    public String getPermission() { return permission; }
    public void setPermission(String permission) { this.permission = permission == null ? "" : permission; }

    public boolean requiresPermission() { return !permission.isEmpty(); }

    public int getMaxClaims() { return maxClaims; }
    public void setMaxClaims(int maxClaims) { this.maxClaims = maxClaims; }

    public boolean isDeathClaim() { return deathClaim; }
    public void setDeathClaim(boolean deathClaim) { this.deathClaim = deathClaim; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public ItemStack[] getContents() { return contents; }
    public void setContents(ItemStack[] contents) { this.contents = contents; }

    public List<String> getDescription() { return description; }
    public void setDescription(List<String> description) { this.description = description; }

    public boolean isFree() { return price <= 0; }

    @Override
    public String toString() {
        return "Kit{id='" + id + "', name='" + name + "', price=" + price + "}";
    }
}
