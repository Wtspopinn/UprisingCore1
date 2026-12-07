package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.meta.FireworkMeta;
import org.jetbrains.annotations.NotNull;

import java.util.*;

/**
 * Kill effects (killeffects.yml): a cosmetic played at the victim's location when the owner kills a player. Types:
 * PARTICLE (any Particle name), LIGHTNING (harmless visual strike) and FIREWORK (harmless instant burst).
 * Unlocking works exactly like titles (default / owned / permission / coin price).
 */
public final class KillEffectManager implements CosmeticProvider, CommandExecutor, TabCompleter, Listener {
    private final UprisingCore plugin;
    private final Map<String, Cosmetic> effects = new LinkedHashMap<>();
    private final Map<String, ConfigurationSection> specs = new HashMap<>();

    public KillEffectManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        effects.clear();
        specs.clear();
        YamlConfiguration cfg = plugin.getGameplayConfig().get("killeffects.yml");
        ConfigurationSection s = cfg.getConfigurationSection("effects");
        if (s == null) return;
        for (String id : s.getKeys(false)) {
            ConfigurationSection e = s.getConfigurationSection(id);
            if (e == null) continue;
            String key = id.toLowerCase(Locale.ROOT);
            effects.put(key, new Cosmetic(key, e.getString("display", id), e.getString("description", ""),
                ItemParser.material(e.getString("icon", "FIREWORK_ROCKET"), Material.FIREWORK_ROCKET), Math.max(0, e.getDouble("price", 0)),
                e.getString("permission", ""), e.getBoolean("default", false), e.getString("hint", "")));
            specs.put(key, e);
        }
    }

    public Cosmetic get(String id) { return id == null ? null : effects.get(id.toLowerCase(Locale.ROOT)); }

    /** Play an effect at a location (also used by the preview button). */
    public void play(String id, Location at) {
        ConfigurationSection e = specs.get(id);
        if (e == null || at.getWorld() == null) return;
        World w = at.getWorld();
        Location loc = at.clone().add(0, 1, 0);
        String type = e.getString("type", "PARTICLE").toUpperCase(Locale.ROOT);
        try {
            switch (type) {
                case "LIGHTNING" -> w.strikeLightningEffect(at);
                case "FIREWORK" -> {
                    Firework fw = w.spawn(loc, Firework.class);
                    FireworkMeta meta = fw.getFireworkMeta();
                    List<Color> colors = new ArrayList<>();
                    for (String c : e.getStringList("colors")) {
                        try { String[] p = c.split(","); colors.add(Color.fromRGB(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()))); }
                        catch (Exception ignored) { }
                    }
                    if (colors.isEmpty()) colors.add(Color.RED);
                    meta.addEffect(FireworkEffect.builder().withColor(colors).with(FireworkEffect.Type.BALL_LARGE).build());
                    fw.setFireworkMeta(meta);
                    fw.detonate();
                }
                default -> spawnParticle(w, loc, e);
            }
            String snd = e.getString("sound", "");
            if (!snd.isBlank()) w.playSound(at, Sound.valueOf(snd.toUpperCase(Locale.ROOT)), (float) e.getDouble("volume", 1.0), (float) e.getDouble("pitch", 1.0));
        } catch (IllegalArgumentException ex) {
            plugin.getLogger().warning("Kill effect '" + id + "' has an invalid particle/sound: " + ex.getMessage());
        }
    }

    private void spawnParticle(World w, Location loc, ConfigurationSection e) {
        Particle particle = Particle.valueOf(e.getString("particle", "FLAME").toUpperCase(Locale.ROOT));
        int count = Math.max(1, Math.min(200, e.getInt("count", 30)));
        double spread = e.getDouble("spread", 0.5);
        Class<?> dataType = particle.getDataType();
        Object data = null;
        if (dataType == Particle.DustOptions.class) data = new Particle.DustOptions(Color.RED, 1.5f);
        else if (dataType == org.bukkit.block.data.BlockData.class) data = Material.REDSTONE_BLOCK.createBlockData();
        else if (dataType != Void.class) return;   // needs data we cannot provide
        w.spawnParticle(particle, loc, count, spread, spread, spread, e.getDouble("speed", 0.02), data);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) return;
        PlayerFeatures f = plugin.getFeatureStore().get(killer.getUniqueId());
        Cosmetic c = get(f.selectedEffect);
        if (c == null || !canUse(killer, c)) return;      // re-validated: a revoked effect never plays
        play(c.id(), victim.getLocation());
    }

    // ---- CosmeticProvider ----
    @Override public String guiTitle() { return "<dark_red><bold>KILL EFFECTS"; }
    @Override public List<Cosmetic> all() { return new ArrayList<>(effects.values()); }

    @Override
    public boolean canUse(Player p, Cosmetic c) {
        if (c.isDefault()) return true;
        if (plugin.getFeatureStore().get(p).ownedEffects.contains(c.id())) return true;
        return !c.permission().isBlank() && p.hasPermission(c.permission());
    }

    @Override public boolean isSelected(PlayerFeatures f, Cosmetic c) { return c.id().equalsIgnoreCase(f.selectedEffect); }

    @Override
    public void select(Player p, Cosmetic c) {
        if (!canUse(p, c)) return;
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        f.selectedEffect = c.id();
        plugin.getFeatureStore().markDirty(f);
        Msg.ok(p, "Kill effect selected.");
    }

    @Override
    public void clear(Player p) {
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        f.selectedEffect = "";
        plugin.getFeatureStore().markDirty(f);
        Msg.ok(p, "Kill effect cleared.");
    }

    @Override
    public boolean buy(Player p, Cosmetic c) {
        if (canUse(p, c) || c.price() <= 0) return false;
        if (!plugin.getEconomyManager().withdraw(p.getUniqueId(), c.price(), TxType.EFFECT_PURCHASE, "Kill effect " + c.id())) {
            Msg.err(p, "You need " + Msg.num((long) c.price()) + " coins."); return false;
        }
        PlayerFeatures f = plugin.getFeatureStore().get(p);
        f.ownedEffects.add(c.id());
        f.selectedEffect = c.id();
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(p.getUniqueId());
        Msg.ok(p, "Kill effect purchased and selected!");
        return true;
    }

    @Override public void preview(Player p, Cosmetic c) { play(c.id(), p.getLocation()); }

    // ---- command ----
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length >= 1 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))) {
            if (!sender.hasPermission("uprisingcore.killeffects.admin")) { Msg.err(sender, "You do not have permission."); return true; }
            if (args.length < 3) { Msg.err(sender, "Usage: /killeffects " + args[0] + " <player> <effect>"); return true; }
            UUID u = plugin.findPlayerUuid(args[1]);
            Cosmetic c = get(args[2]);
            if (u == null || c == null) { Msg.err(sender, "Unknown player or effect."); return true; }
            PlayerFeatures f = plugin.getFeatureStore().get(u);
            if (args[0].equalsIgnoreCase("give")) f.ownedEffects.add(c.id());
            else { f.ownedEffects.remove(c.id()); if (c.id().equalsIgnoreCase(f.selectedEffect)) f.selectedEffect = ""; }
            plugin.getFeatureStore().markDirty(f);
            Msg.ok(sender, "Done.");
            return true;
        }
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        if (!p.hasPermission("uprisingcore.killeffects")) { Msg.err(p, "You do not have permission."); return true; }
        new KillEffectsGui(plugin, p, 0).open();
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) return List.of("give", "take");
        if (args.length == 2) { List<String> n = new ArrayList<>(); for (Player p : Bukkit.getOnlinePlayers()) n.add(p.getName()); return n; }
        if (args.length == 3) return new ArrayList<>(effects.keySet());
        return List.of();
    }
}
