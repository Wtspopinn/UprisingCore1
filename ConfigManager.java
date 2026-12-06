package com.uprisingmc.core;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;

/**
 * Manages all YAML configuration files for UprisingCore.
 * Each feature has its own config file for clean organization.
 */
public class ConfigManager {

    private final UprisingCore plugin;

    private FileConfiguration config;
    private FileConfiguration messages;
    private FileConfiguration gui;
    private FileConfiguration economy;
    private FileConfiguration shop;
    private FileConfiguration kits;
    private FileConfiguration events;
    private FileConfiguration punishments;
    private FileConfiguration screenshare;
    private FileConfiguration killstreaks;

    private File configFile;
    private File messagesFile;
    private File guiFile;
    private File economyFile;
    private File shopFile;
    private File kitsFile;
    private File eventsFile;
    private File punishmentsFile;
    private File screenshareFile;
    private File killstreaksFile;

    public ConfigManager(UprisingCore plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        createDirectories();
        loadAll();
    }

    private void createDirectories() {
        new File(plugin.getDataFolder(), "playerdata").mkdirs();
        new File(plugin.getDataFolder(), "events").mkdirs();
        new File(plugin.getDataFolder(), "backups").mkdirs();
    }

    public void loadAll() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        config = plugin.getConfig();

        messages   = loadOrCreate("messages.yml");
        gui        = loadOrCreate("gui.yml");
        economy    = loadOrCreate("economy.yml");
        shop       = loadOrCreate("shop.yml");
        kits       = loadOrCreate("kits.yml");
        events     = loadOrCreate("events.yml");
        punishments = loadOrCreate("punishments.yml");
        screenshare = loadOrCreate("screenshare.yml");
        killstreaks = loadOrCreate("killstreaks.yml");

        messagesFile   = new File(plugin.getDataFolder(), "messages.yml");
        guiFile        = new File(plugin.getDataFolder(), "gui.yml");
        economyFile    = new File(plugin.getDataFolder(), "economy.yml");
        shopFile       = new File(plugin.getDataFolder(), "shop.yml");
        kitsFile       = new File(plugin.getDataFolder(), "kits.yml");
        eventsFile     = new File(plugin.getDataFolder(), "events.yml");
        punishmentsFile = new File(plugin.getDataFolder(), "punishments.yml");
        screenshareFile = new File(plugin.getDataFolder(), "screenshare.yml");
        killstreaksFile = new File(plugin.getDataFolder(), "killstreaks.yml");
    }

    private FileConfiguration loadOrCreate(String fileName) {
        File file = new File(plugin.getDataFolder(), fileName);
        if (!file.exists()) {
            plugin.saveResource(fileName, false);
        }
        return YamlConfiguration.loadConfiguration(file);
    }

    /** Reload a specific config file from disk */
    public void reload(String fileName) {
        File file = new File(plugin.getDataFolder(), fileName);
        switch (fileName) {
            case "messages.yml"    -> messages    = YamlConfiguration.loadConfiguration(file);
            case "gui.yml"         -> gui         = YamlConfiguration.loadConfiguration(file);
            case "economy.yml"     -> economy     = YamlConfiguration.loadConfiguration(file);
            case "shop.yml"        -> shop        = YamlConfiguration.loadConfiguration(file);
            case "kits.yml"        -> kits        = YamlConfiguration.loadConfiguration(file);
            case "events.yml"      -> events      = YamlConfiguration.loadConfiguration(file);
            case "punishments.yml" -> punishments = YamlConfiguration.loadConfiguration(file);
            case "screenshare.yml" -> screenshare = YamlConfiguration.loadConfiguration(file);
            case "killstreaks.yml" -> killstreaks = YamlConfiguration.loadConfiguration(file);
        }
    }

    /** Save a config to disk */
    public void saveConfig(String fileName, FileConfiguration cfg) {
        try {
            File file = new File(plugin.getDataFolder(), fileName);
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save " + fileName, e);
        }
    }

    public void saveShop()       { saveConfig("shop.yml", shop); }
    public void saveKits()       { saveConfig("kits.yml", kits); }
    public void saveEvents()     { saveConfig("events.yml", events); }
    public void savePunishments(){ saveConfig("punishments.yml", punishments); }
    public void saveScreenshare(){ saveConfig("screenshare.yml", screenshare); }

    // ==================== Message Helpers ====================

    /** Get a message from messages.yml with the prefix applied */
    public String getMessage(String key) {
        String prefix = messages.getString("prefix", "<dark_gray>[<red>UprisingCore<dark_gray>] <reset>");
        String msg = messages.getString(key, "<red>Missing message: " + key);
        return prefix + msg;
    }

    /** Get a message without prefix */
    public String getRawMessage(String key) {
        return messages.getString(key, "<red>Missing message: " + key);
    }

    /** Get a message and replace placeholders */
    public String getMessage(String key, String... replacements) {
        String msg = getMessage(key);
        for (int i = 0; i < replacements.length - 1; i += 2) {
            msg = msg.replace(replacements[i], replacements[i + 1]);
        }
        return msg;
    }

    // ==================== Getters ====================

    public FileConfiguration getConfig()       { return config; }
    public FileConfiguration getMessages()     { return messages; }
    public FileConfiguration getGui()          { return gui; }
    public FileConfiguration getEconomy()      { return economy; }
    public FileConfiguration getShop()         { return shop; }
    public FileConfiguration getKits()         { return kits; }
    public FileConfiguration getEvents()       { return events; }
    public FileConfiguration getPunishments()  { return punishments; }
    public FileConfiguration getScreenshare()  { return screenshare; }
    public FileConfiguration getKillstreaks()  { return killstreaks; }
}
