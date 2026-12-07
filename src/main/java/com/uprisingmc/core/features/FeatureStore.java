package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.InventoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads, caches and persists {@link PlayerFeatures}. Everything is mutated on the main thread; disk writes go through
 * {@link AsyncIO}. Dirty data is flushed every 30 seconds, on quit and on shutdown.
 *
 * <p>Also owns the "pending items" queue: any item reward/refund that does not fit in an inventory is stored
 * persistently and delivered on join / via <code>/claimitems</code>, so nothing is ever dropped or lost.</p>
 */
public final class FeatureStore {
    private final UprisingCore plugin;
    private final AsyncIO io;
    private final File dir;
    private final Map<UUID, PlayerFeatures> cache = new ConcurrentHashMap<>();
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();
    /** Last daily-claim timestamps from the legacy features.yml (migrated lazily, never deleted). */
    private final Map<UUID, Long> legacyDaily = new HashMap<>();

    public FeatureStore(UprisingCore plugin, AsyncIO io) {
        this.plugin = plugin;
        this.io = io;
        this.dir = new File(plugin.getDataFolder(), "playerfeatures");
        dir.mkdirs();
        File legacy = new File(plugin.getDataFolder(), "features.yml");
        if (legacy.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(legacy);
            ConfigurationSection sec = y.getConfigurationSection("daily");
            if (sec != null) for (String k : sec.getKeys(false)) {
                try { legacyDaily.put(UUID.fromString(k), sec.getLong(k)); } catch (IllegalArgumentException ignored) { }
            }
        }
        Bukkit.getScheduler().runTaskTimer(plugin, this::flushDirty, 600L, 600L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::cleanupOffline, 6000L, 6000L);
    }

    private File file(UUID uuid) { return new File(dir, uuid + ".yml"); }

    /** Get (loading if necessary) the features of any player, online or not. Never null. */
    public PlayerFeatures get(UUID uuid) {
        PlayerFeatures cached = cache.get(uuid);
        if (cached != null) return cached;
        PlayerFeatures loaded;
        File f = file(uuid);
        if (f.exists()) {
            loaded = PlayerFeatures.fromYaml(uuid, YamlConfiguration.loadConfiguration(f));
        } else {
            String n = Bukkit.getOfflinePlayer(uuid).getName();
            loaded = new PlayerFeatures(uuid, n);
            Long old = legacyDaily.get(uuid);
            if (old != null) loaded.dailyLastClaim = old;
        }
        PlayerFeatures race = cache.putIfAbsent(uuid, loaded);
        return race != null ? race : loaded;
    }

    public PlayerFeatures get(Player player) {
        PlayerFeatures f = get(player.getUniqueId());
        f.setName(player.getName());
        return f;
    }

    public boolean exists(UUID uuid) { return cache.containsKey(uuid) || file(uuid).exists(); }

    public void markDirty(PlayerFeatures f) { dirty.add(f.getUuid()); }
    public void markDirty(UUID uuid) { dirty.add(uuid); }

    public void flushDirty() {
        for (UUID uuid : new ArrayList<>(dirty)) {
            PlayerFeatures f = cache.get(uuid);
            dirty.remove(uuid);
            if (f != null) io.write(file(uuid), f.toYaml().saveToString());
        }
    }

    /** Persist this player's data right now (queued, ordered). Used before sensitive operations complete. */
    public void saveNow(UUID uuid) {
        PlayerFeatures f = cache.get(uuid);
        dirty.remove(uuid);
        if (f != null) io.write(file(uuid), f.toYaml().saveToString());
    }

    public void onQuit(Player player) {
        saveNow(player.getUniqueId());
        // keep cached briefly; cleanupOffline() evicts it once the player is gone and not dirty
    }

    private void cleanupOffline() {
        for (UUID uuid : new ArrayList<>(cache.keySet())) {
            if (Bukkit.getPlayer(uuid) == null && !dirty.contains(uuid)) cache.remove(uuid);
        }
    }

    public Collection<PlayerFeatures> cachedSnapshot() { return new ArrayList<>(cache.values()); }

    /** All UUIDs that have a features file (used by leaderboards, off-main-thread safe: reads only the file list). */
    public File getDirectory() { return dir; }

    public void shutdown() { flushDirty(); }

    // ==================== pending items ====================

    /** Give the item to the player if it fits; otherwise queue it persistently. Returns true if given immediately. */
    public boolean giveOrQueue(Player player, ItemStack item) {
        if (item == null || item.getType().isAir()) return true;
        if (InventoryUtil.canFit(player.getInventory(), item)) {
            player.getInventory().addItem(item.clone());
            return true;
        }
        queue(player.getUniqueId(), item);
        Msg.send(player, "<yellow>Your inventory was full - an item was saved. Use <white>/claimitems <yellow>when you have room.");
        return false;
    }

    /** Persistently queue an item for a player (online or offline). */
    public void queue(UUID uuid, ItemStack item) {
        String enc = ItemParser.encode(item);
        if (enc == null) return;
        PlayerFeatures f = get(uuid);
        f.pendingItems.add(enc);
        markDirty(f);
        saveNow(uuid);
    }

    /** Move as many queued items as fit into the player's inventory. Returns the number delivered. */
    public int deliverPending(Player player) {
        PlayerFeatures f = get(player);
        if (f.pendingItems.isEmpty()) return 0;
        int delivered = 0;
        Iterator<String> it = f.pendingItems.iterator();
        while (it.hasNext()) {
            ItemStack item = ItemParser.decode(it.next());
            if (item == null) { it.remove(); continue; }          // unreadable entry: drop it
            if (!InventoryUtil.canFit(player.getInventory(), item)) break;
            player.getInventory().addItem(item);
            it.remove();
            delivered++;
        }
        if (delivered > 0) { markDirty(f); saveNow(player.getUniqueId()); }
        return delivered;
    }
}
