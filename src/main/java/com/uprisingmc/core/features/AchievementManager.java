package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.*;

/**
 * Config-driven achievements (achievements.yml). Each achievement unlocks when a {@link Stat} reaches a threshold and
 * pays a {@link Reward}. Unlocking is idempotent: the unlocked flag is saved before the reward is paid.
 */
public final class AchievementManager implements CommandExecutor {
    /** Achievement definition. */
    public record Achievement(String id, String name, String description, Material icon, String stat, long amount,
                              boolean hidden, boolean broadcast, Reward reward) { }

    private final UprisingCore plugin;
    private final Map<String, Achievement> all = new LinkedHashMap<>();

    public AchievementManager(UprisingCore plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        all.clear();
        YamlConfiguration cfg = plugin.getGameplayConfig().get("achievements.yml");
        ConfigurationSection sec = cfg.getConfigurationSection("achievements");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection a = sec.getConfigurationSection(id);
            if (a == null) continue;
            String stat = a.getString("stat", "").toUpperCase(Locale.ROOT);
            if (stat.isEmpty()) continue;
            all.put(id, new Achievement(id, a.getString("name", id), a.getString("description", ""),
                ItemParser.material(a.getString("icon", "PAPER"), Material.PAPER), stat, Math.max(1, a.getLong("amount", 1)),
                a.getBoolean("hidden", false), a.getBoolean("broadcast", false), Reward.parse(a.getConfigurationSection("reward"))));
        }
    }

    public Collection<Achievement> all() { return all.values(); }
    public Achievement get(String id) { return all.get(id); }

    public void onStat(PlayerFeatures f, Player online, String stat) {
        for (Achievement a : all.values()) {
            if (!a.stat().equals(stat) || f.achievements.contains(a.id())) continue;
            if (f.stat(stat) >= a.amount()) unlock(f, online, a);
        }
    }

    /** Re-check everything (used on join after legacy stats were synced). */
    public void checkAll(PlayerFeatures f, Player online) {
        for (Achievement a : new ArrayList<>(all.values())) {
            if (!f.achievements.contains(a.id()) && f.stat(a.stat()) >= a.amount()) unlock(f, online, a);
        }
    }

    private void unlock(PlayerFeatures f, Player online, Achievement a) {
        if (!f.achievements.add(a.id())) return;
        plugin.getFeatureStore().markDirty(f);
        plugin.getFeatureStore().saveNow(f.getUuid());
        plugin.getRewardService().grant(f.getUuid(), a.reward(), TxType.ACHIEVEMENT_REWARD, "Achievement: " + a.id());
        plugin.getProgressManager().add(f.getUuid(), Stat.ACHIEVEMENTS_UNLOCKED, 1);
        if (online != null) {
            online.showTitle(Title.title(Msg.mm("<gold>Achievement Unlocked!"), Msg.mm(a.name()),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(500))));
            online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            Msg.send(online, "<gold>Achievement unlocked: <white>" + a.name() + " <gray>- " + a.description());
        }
        if (a.broadcast()) Bukkit.getServer().sendMessage(Msg.mm("<gold>★ <white>" + Msg.esc(f.getName()) + " <gray>unlocked <white>" + a.name()));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        if (!p.hasPermission("uprisingcore.achievements")) { Msg.err(p, "You do not have permission."); return true; }
        new AchievementsGui(plugin, p, 0).open();
        return true;
    }
}
