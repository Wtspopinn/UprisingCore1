package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.*;

/**
 * Coin transaction history. {@link com.uprisingmc.core.economy.EconomyManager} reports every coin movement here
 * (kills, AFK, shops, kits, pay, trades, bounties, crates, admin commands ...). Each player keeps the most recent
 * N entries (gameplay.yml &rarr; transactions.max-entries) in plugins/UprisingCore/transactions/&lt;uuid&gt;.yml.
 *
 * <p>Entries previously written to features.yml by the old /pay, /bounty and /daily code are imported the first
 * time a player's history is opened (the old file is left untouched).</p>
 */
public final class LedgerManager {
    /** One immutable history line. {@code balance} is -1 when unknown (imported legacy rows). */
    public record Tx(long time, String type, double amount, double balance, String detail) { }

    private final UprisingCore plugin;
    private final AsyncIO io;
    private final File dir;
    private final Map<UUID, List<Tx>> cache = new HashMap<>();
    private final Set<UUID> dirty = new HashSet<>();
    private YamlConfiguration legacy;
    private ProgressManager progress;

    public LedgerManager(UprisingCore plugin, AsyncIO io) {
        this.plugin = plugin;
        this.io = io;
        this.dir = new File(plugin.getDataFolder(), "transactions");
        dir.mkdirs();
        File old = new File(plugin.getDataFolder(), "features.yml");
        if (old.exists()) legacy = YamlConfiguration.loadConfiguration(old);
        Bukkit.getScheduler().runTaskTimer(plugin, this::flush, 600L, 600L);
    }

    public void setProgress(ProgressManager progress) { this.progress = progress; }

    private File file(UUID uuid) { return new File(dir, uuid + ".yml"); }

    private List<Tx> load(UUID uuid) {
        List<Tx> list = cache.get(uuid);
        if (list != null) return list;
        list = new ArrayList<>();
        File f = file(uuid);
        if (f.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            for (Map<?, ?> m : y.getMapList("entries")) list.add(parse(m));
        } else if (legacy != null) {
            for (Map<?, ?> m : legacy.getMapList("coin-history." + uuid)) {
                Tx t = parse(m);
                list.add(new Tx(t.time(), t.type(), t.amount(), -1, t.detail()));
            }
            if (!list.isEmpty()) dirty.add(uuid);
        }
        cache.put(uuid, list);
        return list;
    }

    private static Tx parse(Map<?, ?> m) {
        long time = m.get("time") instanceof Number n ? n.longValue() : 0L;
        double amount = m.get("amount") instanceof Number n ? n.doubleValue() : 0;
        double balance = m.get("balance") instanceof Number n ? n.doubleValue() : -1;
        return new Tx(time, String.valueOf(m.get("type")), amount, balance,
            m.get("detail") == null ? "" : String.valueOf(m.get("detail")));
    }

    /** Record one balance change. {@code signedAmount} is positive for income and negative for spending. */
    public synchronized void record(UUID uuid, TxType type, double signedAmount, double balanceAfter, String detail) {
        if (signedAmount == 0) return;
        List<Tx> list = load(uuid);
        list.add(new Tx(System.currentTimeMillis(), type.name(), signedAmount, balanceAfter, detail == null ? "" : detail));
        int max = Math.max(20, plugin.getGameplayConfig().main().getInt("transactions.max-entries", 300));
        while (list.size() > max) list.remove(0);
        dirty.add(uuid);
        if (progress != null) progress.onLedger(uuid, type, signedAmount);
    }

    /** Newest-first copy of a player's history. */
    public synchronized List<Tx> history(UUID uuid) {
        List<Tx> copy = new ArrayList<>(load(uuid));
        Collections.reverse(copy);
        return copy;
    }

    public synchronized void flush() {
        // evict offline players whose data was written in an EARLIER cycle (never one with a write possibly still queued)
        cache.keySet().removeIf(u -> !dirty.contains(u) && Bukkit.getPlayer(u) == null);
        for (UUID uuid : new ArrayList<>(dirty)) {
            List<Tx> list = cache.get(uuid);
            dirty.remove(uuid);
            if (list != null) io.write(file(uuid), serialize(list));
        }
    }

    private String serialize(List<Tx> list) {
        YamlConfiguration y = new YamlConfiguration();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Tx t : list) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("time", t.time()); row.put("type", t.type()); row.put("amount", t.amount());
            row.put("balance", t.balance()); row.put("detail", t.detail());
            rows.add(row);
        }
        y.set("entries", rows);
        return y.saveToString();
    }

    public void shutdown() { flush(); }

    public static String typeLabel(String type) {
        try { return TxType.valueOf(type).label(); }
        catch (IllegalArgumentException e) { return type.replace('_', ' ').toLowerCase(Locale.ROOT); }
    }
}
