package com.uprisingmc.core;

import com.uprisingmc.core.commands.MainCommand;
import com.uprisingmc.core.commands.ClearCommand;
import com.uprisingmc.core.afk.AfkCommand;
import com.uprisingmc.core.afk.AfkManager;
import com.uprisingmc.core.economy.CoinsCommand;
import com.uprisingmc.core.economy.CoinsEconomy;
import com.uprisingmc.core.economy.EconomyManager;
import com.uprisingmc.core.events.EventManager;
import com.uprisingmc.core.events.EventScheduler;
import com.uprisingmc.core.gui.GUIListener;
import com.uprisingmc.core.killstreak.KillstreakManager;
import com.uprisingmc.core.kits.KitsCommand;
import com.uprisingmc.core.kits.KitManager;
import com.uprisingmc.core.placeholders.UprisingPlaceholders;
import com.uprisingmc.core.player.PlayerDataManager;
import com.uprisingmc.core.player.PlayerListener;
import com.uprisingmc.core.punishment.BanCommand;
import com.uprisingmc.core.punishment.PunishmentManager;
import com.uprisingmc.core.screenshare.SSCommand;
import com.uprisingmc.core.screenshare.ScreenShareManager;
import com.uprisingmc.core.shop.ShopCommand;
import com.uprisingmc.core.shop.ShopManager;
import com.uprisingmc.core.scoreboard.ScoreboardManager;
import com.uprisingmc.core.scoreboard.ScoreboardCommand;
import com.uprisingmc.core.weaponshop.WeaponShopManager;
import com.uprisingmc.core.weaponshop.WeaponShopCommand;
import com.uprisingmc.core.staff.CombatManager;
import com.uprisingmc.core.staff.StaffManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

public class UprisingCore extends JavaPlugin {

    private static UprisingCore instance;

    // Managers
    private ConfigManager configManager;
    private PlayerDataManager playerDataManager;
    private EconomyManager economyManager;
    private PunishmentManager punishmentManager;
    private ScreenShareManager screenShareManager;
    private KitManager kitManager;
    private ShopManager shopManager;
    private EventManager eventManager;
    private EventScheduler eventScheduler;
    private KillstreakManager killstreakManager;
    private StaffManager staffManager;
    private CombatManager combatManager;
    private AfkManager afkManager;
    private ScoreboardManager scoreboardManager;
    private WeaponShopManager weaponShopManager;

    @Override
    public void onEnable() {
        instance = this;
        getLogger().info("============================================");
        getLogger().info("   UprisingCore v" + getDescription().getVersion());
        getLogger().info("   Christmas-Themed SMP Core Plugin");
        getLogger().info("============================================");

        // 1. Load configurations first
        configManager = new ConfigManager(this);

        // 2. Core player data (everything depends on this)
        playerDataManager = new PlayerDataManager(this);

        // 3. Economy (depends on playerDataManager)
        economyManager = new EconomyManager(this, playerDataManager);

        // 4. Punishment system (depends on configManager)
        punishmentManager = new PunishmentManager(this);

        // 5. Screen share (depends on punishmentManager)
        screenShareManager = new ScreenShareManager(this);

        // 6. Kits (depends on economyManager)
        kitManager = new KitManager(this);

        // 7. Shop (depends on economyManager)
        shopManager = new ShopManager(this);

        // 8. Events (depends on economyManager)
        eventManager = new EventManager(this);
        eventScheduler = new EventScheduler(this, eventManager);

        // 9. Killstreak (depends on economyManager, eventManager)
        killstreakManager = new KillstreakManager(this);

        // 10. AFK rewards and configured AFK destination
        afkManager = new AfkManager(this);
        scoreboardManager = new ScoreboardManager(this);
        weaponShopManager = new WeaponShopManager(this);

        // 11. Staff systems
        staffManager = new StaffManager(this);
        combatManager = new CombatManager(this);

        // Register Vault economy service
        setupVaultEconomy();

        // Register all event listeners
        registerListeners();

        // Register all commands
        registerCommands();

        // Hook PlaceholderAPI if present
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new UprisingPlaceholders(this).register();
            getLogger().info("[UprisingCore] PlaceholderAPI hooked successfully!");
        }

        // Start automatic event scheduler
        if (configManager.getEvents().getBoolean("scheduler.enabled", true)) {
            eventScheduler.start();
        }

        getLogger().info("[UprisingCore] Plugin enabled successfully! 🎄");
    }

    @Override
    public void onDisable() {
        // Save all online player data synchronously
        if (playerDataManager != null) {
            playerDataManager.saveAll();
        }

        if (afkManager != null) afkManager.shutdown();

        // Stop event scheduler
        if (eventScheduler != null) {
            eventScheduler.stop();
        }

        // Stop any running events cleanly
        if (eventManager != null) {
            eventManager.stopCurrentEvent();
        }

        // End all active screen share sessions
        if (screenShareManager != null) {
            screenShareManager.endAllSessions();
        }

        getLogger().info("[UprisingCore] Plugin disabled. Goodbye! 🎄");
    }

    private void setupVaultEconomy() {
        if (getServer().getPluginManager().isPluginEnabled("Vault")) {
            CoinsEconomy coinsEconomy = new CoinsEconomy(this);
            getServer().getServicesManager().register(
                Economy.class, coinsEconomy, this, ServicePriority.Highest
            );
            getLogger().info("[UprisingCore] Vault economy registered!");
        } else {
            getLogger().warning("[UprisingCore] Vault not found! Economy features will be limited.");
        }
    }

    private void registerListeners() {
        var pm = getServer().getPluginManager();
        pm.registerEvents(new PlayerListener(this), this);
        pm.registerEvents(new GUIListener(this), this);
        pm.registerEvents(killstreakManager, this);
        pm.registerEvents(screenShareManager, this);
        pm.registerEvents(combatManager, this);
        pm.registerEvents(staffManager, this);
        pm.registerEvents(eventManager, this);
        pm.registerEvents(scoreboardManager, this);
    }

    private void registerCommands() {
        // Main /uprisingcore command
        MainCommand mainCmd = new MainCommand(this);
        getCommand("uprisingcore").setExecutor(mainCmd);
        getCommand("uprisingcore").setTabCompleter(mainCmd);

        // /coins command
        CoinsCommand coinsCmd = new CoinsCommand(this);
        getCommand("coins").setExecutor(coinsCmd);
        getCommand("coins").setTabCompleter(coinsCmd);

        // /kits and /kit commands
        KitsCommand kitsCmd = new KitsCommand(this);
        getCommand("kits").setExecutor(kitsCmd);
        getCommand("kits").setTabCompleter(kitsCmd);
        getCommand("kit").setExecutor(kitsCmd);
        getCommand("kit").setTabCompleter(kitsCmd);

        // /shop command
        ShopCommand shopCmd = new ShopCommand(this);
        getCommand("shop").setExecutor(shopCmd);
        getCommand("shop").setTabCompleter(shopCmd);

        // Ban commands
        BanCommand banCmd = new BanCommand(this);
        getCommand("ban").setExecutor(banCmd);
        getCommand("ban").setTabCompleter(banCmd);
        getCommand("tempban").setExecutor(banCmd);
        getCommand("tempban").setTabCompleter(banCmd);
        getCommand("unban").setExecutor(banCmd);
        getCommand("unban").setTabCompleter(banCmd);
        getCommand("kick").setExecutor(banCmd);
        getCommand("kick").setTabCompleter(banCmd);

        // AFK and inventory commands
        AfkCommand afkCmd = new AfkCommand(this);
        getCommand("afk").setExecutor(afkCmd);
        getCommand("afk").setTabCompleter(afkCmd);
        ClearCommand clearCmd = new ClearCommand();
        getCommand("clear").setExecutor(clearCmd);
        getCommand("ucclear").setExecutor(clearCmd);

        WeaponShopCommand weaponShopCmd = new WeaponShopCommand(this);
        getCommand("weaponshop").setExecutor(weaponShopCmd);
        getCommand("weaponshop").setTabCompleter(weaponShopCmd);

        ScoreboardCommand scoreboardCmd = new ScoreboardCommand(this);
        getCommand("ucboard").setExecutor(scoreboardCmd);
        getCommand("ucboard").setTabCompleter(scoreboardCmd);

        // Screen share commands
        SSCommand ssCmd = new SSCommand(this);
        getCommand("ss").setExecutor(ssCmd);
        getCommand("ss").setTabCompleter(ssCmd);
        getCommand("ssgui").setExecutor(ssCmd);

        // Staff commands
        getCommand("freeze").setExecutor(staffManager);
        getCommand("freeze").setTabCompleter(staffManager);
        getCommand("vanish").setExecutor(staffManager);
        getCommand("vanish").setTabCompleter(staffManager);
        getCommand("staffchat").setExecutor(staffManager);
        getCommand("staffchat").setTabCompleter(staffManager);
    }

    public void reload() {
        configManager.loadAll();
        kitManager.reload();
        shopManager.reload();
        punishmentManager.reload();
        if (weaponShopManager != null) weaponShopManager.load();
        if (scoreboardManager != null) { scoreboardManager.load(); scoreboardManager.updateAll(); }
        getLogger().info("[UprisingCore] Configuration reloaded!");
    }

    // ==================== Getters ====================

    public static UprisingCore getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public PlayerDataManager getPlayerDataManager() { return playerDataManager; }
    public EconomyManager getEconomyManager() { return economyManager; }
    public PunishmentManager getPunishmentManager() { return punishmentManager; }
    public ScreenShareManager getScreenShareManager() { return screenShareManager; }
    public KitManager getKitManager() { return kitManager; }
    public ShopManager getShopManager() { return shopManager; }
    public EventManager getEventManager() { return eventManager; }
    public EventScheduler getEventScheduler() { return eventScheduler; }
    public KillstreakManager getKillstreakManager() { return killstreakManager; }
    public StaffManager getStaffManager() { return staffManager; }
    public CombatManager getCombatManager() { return combatManager; }
    public AfkManager getAfkManager() { return afkManager; }
    public ScoreboardManager getScoreboardManager() { return scoreboardManager; }
    public WeaponShopManager getWeaponShopManager() { return weaponShopManager; }
}
