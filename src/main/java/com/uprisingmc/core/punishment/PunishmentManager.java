package com.uprisingmc.core.punishment;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.TimeUtil;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * Manages all punishments: bans, temp bans, kicks, and SS-bans.
 * Data persists in punishments.yml.
 */
public class PunishmentManager {

    private final UprisingCore plugin;
    private static final MiniMessage MM = MiniMessage.miniMessage();

    // UUID → list of all punishments (including history)
    private final Map<UUID, List<Punishment>> punishments = new HashMap<>();

    public PunishmentManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    // ==================== Load / Save ====================

    public void load() {
        punishments.clear();
        FileConfiguration cfg = plugin.getConfigManager().getPunishments();
        ConfigurationSection section = cfg.getConfigurationSection("punishments");
        if (section == null) return;

        for (String uuidStr : section.getKeys(false)) {
            UUID uuid;
            try { uuid = UUID.fromString(uuidStr); }
            catch (IllegalArgumentException e) { continue; }

            List<Map<?, ?>> entries = section.getMapList(uuidStr);
            List<Punishment> list = new ArrayList<>();

            for (Map<?, ?> entry : entries) {
                String targetName = (String) entry.get("name");
                String reason     = (String) entry.get("reason");
                String staff      = (String) entry.get("staff");
                long issuedAt     = ((Number) (entry.containsKey("issued") ? entry.get("issued") : 0L)).longValue();
                long expires      = ((Number) (entry.containsKey("expires") ? entry.get("expires") : -1L)).longValue();
                boolean active    = (Boolean) (entry.containsKey("active") ? entry.get("active") : true);
                String typeStr    = (String) (entry.containsKey("type") ? entry.get("type") : "BAN");
                Punishment.Type type;
                try { type = Punishment.Type.valueOf(typeStr); }
                catch (Exception ex) { type = Punishment.Type.BAN; }

                Punishment p = new Punishment(uuid, targetName, reason, staff, issuedAt, expires, type);
                p.setActive(active);
                list.add(p);
            }
            punishments.put(uuid, list);
        }
    }

    public void save() {
        FileConfiguration cfg = plugin.getConfigManager().getPunishments();
        cfg.set("punishments", null); // Clear existing

        for (Map.Entry<UUID, List<Punishment>> entry : punishments.entrySet()) {
            String uuidStr = entry.getKey().toString();
            List<Map<String, Object>> entries = new ArrayList<>();

            for (Punishment p : entry.getValue()) {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("name",    p.getTargetName());
                map.put("reason",  p.getReason());
                map.put("staff",   p.getStaff());
                map.put("issued",  p.getIssuedAt());
                map.put("expires", p.getExpires());
                map.put("active",  p.isActive());
                map.put("type",    p.getType().name());
                entries.add(map);
            }
            cfg.set("punishments." + uuidStr, entries);
        }

        plugin.getConfigManager().savePunishments();
    }

    public void reload() {
        load();
    }

    // ==================== Issue Punishments ====================

    public Punishment ban(UUID target, String targetName, String reason, String staff) {
        return applyBan(target, targetName, reason, staff, TimeUtil.PERMANENT, Punishment.Type.BAN);
    }

    public Punishment tempBan(UUID target, String targetName, String reason,
                               String staff, long durationMs) {
        long expires = TimeUtil.toExpiry(durationMs);
        return applyBan(target, targetName, reason, staff, expires, Punishment.Type.TEMPBAN);
    }

    public Punishment ssBan(UUID target, String targetName, String staff) {
        long durationMs = plugin.getConfigManager().getScreenshare()
            .getLong("punishment.duration-ms", 259200000L); // 3 days default
        String reason = plugin.getConfigManager().getScreenshare()
            .getString("punishment.reason", "Left screen share session.");
        long expires = TimeUtil.toExpiry(durationMs);
        return applyBan(target, targetName, reason, staff, expires, Punishment.Type.SS_BAN);
    }

    private Punishment applyBan(UUID target, String targetName, String reason,
                                 String staff, long expires, Punishment.Type type) {
        // Deactivate any existing active bans
        revokeActiveBan(target);

        Punishment p = new Punishment(target, targetName, reason, staff,
                                       System.currentTimeMillis(), expires, type);
        punishments.computeIfAbsent(target, k -> new ArrayList<>()).add(p);
        save();

        // Kick the player if online
        Player online = Bukkit.getPlayer(target);
        if (online != null) {
            String msg = buildKickMessage(p);
            online.kick(MM.deserialize(msg));
        }

        return p;
    }

    public void kick(UUID target, String reason, String staff) {
        Player online = Bukkit.getPlayer(target);
        if (online == null) return;

        String targetName = online.getName();
        Punishment p = new Punishment(target, targetName, reason, staff,
                                       System.currentTimeMillis(), 0L, Punishment.Type.KICK);
        p.setActive(false);
        punishments.computeIfAbsent(target, k -> new ArrayList<>()).add(p);

        String kickMsg = plugin.getConfigManager().getMessage("kick.kick-message",
            "{reason}", reason, "{staff}", staff);
        online.kick(MM.deserialize(kickMsg));
        save();
    }

    // ==================== Unban ====================

    public boolean unban(UUID target) {
        List<Punishment> list = punishments.get(target);
        if (list == null) return false;

        boolean found = false;
        for (Punishment p : list) {
            if (p.isActiveBan()) {
                p.setActive(false);
                found = true;
            }
        }
        if (found) save();
        return found;
    }

    public boolean unban(String targetName) {
        for (Map.Entry<UUID, List<Punishment>> entry : punishments.entrySet()) {
            for (Punishment p : entry.getValue()) {
                if (p.getTargetName().equalsIgnoreCase(targetName) && p.isActiveBan()) {
                    return unban(entry.getKey());
                }
            }
        }
        return false;
    }

    private void revokeActiveBan(UUID target) {
        List<Punishment> list = punishments.get(target);
        if (list == null) return;
        for (Punishment p : list) {
            if (p.isActiveBan()) p.setActive(false);
        }
    }

    // ==================== Checks ====================

    public Optional<Punishment> getActiveBan(UUID uuid) {
        List<Punishment> list = punishments.get(uuid);
        if (list == null) return Optional.empty();
        return list.stream()
            .filter(Punishment::isActiveBan)
            .findFirst();
    }

    public boolean isBanned(UUID uuid) {
        return getActiveBan(uuid).isPresent();
    }

    // ==================== History ====================

    public List<Punishment> getHistory(UUID uuid) {
        return punishments.getOrDefault(uuid, Collections.emptyList());
    }

    public List<Punishment> getActiveBans() {
        List<Punishment> result = new ArrayList<>();
        for (List<Punishment> list : punishments.values()) {
            for (Punishment p : list) if (p.isActiveBan()) result.add(p);
        }
        result.sort(Comparator.comparingLong(Punishment::getIssuedAt).reversed());
        return result;
    }

    /** All punishment records, including expired, revoked, and kick records. */
    public List<Punishment> getAllPunishments() {
        List<Punishment> result = new ArrayList<>();
        for (List<Punishment> list : punishments.values()) result.addAll(list);
        result.sort(Comparator.comparingLong(Punishment::getIssuedAt).reversed());
        return result;
    }

    // ==================== Message Building ====================

    private String buildKickMessage(Punishment p) {
        String template;
        if (p.getExpires() == TimeUtil.PERMANENT) {
            template = plugin.getConfigManager().getMessage("ban.kick-message-permanent");
        } else {
            template = plugin.getConfigManager().getMessage("ban.kick-message");
        }
        return template
            .replace("{reason}", p.getReason())
            .replace("{staff}", p.getStaff())
            .replace("{expires}", TimeUtil.formatRemaining(p.getExpires()))
            .replace("{duration}", TimeUtil.formatRemaining(p.getExpires()));
    }
}
