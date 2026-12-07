package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Staff-facing persistent features: player reports (/report) and the admin panel (/ucadmin).
 * NOTE: /pay, /bounty, /daily, /profile and /leaderboard moved to the gameplay systems
 * (PayCommand, BountyManager, DailyManager, ProfileManager, LeaderboardManager); their old data in features.yml is imported
 * automatically and left untouched.
 */
public final class CoreFeatures implements CommandExecutor, TabCompleter, Listener {
    private final UprisingCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, Long> lastDaily = new HashMap<>();
    private final Map<UUID, UUID> pendingBountyClaims = new HashMap<>();
    private static final String ADMIN_TITLE = ChatColor.DARK_RED + "UprisingCore Admin";

    public CoreFeatures(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "features.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        if (data.isConfigurationSection("daily")) {
            for (String key : Objects.requireNonNull(data.getConfigurationSection("daily")).getKeys(false)) {
                try { lastDaily.put(UUID.fromString(key), data.getLong("daily." + key)); }
                catch (IllegalArgumentException ignored) { }
            }
        }
    }

    public void register() {
        String[] commands = {"report", "ucadmin"};
        for (String name : commands) {
            PluginCommand command = plugin.getCommand(name);
            if (command != null) { command.setExecutor(this); command.setTabCompleter(this); }
            else plugin.getLogger().warning("Command '" + name + "' is missing from plugin.yml");
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private void history(UUID uuid, String type, double amount, String detail) {
        String base = "coin-history." + uuid;
        List<Map<?, ?>> old = data.getMapList(base);
        List<Map<String, Object>> entries = new ArrayList<>();
        for (Map<?, ?> row : old) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : row.entrySet()) copy.put(String.valueOf(e.getKey()), e.getValue());
            entries.add(copy);
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("time", System.currentTimeMillis()); row.put("type", type); row.put("amount", amount); row.put("detail", detail);
        entries.add(row);
        if (entries.size() > 100) entries = new ArrayList<>(entries.subList(entries.size() - 100, entries.size()));
        data.set(base, entries);
    }

    private void save() {
        try { data.save(file); }
        catch (IOException e) { plugin.getLogger().severe("Could not save features.yml: " + e.getMessage()); }
    }

    private void msg(CommandSender sender, String text) {
        sender.sendMessage(ChatColor.DARK_GRAY + "[" + ChatColor.RED + "Uprising" + ChatColor.DARK_GRAY + "] " + ChatColor.GRAY + text);
    }

    private UUID findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
        return offline == null ? null : offline.getUniqueId();
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "report" -> {
                if (args.length == 2 && args[0].equalsIgnoreCase("close")) {
                    if (!sender.hasPermission("uprisingcore.report.review")) { msg(sender, "You do not have permission to review reports."); return true; }
                    int reportId;
                    try { reportId = Integer.parseInt(args[1]); } catch (NumberFormatException ex) { msg(sender, "Report ID must be a number."); return true; }
                    String reportPath = "reports.entries." + reportId;
                    if (!data.contains(reportPath)) { msg(sender, "Report not found."); return true; }
                    data.set(reportPath + ".status", "CLOSED"); data.set(reportPath + ".reviewed-by", sender.getName());
                    data.set(reportPath + ".reviewed-at", System.currentTimeMillis()); save();
                    msg(sender, "Report #" + reportId + " marked as closed."); return true;
                }
                if (!(sender instanceof Player p)) { msg(sender, "Only players can submit reports."); return true; }
                if (args.length < 2) { msg(p, "Usage: /report <player> <reason> | /report close <id> (staff)"); return true; }
                String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                if (reason.length() < 4 || reason.length() > 180) { msg(p, "Your reason must be 4–180 characters."); return true; }
                int id = data.getInt("reports.next-id", 1);
                String base = "reports.entries." + id;
                data.set(base + ".reporter", p.getUniqueId().toString()); data.set(base + ".reporter-name", p.getName());
                data.set(base + ".target", args[0]); data.set(base + ".reason", reason); data.set(base + ".created", System.currentTimeMillis());
                data.set(base + ".status", "OPEN"); data.set("reports.next-id", id + 1); save();
                msg(p, "Report #" + id + " submitted. Staff can review it.");
                for (Player staff : Bukkit.getOnlinePlayers()) if (staff.hasPermission("uprisingcore.report.review")) msg(staff, "New report #" + id + " against " + args[0] + ": " + reason);
                return true;
            }
            case "ucadmin" -> {
                if (!(sender instanceof Player p)) { msg(sender, "This menu can only be opened in-game."); return true; }
                if (!p.hasPermission("uprisingcore.admin")) { msg(p, "You do not have permission."); return true; }
                openAdmin(p); return true;
            }
        }
        return false;
    }

    private void openAdmin(Player p) {
        Inventory inv = Bukkit.createInventory(null, 27, ADMIN_TITLE);
        int openReports = 0;
        if (data.isConfigurationSection("reports.entries")) {
            for (String id : Objects.requireNonNull(data.getConfigurationSection("reports.entries")).getKeys(false))
                if ("OPEN".equalsIgnoreCase(data.getString("reports.entries." + id + ".status", "OPEN"))) openReports++;
        }
        inv.setItem(10, item(Material.BOOK, ChatColor.YELLOW + "Open Reports", "Unreviewed reports: " + openReports));
        inv.setItem(12, item(Material.GOLD_INGOT, ChatColor.GOLD + "Server Analytics", "Online players: " + Bukkit.getOnlinePlayers().size()));
        inv.setItem(14, item(Material.CLOCK, ChatColor.AQUA + "Save Player Data", "Flush cached player data to disk"));
        inv.setItem(16, item(Material.REDSTONE, ChatColor.GREEN + "Reload Config", "Reload UprisingCore configuration"));
        p.openInventory(inv);
    }

    private ItemStack item(Material material, String name, String lore) {
        ItemStack stack = new ItemStack(material); ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(name); meta.setLore(List.of(ChatColor.GRAY + lore)); stack.setItemMeta(meta); return stack;
    }

    @EventHandler public void onAdminClick(InventoryClickEvent event) {
        if (!ADMIN_TITLE.equals(event.getView().getTitle())) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p) || event.getCurrentItem() == null) return;
        switch (event.getRawSlot()) {
            case 10 -> {
                p.closeInventory(); msg(p, "Open reports:");
                if (!data.isConfigurationSection("reports.entries")) { msg(p, "There are no reports yet."); break; }
                int shown = 0;
                for (String id : Objects.requireNonNull(data.getConfigurationSection("reports.entries")).getKeys(false)) {
                    String base = "reports.entries." + id;
                    if (!"OPEN".equalsIgnoreCase(data.getString(base + ".status", "OPEN"))) continue;
                    msg(p, "#" + id + " | " + data.getString(base + ".reporter-name", "Unknown") + " → " + data.getString(base + ".target", "Unknown") + " | " + data.getString(base + ".reason", "No reason"));
                    shown++;
                }
                if (shown == 0) msg(p, "There are no open reports.");
            }
            case 12 -> { p.closeInventory(); msg(p, "Online: " + Bukkit.getOnlinePlayers().size() + " | Known players: " + plugin.getPlayerDataManager().getTopByCoins(Integer.MAX_VALUE).size()); msg(p, "Coin multiplier: " + plugin.getEconomyManager().getCoinMultiplier() + "x"); }
            case 14 -> { p.closeInventory(); plugin.getPlayerDataManager().saveAll(); msg(p, "Cached player data saved."); }
            case 16 -> { p.closeInventory(); plugin.reload(); msg(p, "UprisingCore configuration reloaded."); }
        }
    }

    private double parseAmount(String input) { try { return Double.parseDouble(input); } catch (NumberFormatException e) { return -1; } }
    private boolean validAmount(double amount) { return Double.isFinite(amount) && amount > 0 && amount == Math.floor(amount) && amount <= 1_000_000_000; }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && Set.of("pay", "bounty", "profile").contains(command.getName().toLowerCase(Locale.ROOT))) {
            String prefix = args[0].toLowerCase(Locale.ROOT); List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) names.add(p.getName());
            return names;
        }
        if (args.length == 1 && command.getName().equalsIgnoreCase("leaderboard")) return List.of("coins", "kills");
        return Collections.emptyList();
    }
}
