package com.uprisingmc.core.features;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A configurable bundle of rewards. The same format is used by daily rewards, missions, achievements,
 * pass tiers and crate prizes:
 *
 * <pre>
 * coins: 250                 # coins (no multiplier)
 * xp: 100                    # seasonal pass XP
 * key: common                # crate id of a physical key
 * key-amount: 2
 * title: slayer              # unlocks a title id
 * kill-effect: lightning     # unlocks a kill effect id
 * vault-slots: 1             # extra player vault
 * items:                     # list of item maps (see ItemParser)
 *   - {material: DIAMOND, amount: 3}
 * commands:                  # run from console, {player} and {uuid} are replaced
 *   - "say {player} won!"
 * </pre>
 */
public final class Reward {
    public double coins;
    public long passXp;
    public String keyCrate;
    public int keyAmount = 1;
    public String title;
    public String killEffect;
    public int vaultSlots;
    public final List<ItemStack> items = new ArrayList<>();
    public final List<String> commands = new ArrayList<>();
    /** Optional GUI icon material name and display label (pass tiers / daily calendar). */
    public String icon;
    public String label;

    public static Reward parse(ConfigurationSection s) {
        Reward r = new Reward();
        if (s == null) return r;
        r.coins = Math.max(0, s.getDouble("coins", 0));
        r.passXp = Math.max(0, s.getLong("xp", 0));
        String key = s.getString("key", "");
        r.keyCrate = key.isBlank() ? null : key.toLowerCase();
        r.keyAmount = Math.max(1, s.getInt("key-amount", 1));
        String t = s.getString("title", "");
        r.title = t.isBlank() ? null : t.toLowerCase();
        String e = s.getString("kill-effect", "");
        r.killEffect = e.isBlank() ? null : e.toLowerCase();
        r.vaultSlots = Math.max(0, s.getInt("vault-slots", 0));
        for (Map<?, ?> m : s.getMapList("items")) r.items.add(ItemParser.parse(m));
        r.commands.addAll(s.getStringList("commands"));
        r.icon = s.getString("icon", null);
        r.label = s.getString("label", null);
        return r;
    }

    public boolean isEmpty() {
        return coins <= 0 && passXp <= 0 && keyCrate == null && title == null && killEffect == null
            && vaultSlots <= 0 && items.isEmpty() && commands.isEmpty();
    }

    /** Human readable lines (MiniMessage) for GUI lore. */
    public List<String> describe() {
        List<String> out = new ArrayList<>();
        if (label != null && !label.isBlank()) out.add(label);
        if (coins > 0) out.add("<gold>+" + Msg.num((long) coins) + " coins");
        if (passXp > 0) out.add("<aqua>+" + Msg.num(passXp) + " pass XP");
        if (keyCrate != null) out.add("<light_purple>" + keyAmount + "x " + keyCrate + " crate key");
        for (ItemStack i : items) out.add("<white>" + i.getAmount() + "x " + i.getType().name().toLowerCase().replace('_', ' '));
        if (title != null) out.add("<yellow>Title: " + title);
        if (killEffect != null) out.add("<red>Kill effect: " + killEffect);
        if (vaultSlots > 0) out.add("<green>+" + vaultSlots + " vault slot(s)");
        if (!commands.isEmpty()) out.add("<gray>Special reward");
        return out;
    }

    /** Best-guess icon for GUIs. */
    public org.bukkit.Material iconMaterial() {
        if (icon != null) return ItemParser.material(icon, org.bukkit.Material.CHEST);
        if (!items.isEmpty()) return items.get(0).getType();
        if (keyCrate != null) return org.bukkit.Material.TRIPWIRE_HOOK;
        if (coins > 0) return org.bukkit.Material.GOLD_INGOT;
        if (title != null) return org.bukkit.Material.NAME_TAG;
        if (killEffect != null) return org.bukkit.Material.FIREWORK_ROCKET;
        if (vaultSlots > 0) return org.bukkit.Material.CHEST;
        if (passXp > 0) return org.bukkit.Material.EXPERIENCE_BOTTLE;
        return org.bukkit.Material.COMMAND_BLOCK;
    }
}
