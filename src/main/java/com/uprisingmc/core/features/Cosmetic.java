package com.uprisingmc.core.features;

import org.bukkit.Material;

/**
 * A selectable cosmetic (title or kill effect). Unlock rules (any one is enough): {@code isDefault}, already owned
 * (granted by a reward/admin/purchase), the optional permission node, or buying it for {@code price} coins.
 */
public record Cosmetic(String id, String display, String description, Material icon, double price, String permission,
                       boolean isDefault, String hint) { }
