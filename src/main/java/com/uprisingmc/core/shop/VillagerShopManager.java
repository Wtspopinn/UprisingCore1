package com.uprisingmc.core.shop;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.*;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

/**
 * Manages custom Villager NPCs that act as shop assistants.
 * Right-clicking opens the ShopGUI for the configured category.
 * NPCs are persistent (survive restarts via PersistentDataContainer).
 */
public class VillagerShopManager implements Listener {

    private static final NamespacedKey SHOP_KEY =
        new NamespacedKey("uprisingcore", "shop_villager");
    private static final NamespacedKey CATEGORY_KEY =
        new NamespacedKey("uprisingcore", "shop_category");

    private final UprisingCore plugin;
    // Track UUIDs of spawned NPCs so we can remove them
    private final Set<UUID> npcUUIDs = new HashSet<>();

    public VillagerShopManager(UprisingCore plugin) {
        this.plugin = plugin;
        loadNpcUUIDs();
    }

    // ==================== Events ====================

    @EventHandler
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Villager villager)) return;
        if (!villager.getPersistentDataContainer().has(SHOP_KEY, PersistentDataType.BOOLEAN)) return;

        event.setCancelled(true);

        String category = villager.getPersistentDataContainer()
            .getOrDefault(CATEGORY_KEY, PersistentDataType.STRING, "categories");

        new ShopGUI(plugin, event.getPlayer(), category, 0).open();
    }

    @EventHandler
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Villager villager)) return;
        if (!villager.getPersistentDataContainer().has(SHOP_KEY, PersistentDataType.BOOLEAN)) return;
        event.setCancelled(true);
    }

    // ==================== NPC Management ====================

    /**
     * Spawn a shop villager at the given location for the given category.
     * Returns the villager's UUID for tracking.
     */
    public UUID spawnShopVillager(Location location, String category, String name) {
        World world = location.getWorld();
        if (world == null) return null;

        Villager villager = (Villager) world.spawnEntity(location, EntityType.VILLAGER);
        villager.setCustomName(name);
        villager.setCustomNameVisible(true);
        villager.setAI(false);
        villager.setInvulnerable(true);
        villager.setPersistent(true);
        villager.setVillagerType(Villager.Type.PLAINS);
        villager.setVillagerProfession(Villager.Profession.ARMORER);
        villager.setVillagerLevel(5);

        villager.getPersistentDataContainer().set(SHOP_KEY, PersistentDataType.BOOLEAN, true);
        villager.getPersistentDataContainer().set(CATEGORY_KEY, PersistentDataType.STRING, category);

        npcUUIDs.add(villager.getUniqueId());
        saveNpcUUIDs();
        return villager.getUniqueId();
    }

    /**
     * Remove a shop villager by UUID.
     */
    public boolean removeShopVillager(UUID uuid) {
        for (World world : Bukkit.getWorlds()) {
            var entity = world.getEntity(uuid);
            if (entity instanceof Villager villager
                && villager.getPersistentDataContainer().has(SHOP_KEY, PersistentDataType.BOOLEAN)) {
                villager.remove();
                npcUUIDs.remove(uuid);
                saveNpcUUIDs();
                return true;
            }
        }
        return false;
    }

    /**
     * Remove the nearest shop villager to a player within 5 blocks.
     */
    public boolean removeNearestShopVillager(Player player) {
        return player.getNearbyEntities(5, 5, 5).stream()
            .filter(e -> e instanceof Villager)
            .map(e -> (Villager) e)
            .filter(v -> v.getPersistentDataContainer().has(SHOP_KEY, PersistentDataType.BOOLEAN))
            .findFirst()
            .map(v -> removeShopVillager(v.getUniqueId()))
            .orElse(false);
    }

    public void saveAll() {
        saveNpcUUIDs();
    }

    // ==================== Persistence ====================

    private void saveNpcUUIDs() {
        List<String> uuids = npcUUIDs.stream().map(UUID::toString).toList();
        plugin.getConfigManager().getScreenshare().set("villager-npcs", uuids);
        plugin.getConfigManager().saveScreenshare();
    }

    private void loadNpcUUIDs() {
        List<String> uuids = plugin.getConfigManager().getScreenshare()
            .getStringList("villager-npcs");
        for (String s : uuids) {
            try { npcUUIDs.add(UUID.fromString(s)); }
            catch (Exception ignored) {}
        }
    }
}
