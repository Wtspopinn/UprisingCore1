package com.uprisingmc.core.scoreboard;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Configurable sidebar scoreboard. Configuration is stored separately in scoreboard.yml. */
public final class ScoreboardManager implements Listener {
    private final UprisingCore plugin;
    private final File file;
    private org.bukkit.configuration.file.FileConfiguration config;

    public ScoreboardManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "scoreboard.yml");
        load();
        Bukkit.getScheduler().runTaskTimer(plugin, this::updateAll, 20L, 20L);
    }

    public void load() {
        if (!file.exists()) {
            config = new org.bukkit.configuration.file.YamlConfiguration();
            config.set("enabled", true);
            config.set("title", "<red><bold>UPRISING SMP");
            config.set("lines", List.of("<gray><strikethrough>                    ", "<white>%player%", "<dark_gray>--------------------", "<gold>Coins: <yellow>%coins%", "<red>Kills: <white>%kills%", "<gray>Deaths: <white>%deaths%", "<green>Online: <white>%online%", "<dark_gray>UprisingCore"));
            save();
        } else config = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
    }

    public void save() {
        try { config.save(file); }
        catch (IOException ex) { plugin.getLogger().severe("Could not save scoreboard.yml: " + ex.getMessage()); }
    }

    public boolean isEnabled() { return config.getBoolean("enabled", true); }
    public void setEnabled(boolean enabled) { config.set("enabled", enabled); save(); updateAll(); }
    public String getTitle() { return config.getString("title", "<red>UPRISING SMP"); }
    public void setTitle(String title) { config.set("title", title); save(); updateAll(); }
    public List<String> getLines() { return new ArrayList<>(config.getStringList("lines")); }
    public void addLine(String line) { List<String> lines = getLines(); lines.add(line); config.set("lines", lines); save(); updateAll(); }
    public boolean removeLine(int oneBased) {
        List<String> lines = getLines();
        if (oneBased < 1 || oneBased > lines.size()) return false;
        lines.remove(oneBased - 1); config.set("lines", lines); save(); updateAll(); return true;
    }
    public void clearLines() { config.set("lines", new ArrayList<>()); save(); updateAll(); }

    @EventHandler public void onJoin(PlayerJoinEvent event) { Bukkit.getScheduler().runTaskLater(plugin, () -> update(event.getPlayer()), 30L); }
    public void updateAll() { for (Player player : Bukkit.getOnlinePlayers()) update(player); }
    public void update(Player player) {
        if (!isEnabled()) { player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard()); return; }
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective objective = board.registerNewObjective("uprising", "dummy", color(getTitle(player)));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        List<String> lines = getLines();
        int score = Math.min(lines.size(), 15);
        for (int i = 0; i < score; i++) {
            String entry = ChatColor.values()[i].toString() + ChatColor.values()[i].toString();
            Team team = board.registerNewTeam("line" + i);
            team.addEntry(entry);
            String lineText = color(replace(lines.get(i), player));
            team.setPrefix(lineText.length() > 64 ? lineText.substring(0, 64) : lineText);
            objective.getScore(entry).setScore(score - i);
        }
        player.setScoreboard(board);
    }

    private String getTitle(Player player) { return replace(getTitle(), player); }
    private String replace(String input, Player player) {
        PlayerData data = plugin.getPlayerDataManager().getPlayerData(player);
        return input.replace("%player%", player.getName())
            .replace("%coins%", plugin.getEconomyManager().format(plugin.getEconomyManager().getBalance(player)))
            .replace("%kills%", String.valueOf(data == null ? 0 : data.getKills()))
            .replace("%deaths%", String.valueOf(data == null ? 0 : data.getDeaths()))
            .replace("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()))
            .replace("%world%", player.getWorld().getName());
    }
    private String color(String miniMessage) {
        return LegacyComponentSerializer.legacySection().serialize(MiniMessage.miniMessage().deserialize(miniMessage));
    }
}
