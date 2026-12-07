package com.uprisingmc.core.staff;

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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Persistent administration tools: warnings, notes, applications, audit, maintenance and staff console. */
public final class AdminManager implements CommandExecutor, TabCompleter, Listener {
    private static final String TITLE = ChatColor.DARK_RED + "UprisingCore | Admin Console";
    private final UprisingCore plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Set<String> blockedWords = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> chatInput = new ConcurrentHashMap<>();

    public AdminManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "administration.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
        blockedWords.addAll(data.getStringList("chat-filter.blocked-words"));
    }

    public void register() {
        String[] names = {"ucadmin", "broadcast", "maintenance", "warn", "staffnote", "audit", "staffapply"};
        for (String name : names) {
            PluginCommand command = plugin.getCommand(name);
            if (command == null) { plugin.getLogger().warning("Missing admin command in plugin.yml: " + name); continue; }
            command.setExecutor(this);
            command.setTabCompleter(this);
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        // Daily plugin-data snapshots; first automatic snapshot after five minutes.
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::createAutomaticBackup, 20L * 60L * 5L, 20L * 60L * 60L * 24L);
    }

    private void save() {
        try { data.save(file); }
        catch (IOException ex) { plugin.getLogger().severe("Could not save administration.yml: " + ex.getMessage()); }
    }
    private void tell(CommandSender sender, String message) {
        sender.sendMessage(ChatColor.DARK_GRAY + "[" + ChatColor.RED + "Uprising" + ChatColor.DARK_GRAY + "] " + ChatColor.GRAY + message);
    }
    private boolean staff(CommandSender sender, String permission) {
        if (sender.hasPermission(permission) || sender.hasPermission("uprisingcore.admin")) return true;
        tell(sender, "You do not have permission."); return false;
    }
    private void audit(String actor, String action, String detail) {
        String key = "audit.entries";
        List<String> entries = data.getStringList(key);
        String row = System.currentTimeMillis() + " | " + actor + " | " + action + " | " + detail;
        entries.add(row);
        if (entries.size() > 500) entries = new ArrayList<>(entries.subList(entries.size() - 500, entries.size()));
        data.set(key, entries); save();
    }
    private ItemStack item(Material material, String name, String... lore) {
        ItemStack stack = new ItemStack(material); ItemMeta meta = stack.getItemMeta();
        meta.setDisplayName(name); meta.setLore(Arrays.asList(lore)); stack.setItemMeta(meta); return stack;
    }
    private void open(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, TITLE);
        inv.setItem(10, item(Material.BOOK, ChatColor.YELLOW + "Reports", ChatColor.GRAY + "Open report queue", ChatColor.DARK_GRAY + "Uses existing /report system"));
        inv.setItem(11, item(Material.PLAYER_HEAD, ChatColor.AQUA + "Online Staff & Players", ChatColor.GRAY + "Online: " + Bukkit.getOnlinePlayers().size()));
        inv.setItem(12, item(Material.PAPER, ChatColor.GOLD + "Staff Applications", ChatColor.GRAY + "View pending applications"));
        inv.setItem(13, item(Material.WRITABLE_BOOK, ChatColor.GREEN + "Warnings", ChatColor.GRAY + "Manage warnings with /warn"));
        inv.setItem(14, item(Material.NAME_TAG, ChatColor.LIGHT_PURPLE + "Staff Notes", ChatColor.GRAY + "Manage notes with /staffnote"));
        inv.setItem(15, item(Material.REPEATER, ChatColor.RED + "Maintenance Mode", ChatColor.GRAY + "Currently: " + (data.getBoolean("maintenance.enabled") ? "ON" : "OFF"), ChatColor.DARK_GRAY + "Click to toggle"));
        inv.setItem(16, item(Material.BELL, ChatColor.AQUA + "Broadcast", ChatColor.GRAY + "Click to enter a server announcement"));
        double tps = Bukkit.getTPS()[0];
        inv.setItem(19, item(Material.GOLD_INGOT, ChatColor.GOLD + "Server Analytics", ChatColor.GRAY + "Online: " + Bukkit.getOnlinePlayers().size(), ChatColor.GRAY + "Max players: " + Bukkit.getMaxPlayers(), ChatColor.GRAY + "TPS (1m): " + String.format(Locale.US, "%.2f", tps)));
        inv.setItem(20, item(Material.CHEST, ChatColor.GREEN + "Create Backup", ChatColor.GRAY + "Create a compressed plugin-data backup"));
        inv.setItem(21, item(Material.SHIELD, ChatColor.RED + "Punishment Tools", ChatColor.GRAY + "Use /ban, /tempban, /kick and /unban"));
        inv.setItem(22, item(Material.HOPPER, ChatColor.YELLOW + "Chat Filter", ChatColor.GRAY + "Toggle configurable blocked-word filter"));
        inv.setItem(23, item(Material.COMMAND_BLOCK, ChatColor.DARK_AQUA + "Audit Log", ChatColor.GRAY + "View recent staff actions"));
        inv.setItem(24, item(Material.ENDER_CHEST, ChatColor.DARK_PURPLE + "Gameplay Administration", ChatColor.GRAY + "Crates: /crate", ChatColor.GRAY + "Pass: /pass admin", ChatColor.GRAY + "Missions: /missions"));
        inv.setItem(31, item(Material.BARRIER, ChatColor.RED + "Close", ChatColor.GRAY + "Close this menu"));
        player.openInventory(inv);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        switch (name) {
            case "ucadmin" -> {
                if (!(sender instanceof Player p)) { tell(sender, "This menu can only be opened in-game."); return true; }
                if (!staff(sender, "uprisingcore.admin")) return true;
                open(p); audit(sender.getName(), "OPEN_ADMIN", "Opened admin console"); return true;
            }
            case "broadcast" -> {
                if (!staff(sender, "uprisingcore.broadcast")) return true;
                if (args.length == 0) { tell(sender, "Usage: /broadcast <message>"); return true; }
                String message = ChatColor.translateAlternateColorCodes('&', String.join(" ", args));
                Bukkit.broadcastMessage(ChatColor.DARK_GRAY + "[" + ChatColor.RED + "Uprising" + ChatColor.DARK_GRAY + "] " + ChatColor.RESET + message);
                audit(sender.getName(), "BROADCAST", message); return true;
            }
            case "maintenance" -> {
                if (!staff(sender, "uprisingcore.maintenance")) return true;
                boolean enabled = args.length > 0 ? args[0].equalsIgnoreCase("on") : !data.getBoolean("maintenance.enabled");
                if (args.length > 0 && !args[0].equalsIgnoreCase("on") && !args[0].equalsIgnoreCase("off")) { tell(sender, "Usage: /maintenance <on|off>"); return true; }
                data.set("maintenance.enabled", enabled); data.set("maintenance.message", data.getString("maintenance.message", "Server is undergoing maintenance.")); save();
                tell(sender, "Maintenance mode " + (enabled ? "enabled" : "disabled") + ".");
                audit(sender.getName(), "MAINTENANCE", enabled ? "enabled" : "disabled"); return true;
            }
            case "warn" -> {
                if (!staff(sender, "uprisingcore.warn")) return true;
                if (args.length < 2) { tell(sender, "Usage: /warn <player> <reason>"); return true; }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
                if (args.length == 2 && args[1].equalsIgnoreCase("list")) { List<String> rows = data.getStringList("warnings." + target.getUniqueId()); tell(sender, "Warnings for " + target.getName() + ": " + rows.size()); for (String row : rows) tell(sender, row); return true; }
                if (!target.hasPlayedBefore() && !target.isOnline()) { tell(sender, "That player has never joined."); return true; }
                String path = "warnings." + target.getUniqueId();
                List<String> warnings = data.getStringList(path);
                String reason = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                warnings.add(System.currentTimeMillis() + " | " + sender.getName() + " | " + reason);
                data.set(path, warnings); save();
                if (target.isOnline()) tell(target.getPlayer(), "You have received a staff warning: " + reason);
                tell(sender, "Warning recorded for " + target.getName() + ". Total warnings: " + warnings.size());
                audit(sender.getName(), "WARN", target.getName() + ": " + reason); return true;
            }
            case "staffnote" -> {
                if (!staff(sender, "uprisingcore.staff.notes")) return true;
                if (args.length < 2) { tell(sender, "Usage: /staffnote <player> <note>"); return true; }
                OfflinePlayer target = Bukkit.getOfflinePlayer(args[0]);
                String path = "notes." + target.getUniqueId();
                List<String> notes = data.getStringList(path);
                if (args.length == 2 && args[1].equalsIgnoreCase("list")) { tell(sender, "Staff notes for " + target.getName() + ": " + notes.size()); for (String row : notes) tell(sender, row); return true; }
                String note = System.currentTimeMillis() + " | " + sender.getName() + " | " + String.join(" ", Arrays.copyOfRange(args, 1, args.length));
                notes.add(note); data.set(path, notes); save(); tell(sender, "Staff note saved for " + target.getName() + ".");
                audit(sender.getName(), "STAFF_NOTE", target.getName() + ": " + note); return true;
            }
            case "audit" -> {
                if (!staff(sender, "uprisingcore.audit")) return true;
                List<String> rows = data.getStringList("audit.entries"); tell(sender, "Recent audit entries (newest first):");
                for (int i = rows.size() - 1, shown = 0; i >= 0 && shown < 15; i--, shown++) tell(sender, rows.get(i));
                return true;
            }
            case "staffapply" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only."); return true; }
                if (args.length == 0) { tell(sender, "Usage: /staffapply <why you want to join staff>"); return true; }
                String application = String.join(" ", args);
                if (application.length() < 20 || application.length() > 500) { tell(sender, "Applications must be 20-500 characters."); return true; }
                data.set("applications." + p.getUniqueId() + ".name", p.getName());
                data.set("applications." + p.getUniqueId() + ".text", application);
                data.set("applications." + p.getUniqueId() + ".submitted", System.currentTimeMillis());
                data.set("applications." + p.getUniqueId() + ".status", "PENDING"); save();
                tell(p, "Your staff application has been submitted.");
                for (Player staff : Bukkit.getOnlinePlayers()) if (staff.hasPermission("uprisingcore.applications")) tell(staff, "New staff application from " + p.getName() + ". Use /ucadmin to review.");
                return true;
            }
        }
        return false;
    }

    @EventHandler public void onMenuClick(InventoryClickEvent event) {
        if (!TITLE.equals(event.getView().getTitle())) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player p)) return;
        switch (event.getRawSlot()) {
            case 10 -> {
                p.closeInventory();
                File reportsFile = new File(plugin.getDataFolder(), "features.yml");
                YamlConfiguration reports = YamlConfiguration.loadConfiguration(reportsFile);
                tell(p, "Open reports:"); int shown = 0;
                if (reports.isConfigurationSection("reports.entries")) for (String id : Objects.requireNonNull(reports.getConfigurationSection("reports.entries")).getKeys(false)) {
                    String base = "reports.entries." + id;
                    if (!"OPEN".equalsIgnoreCase(reports.getString(base + ".status", "OPEN"))) continue;
                    tell(p, "#" + id + " | " + reports.getString(base + ".reporter-name", "Unknown") + " → " + reports.getString(base + ".target", "Unknown") + " | " + reports.getString(base + ".reason", "")); shown++;
                }
                if (shown == 0) tell(p, "There are no open reports.");
                tell(p, "Close a report with /report close <id>.");
            }
            case 11 -> { p.closeInventory(); tell(p, "Online players and staff:"); for (Player online : Bukkit.getOnlinePlayers()) tell(p, online.getName() + (online.hasPermission("uprisingcore.admin") ? " [ADMIN]" : online.hasPermission("uprisingcore.staffchat") ? " [STAFF]" : "")); }
            case 12 -> {
                if (!p.hasPermission("uprisingcore.applications") && !p.hasPermission("uprisingcore.admin")) { tell(p, "You cannot review applications."); break; }
                p.closeInventory(); tell(p, "Pending staff applications:");
                if (!data.isConfigurationSection("applications")) { tell(p, "None."); break; }
                for (String id : Objects.requireNonNull(data.getConfigurationSection("applications")).getKeys(false)) {
                    String base = "applications." + id;
                    if ("PENDING".equalsIgnoreCase(data.getString(base + ".status"))) tell(p, data.getString(base + ".name", id) + " [" + id + "]: " + data.getString(base + ".text", ""));
                }
            }
            case 13 -> { p.closeInventory(); tell(p, "Use /warn <player> <reason> to record a persistent warning."); }
            case 14 -> { p.closeInventory(); tell(p, "Use /staffnote <player> <note> to save an internal staff note."); }
            case 15 -> { p.closeInventory(); p.performCommand("maintenance"); }
            case 16 -> { p.closeInventory(); chatInput.put(p.getUniqueId(), "broadcast"); tell(p, "Type the announcement in chat. Type cancel to stop."); }
            case 20 -> createBackup(p);
            case 22 -> { boolean enabled = !data.getBoolean("chat-filter.enabled", true); data.set("chat-filter.enabled", enabled); save(); tell(p, "Chat filter " + (enabled ? "enabled" : "disabled") + "."); audit(p.getName(), "CHAT_FILTER", String.valueOf(enabled)); }
            case 23 -> { p.closeInventory(); p.performCommand("audit"); }
            case 31 -> p.closeInventory();
            default -> { }
        }
    }

    private void createBackup(Player player) {
        File folder = new File(plugin.getDataFolder(), "backups");
        if (!folder.exists() && !folder.mkdirs()) { tell(player, "Could not create backup directory."); return; }
        File target = backupTarget(folder);
        tell(player, "Backup started. It will be saved to " + target.getName() + ".");
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try { writeBackup(folder, target); Bukkit.getScheduler().runTask(plugin, () -> { tell(player, "Backup completed: " + target.getName()); audit(player.getName(), "BACKUP", target.getName()); }); }
            catch (IOException ex) { plugin.getLogger().warning("Backup failed: " + ex.getMessage()); Bukkit.getScheduler().runTask(plugin, () -> tell(player, "Backup failed. Check console.")); }
        });
    }
    private File backupTarget(File folder) { return new File(folder, "uprisingcore-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".zip"); }
    private void createAutomaticBackup() {
        File folder = new File(plugin.getDataFolder(), "backups");
        if (!folder.exists() && !folder.mkdirs()) { plugin.getLogger().warning("Could not create automatic backup directory."); return; }
        File target = backupTarget(folder);
        try { writeBackup(folder, target); plugin.getLogger().info("Automatic backup completed: " + target.getName()); }
        catch (IOException ex) { plugin.getLogger().warning("Automatic backup failed: " + ex.getMessage()); }
    }
    private void writeBackup(File folder, File target) throws IOException {
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(target))) {
            File[] files = plugin.getDataFolder().listFiles();
            if (files != null) for (File f : files) if (!f.equals(folder)) addToZip(zip, f, f.getName());
        }
    }
    private void addToZip(java.util.zip.ZipOutputStream zip, File file, String name) throws IOException {
        if (file.isDirectory()) { File[] children = file.listFiles(); if (children != null) for (File child : children) addToZip(zip, child, name + "/" + child.getName()); return; }
        zip.putNextEntry(new java.util.zip.ZipEntry(name)); try (java.io.FileInputStream in = new java.io.FileInputStream(file)) { in.transferTo(zip); } zip.closeEntry();
    }

    @EventHandler public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String pending = chatInput.remove(player.getUniqueId());
        if (pending != null) {
            event.setCancelled(true);
            if (event.getMessage().equalsIgnoreCase("cancel")) { tell(player, "Cancelled."); return; }
            Bukkit.getScheduler().runTask(plugin, () -> player.performCommand("broadcast " + event.getMessage().replace("\n", " ")));
            return;
        }
        if (!data.getBoolean("chat-filter.enabled", true) || player.hasPermission("uprisingcore.chatfilter.bypass")) return;
        String lower = event.getMessage().toLowerCase(Locale.ROOT);
        for (String word : blockedWords) if (!word.isBlank() && lower.contains(word.toLowerCase(Locale.ROOT))) {
            event.setCancelled(true); Bukkit.getScheduler().runTask(plugin, () -> tell(player, "Your message was blocked by the chat filter."));
            Bukkit.getScheduler().runTask(plugin, () -> audit(player.getName(), "CHAT_FILTER_BLOCK", "Matched configured blocked word")); return;
        }
    }
    @EventHandler public void onLogin(PlayerLoginEvent event) {
        if (data.getBoolean("maintenance.enabled") && !event.getPlayer().hasPermission("uprisingcore.maintenance.bypass")) {
            event.disallow(PlayerLoginEvent.Result.KICK_OTHER, ChatColor.RED + data.getString("maintenance.message", "Server is undergoing maintenance."));
        }
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1 && command.getName().equalsIgnoreCase("maintenance")) return List.of("on", "off");
        if (args.length == 1 && Set.of("warn", "staffnote").contains(command.getName().toLowerCase(Locale.ROOT))) {
            String prefix = args[0].toLowerCase(Locale.ROOT); List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) names.add(p.getName()); return names;
        }
        return Collections.emptyList();
    }
}
