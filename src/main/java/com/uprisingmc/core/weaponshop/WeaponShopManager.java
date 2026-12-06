package com.uprisingmc.core.weaponshop;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.*;

public final class WeaponShopManager {
    private final UprisingCore plugin;
    private final File file;
    private final Map<String, WeaponTrade> trades = new LinkedHashMap<>();
    public WeaponShopManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "weaponshop.yml");
        load();
    }
    public void load() {
        trades.clear();
        if (!file.exists()) {
            YamlConfiguration cfg = new YamlConfiguration();
            cfg.set("trades.starter_sword.material", "IRON_SWORD");
            cfg.set("trades.starter_sword.amount", 1);
            cfg.set("trades.starter_sword.price", 125);
            cfg.set("trades.starter_sword.name", "<white>Iron Sword");
            cfg.set("trades.diamond_sword.material", "DIAMOND_SWORD");
            cfg.set("trades.diamond_sword.amount", 1);
            cfg.set("trades.diamond_sword.price", 500);
            cfg.set("trades.diamond_sword.name", "<aqua>Diamond Sword");
            try { cfg.save(file); } catch (IOException ex) { plugin.getLogger().severe("Could not create weaponshop.yml: " + ex.getMessage()); }
        }
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = cfg.getConfigurationSection("trades");
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            ConfigurationSection trade = section.getConfigurationSection(id);
            if (trade == null) continue;
            Material material = Material.matchMaterial(trade.getString("material", "STONE"));
            if (material == null || material.isAir()) continue;
            int amount = Math.max(1, Math.min(trade.getInt("amount", 1), material.getMaxStackSize()));
            double price = Math.max(0, trade.getDouble("price", 0));
            trades.put(id.toLowerCase(Locale.ROOT), new WeaponTrade(id.toLowerCase(Locale.ROOT), material, amount, price, trade.getString("name", "")));
        }
    }
    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (WeaponTrade trade : trades.values()) {
            String path = "trades." + trade.id();
            cfg.set(path + ".material", trade.material().name());
            cfg.set(path + ".amount", trade.amount());
            cfg.set(path + ".price", trade.price());
            cfg.set(path + ".name", trade.name());
        }
        try { cfg.save(file); } catch (IOException ex) { plugin.getLogger().severe("Could not save weaponshop.yml: " + ex.getMessage()); }
    }
    public Collection<WeaponTrade> getTrades() { return Collections.unmodifiableCollection(trades.values()); }
    public WeaponTrade get(String id) { return trades.get(id.toLowerCase(Locale.ROOT)); }
    public boolean add(WeaponTrade trade) { if (trades.containsKey(trade.id())) return false; trades.put(trade.id(), trade); save(); return true; }
    public boolean remove(String id) { if (trades.remove(id.toLowerCase(Locale.ROOT)) == null) return false; save(); return true; }
    public boolean setPrice(String id, double price) {
        WeaponTrade old = get(id); if (old == null || price < 0 || !Double.isFinite(price)) return false;
        trades.put(old.id(), new WeaponTrade(old.id(), old.material(), old.amount(), price, old.name())); save(); return true;
    }
    public boolean update(WeaponTrade trade) {
        if (!trades.containsKey(trade.id()) || trade.price() < 0 || !Double.isFinite(trade.price())) return false;
        trades.put(trade.id(), trade); save(); return true;
    }
}
