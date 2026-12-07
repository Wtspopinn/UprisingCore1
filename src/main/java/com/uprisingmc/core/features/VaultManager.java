package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;

/**
 * Player vaults: <code>/pv [n]</code> (alias /vault). Extra item storage that persists across restarts.
 *
 * <ul>
 *   <li>Number of vaults = {@code vaults.default-count} + permission nodes {@code uprisingcore.vault.<n>} (highest wins) +
 *       bonus vault slots earned as rewards (pass/daily/crates...). Size = {@code vaults.rows} x 9.</li>
 *   <li><b>Anti-duplication:</b> a given vault exists as exactly ONE Inventory instance while anyone has it open (an admin viewing
 *       a player's vault shares the owner's instance), it is saved the moment the last viewer closes it, on quit, every few
 *       seconds while changed and on shutdown; saves are atomic file replacements. Restricted materials can be blocked, and
 *       vaults cannot be opened in combat or while trading.</li>
 * </ul>
 */
public final class VaultManager implements Listener, CommandExecutor, TabCompleter {

    /** Inventory holder identifying an open vault. */
    public static final class VaultHolder implements InventoryHolder {
        public final UUID owner;
        public final int index;
        Inventory inventory;
        boolean dirty;
        VaultHolder(UUID owner, int index) { this.owner = owner; this.index = index; }
        @Override public @NotNull Inventory getInventory() { return inventory; }
    }

    private final UprisingCore plugin;
    private final File dir;
    private final Map<String, VaultHolder> open = new HashMap<>();
    private final Map<UUID, YamlConfiguration> fileCache = new HashMap<>();

    public VaultManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.dir = new File(plugin.getDataFolder(), "vaults");
        dir.mkdirs();
        Bukkit.getScheduler().runTaskTimer(plugin, this::autosave, 100L, 100L);
    }

    private static String key(UUID owner, int index) { return owner + ":" + index; }
    private File file(UUID owner) { return new File(dir, owner + ".yml"); }

    private YamlConfiguration data(UUID owner) {
        return fileCache.computeIfAbsent(owner, o -> file(o).exists() ? YamlConfiguration.loadConfiguration(file(o)) : new YamlConfiguration());
    }

    private int rows() { return Math.max(1, Math.min(6, plugin.getGameplayConfig().main().getInt("vaults.rows", 6))); }

    /** Number of vaults a player may use. */
    public int vaultCount(UUID owner) {
        var cfg = plugin.getGameplayConfig().main();
        int max = Math.max(1, cfg.getInt("vaults.max", 10));
        int count = Math.max(0, cfg.getInt("vaults.default-count", 1));
        Player online = Bukkit.getPlayer(owner);
        if (online != null) for (int i = max; i >= 1; i--) if (online.hasPermission("uprisingcore.vault." + i)) { count = Math.max(count, i); break; }
        count += plugin.getFeatureStore().get(owner).bonusVaults;
        return Math.min(max, count);
    }

    // ==================== open / save ====================

    public boolean openVault(Player viewer, UUID owner, int index) {
        var cfg = plugin.getGameplayConfig().main();
        boolean own = owner.equals(viewer.getUniqueId());
        if (own ? !viewer.hasPermission("uprisingcore.vault.use") : !viewer.hasPermission("uprisingcore.vault.admin")) { Msg.err(viewer, "You do not have permission."); return false; }
        if (index < 1 || index > vaultCount(owner)) { Msg.err(viewer, "That vault is not available (" + vaultCount(owner) + " unlocked)."); return false; }
        if (plugin.getCombatManager().isTagged(viewer) && cfg.getBoolean("combat.block-vault", true)) { Msg.err(viewer, "You cannot open a vault while in combat."); return false; }
        if (plugin.getTradeManager() != null && plugin.getTradeManager().isTrading(viewer)) { Msg.err(viewer, "Finish your trade first."); return false; }
        VaultHolder holder = open.get(key(owner, index));
        if (holder == null) {
            holder = new VaultHolder(owner, index);
            String name = own ? "" : " (" + Optional.ofNullable(Bukkit.getOfflinePlayer(owner).getName()).orElse("?") + ")";
            holder.inventory = Bukkit.createInventory(holder, rows() * 9, Msg.mm("<dark_red><bold>VAULT #" + index + "<gray>" + Msg.esc(name)));
            ConfigurationSection s = data(owner).getConfigurationSection("vault." + index);
            if (s != null) for (String slot : s.getKeys(false)) {
                try {
                    int sl = Integer.parseInt(slot);
                    ItemStack it = ItemParser.decode(s.getString(slot));
                    if (it != null && sl >= 0 && sl < holder.inventory.getSize()) holder.inventory.setItem(sl, it);
                } catch (NumberFormatException ignored) { }
            }
            open.put(key(owner, index), holder);
        }
        viewer.openInventory(holder.inventory);
        return true;
    }

    private void save(VaultHolder h) {
        YamlConfiguration y = data(h.owner);
        y.set("vault." + h.index, null);
        ItemStack[] contents = h.inventory.getContents();
        for (int i = 0; i < contents.length; i++) {
            String enc = ItemParser.encode(contents[i]);
            if (enc != null) y.set("vault." + h.index + "." + i, enc);
        }
        plugin.getAsyncIO().write(file(h.owner), y.saveToString());
        h.dirty = false;
    }

    private void autosave() {
        for (VaultHolder h : open.values()) if (h.dirty) save(h);
    }

    public void shutdown() {
        for (VaultHolder h : new ArrayList<>(open.values())) {
            for (HumanEntity v : new ArrayList<>(h.inventory.getViewers())) v.closeInventory();
            save(h);
        }
        open.clear();
    }

    // ==================== listeners ====================

    private boolean blocked(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        for (String m : plugin.getGameplayConfig().main().getStringList("vaults.blocked-materials")) {
            Material mat = Material.matchMaterial(m);
            if (mat != null && mat == item.getType()) return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof VaultHolder holder)) return;
        if (!(event.getWhoClicked() instanceof Player p)) return;
        boolean own = holder.owner.equals(p.getUniqueId());
        if (!own && !p.hasPermission("uprisingcore.vault.admin")) { event.setCancelled(true); return; }
        boolean intoVault = false;
        if (event.getClickedInventory() == top) {
            if (blocked(event.getCursor())) intoVault = true;
            int hb = event.getHotbarButton();
            if (hb >= 0 && blocked(p.getInventory().getItem(hb))) intoVault = true;
            if (event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND && blocked(p.getInventory().getItemInOffHand())) intoVault = true;
        } else if (event.isShiftClick() && blocked(event.getCurrentItem())) {
            intoVault = true;
        }
        if (intoVault) { event.setCancelled(true); Msg.err(p, "That item cannot be stored in a vault."); return; }
        holder.dirty = true;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof VaultHolder holder)) return;
        if (blocked(event.getOldCursor())) {
            for (int raw : event.getRawSlots()) if (raw < top.getSize()) { event.setCancelled(true); return; }
        }
        holder.dirty = true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!(top.getHolder(false) instanceof VaultHolder holder)) return;
        save(holder);
        if (top.getViewers().size() <= 1) {            // the closing player is still listed
            open.remove(key(holder.owner, holder.index));
            // fileCache is intentionally never evicted: it always reflects the newest save even while an async write is still queued
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getOpenInventory().getTopInventory().getHolder(false) instanceof VaultHolder) event.getPlayer().closeInventory();
    }

    // ==================== command ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        if (args.length == 0) {
            if (!p.hasPermission("uprisingcore.vault.use")) { Msg.err(p, "You do not have permission."); return true; }
            new VaultMenuGui(plugin, p).open();
            return true;
        }
        Integer n = parse(args[0]);
        if (n != null) { openVault(p, p.getUniqueId(), n); return true; }
        // /pv <player> <n>  (admin)
        if (!p.hasPermission("uprisingcore.vault.admin")) { Msg.err(p, "Usage: /pv [number]"); return true; }
        UUID target = plugin.findPlayerUuid(args[0]);
        Integer idx = args.length > 1 ? parse(args[1]) : Integer.valueOf(1);
        if (target == null || idx == null) { Msg.err(p, "Usage: /pv <player> <number>"); return true; }
        openVault(p, target, idx);
        return true;
    }

    private static Integer parse(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return null; } }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1 && sender.hasPermission("uprisingcore.vault.admin")) for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        return out;
    }
}
