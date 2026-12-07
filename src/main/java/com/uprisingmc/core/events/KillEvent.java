package com.uprisingmc.core.events;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Kill Event: players compete for the most kills during the event duration.
 */
public class KillEvent extends CoreEvent {

    // UUID → kill count during this event
    private final Map<UUID, Integer> killMap = new HashMap<>();
    private final Map<UUID, String> nameCache = new HashMap<>();

    public KillEvent(UprisingCore plugin) {
        super(plugin);
    }

    @Override public String getId()          { return "kill-event"; }
    @Override public String getName()        { return "Kill Event"; }
    @Override public String getDescription() { return "Get the most kills to win!"; }

    @Override
    protected void onStart() {
        killMap.clear();
        nameCache.clear();
        showBossBar(buildBossBarTitle(), 1f, BossBar.Color.RED);
        broadcast("<gold>⚔ The Kill Event has started! Get the most kills to win!");
    }

    @Override
    protected void onTick() {
        float progress = (float) secondsRemaining / getDurationSeconds();
        updateBossBar(buildBossBarTitle(), Math.max(0f, progress));

        // Every 30 seconds, announce leaderboard
        if (secondsRemaining > 0 && secondsRemaining % 30 == 0) {
            announceLeaderboard();
        }
    }

    @Override
    protected void onStop(boolean natural) {
        if (natural && !killMap.isEmpty()) {
            announceLeaderboard();
            distributeRewards();
        }
    }

    /** Called by KillstreakManager when a kill happens during this event */
    public void onKill(Player killer, Player victim) {
        if (!running) return;
        UUID uuid = killer.getUniqueId();
        killMap.merge(uuid, 1, Integer::sum);
        nameCache.put(uuid, killer.getName());

        int kills = killMap.get(uuid);
        MessageUtil.actionBar(killer,
            "<red>⚔ Kill Event: <white>" + kills + " kill" + (kills == 1 ? "" : "s")
            + " <gray>| <yellow>" + TimeUtil.toMMSS(secondsRemaining) + " remaining");
    }

    private void distributeRewards() {
        List<Map.Entry<UUID, Integer>> sorted = killMap.entrySet().stream()
            .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
            .collect(Collectors.toList());

        var cfg = plugin.getConfigManager().getEvents();
        double first  = cfg.getDouble("events.kill-event.rewards.first",  100);
        double second = cfg.getDouble("events.kill-event.rewards.second", 300);
        double third  = cfg.getDouble("events.kill-event.rewards.third",  100);

        double[] rewards = {first, second, third};
        String[] places = {"🥇 1st", "🥈 2nd", "🥉 3rd"};

        for (int i = 0; i < Math.min(sorted.size(), 3); i++) {
            UUID uuid = sorted.get(i).getKey();
            int kills = sorted.get(i).getValue();
            String name = nameCache.getOrDefault(uuid, "Unknown");
            double reward = rewards[i];

            plugin.getEconomyManager().depositRaw(uuid, reward, com.uprisingmc.core.features.TxType.EVENT_REWARD, "Kill Event");

            broadcast("<gold>" + places[i] + " <white>" + name
                + " <gray>- <red>" + kills + " kills <gray>| <gold>+"
                + plugin.getEconomyManager().format(reward));

            Player online = Bukkit.getPlayer(uuid);
            if (online != null) {
                MessageUtil.send(online, "<gold>🎁 You placed " + places[i]
                    + " in the Kill Event! <yellow>+" + plugin.getEconomyManager().format(reward));
            }
        }
    }

    private void announceLeaderboard() {
        if (killMap.isEmpty()) return;
        List<Map.Entry<UUID, Integer>> top = killMap.entrySet().stream()
            .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
            .limit(3).collect(Collectors.toList());

        broadcast("<gold>⚔ Kill Event Leaderboard <gray>| <white>"
            + TimeUtil.toMMSS(secondsRemaining) + " remaining:");
        String[] medals = {"🥇", "🥈", "🥉"};
        for (int i = 0; i < top.size(); i++) {
            String name = nameCache.getOrDefault(top.get(i).getKey(), "Unknown");
            broadcast("<gray>  " + medals[i] + " <white>" + name
                + " <dark_gray>- <red>" + top.get(i).getValue() + " kills");
        }
    }

    private String buildBossBarTitle() {
        String leader = killMap.isEmpty() ? "Nobody"
            : nameCache.getOrDefault(
                killMap.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey).orElse(null),
                "Nobody");
        int topKills = killMap.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        return "<red>⚔ Kill Event <gray>| Leader: <white>" + leader
            + " <gray>(" + topKills + " kills) | <yellow>" + TimeUtil.toMMSS(secondsRemaining);
    }

    public Map<UUID, Integer> getKillMap() { return Collections.unmodifiableMap(killMap); }
}
