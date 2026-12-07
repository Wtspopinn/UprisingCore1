package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.InventoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;

/**
 * Secure player-to-player trading: <code>/trade &lt;player&gt;</code>, <code>/trade accept|deny|cancel</code>.
 *
 * <h3>Security model</h3>
 * <ul>
 *   <li><b>Escrow:</b> an item offered in the GUI is REMOVED from the player's inventory and held by the {@link TradeSession}; it is
 *       also mirrored to trade-escrow.yml, so a crash returns it to its owner on the next start (queued pending items).</li>
 *   <li><b>No vanilla slot movement:</b> all clicks in the trade window are cancelled and handled by this class (no shift-click,
 *       number-key, drag or double-click dupes).</li>
 *   <li><b>Two-step agreement:</b> both players press Ready, then both press Confirm on a screen that shows the exact items on both
 *       sides. ANY change to an offer resets all agreement. Confirm is only clickable after a short delay.</li>
 *   <li><b>Atomic swap:</b> at the final step both coin balances and both inventories' free space are re-validated; only then are
 *       coins and items exchanged in a single tick. Otherwise nothing changes and the trade returns to editing.</li>
 *   <li>Closing the window, disconnecting, dying, being hit in PvP, moving too far apart or a plugin shutdown cancels the trade
 *       and returns every item (or queues it if the inventory is full).</li>
 * </ul>
 */
public final class TradeManager implements Listener, CommandExecutor, TabCompleter {
    private record Request(UUID from, long expires) { }

    private final UprisingCore plugin;
    private final File escrowFile;
    private final Map<UUID, TradeSession> byPlayer = new HashMap<>();
    private final Map<UUID, Request> requests = new HashMap<>();   // target -> request

    public TradeManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.escrowFile = new File(plugin.getDataFolder(), "trade-escrow.yml");
        recoverEscrow();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public boolean isTrading(Player p) { return byPlayer.containsKey(p.getUniqueId()); }

    // ==================== crash recovery ====================

    private void recoverEscrow() {
        if (!escrowFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(escrowFile);
        ConfigurationSection sessions = y.getConfigurationSection("sessions");
        int returned = 0;
        if (sessions != null) for (String sid : sessions.getKeys(false)) {
            ConfigurationSection s = sessions.getConfigurationSection(sid);
            if (s == null) continue;
            for (String uuid : s.getKeys(false)) {
                try {
                    UUID u = UUID.fromString(uuid);
                    for (String enc : s.getStringList(uuid)) {
                        ItemStack it = ItemParser.decode(enc);
                        if (it != null) { plugin.getFeatureStore().queue(u, it); returned++; }
                    }
                } catch (IllegalArgumentException ignored) { }
            }
        }
        plugin.getAsyncIO().write(escrowFile, new YamlConfiguration().saveToString());
        if (returned > 0) plugin.getLogger().warning("[Trade] Recovered " + returned + " escrowed item(s) from an unfinished trade; they were queued for their owners (/claimitems).");
    }

    private void persistEscrow() {
        YamlConfiguration y = new YamlConfiguration();
        for (TradeSession s : new HashSet<>(byPlayer.values())) {
            for (UUID u : List.of(s.a, s.b)) {
                List<String> enc = new ArrayList<>();
                for (ItemStack i : s.offerOf(u)) { String e = ItemParser.encode(i); if (e != null) enc.add(e); }
                if (!enc.isEmpty()) y.set("sessions." + s.id + "." + u, enc);
            }
        }
        plugin.getAsyncIO().write(escrowFile, y.saveToString());
    }

    // ==================== requests ====================

    private boolean blocked(Player p, String who) {
        var cfg = plugin.getGameplayConfig().main();
        if (!p.hasPermission("uprisingcore.trade")) { Msg.err(p, "You do not have permission to trade."); return true; }
        if (byPlayer.containsKey(p.getUniqueId())) { Msg.err(p, who + " already in a trade."); return true; }
        if (cfg.getBoolean("trade.block-in-combat", true) && plugin.getCombatManager().isTagged(p)) { Msg.err(p, who + " in combat."); return true; }
        return false;
    }

    private void sendRequest(Player from, Player to) {
        if (from.equals(to)) { Msg.err(from, "You cannot trade with yourself."); return; }
        if (blocked(from, "You are")) return;
        if (!to.hasPermission("uprisingcore.trade")) { Msg.err(from, to.getName() + " cannot trade."); return; }
        if (byPlayer.containsKey(to.getUniqueId()) || plugin.getCombatManager().isTagged(to)) { Msg.err(from, to.getName() + " is busy."); return; }
        double max = plugin.getGameplayConfig().main().getDouble("trade.max-distance", 20);
        if (max > 0 && (!from.getWorld().equals(to.getWorld()) || from.getLocation().distance(to.getLocation()) > max)) {
            Msg.err(from, "You must be within " + (int) max + " blocks of " + to.getName() + "."); return;
        }
        Request incoming = requests.get(from.getUniqueId());
        if (incoming != null && incoming.from().equals(to.getUniqueId()) && incoming.expires() > System.currentTimeMillis()) { accept(from, to); return; }
        long ttl = Math.max(10, plugin.getGameplayConfig().main().getLong("trade.request-seconds", 60)) * 1000L;
        requests.put(to.getUniqueId(), new Request(from.getUniqueId(), System.currentTimeMillis() + ttl));
        Msg.ok(from, "Trade request sent to " + to.getName() + ".");
        Msg.send(to, "<yellow>" + Msg.esc(from.getName()) + " <gray>wants to trade. Type <green>/trade accept <gray>or <red>/trade deny<gray>.");
    }

    private void accept(Player accepter, Player requester) {
        requests.remove(accepter.getUniqueId());
        if (blocked(accepter, "You are")) return;
        if (byPlayer.containsKey(requester.getUniqueId()) || plugin.getCombatManager().isTagged(requester)) { Msg.err(accepter, requester.getName() + " is busy."); return; }
        TradeSession s = new TradeSession(requester.getUniqueId(), accepter.getUniqueId());
        byPlayer.put(s.a, s);
        byPlayer.put(s.b, s);
        s.guiA = new TradeGui(plugin, requester, this, s);
        s.guiB = new TradeGui(plugin, accepter, this, s);
        s.guiA.open();
        s.guiB.open();
        requester.playSound(requester.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1f);
        accepter.playSound(accepter.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 1f);
    }

    // ==================== session operations (all validated server-side) ====================

    private boolean valid(TradeSession s, Player p) {
        return s.phase != TradeSession.Phase.DONE && byPlayer.get(p.getUniqueId()) == s;
    }

    private void refresh(TradeSession s) {
        if (s.guiA != null) s.guiA.render();
        if (s.guiB != null) s.guiB.render();
    }

    private boolean tradeBlocked(ItemStack item) {
        for (String m : plugin.getGameplayConfig().main().getStringList("trade.blocked-materials")) {
            Material mat = Material.matchMaterial(m);
            if (mat != null && mat == item.getType()) return true;
        }
        return false;
    }

    /** Move the item in the player's inventory slot into escrow. */
    public void addOffer(TradeSession s, Player p, int invSlot) {
        if (!valid(s, p) || s.phase != TradeSession.Phase.EDITING) return;
        ItemStack item = p.getInventory().getItem(invSlot);
        if (item == null || item.getType().isAir()) return;
        if (tradeBlocked(item)) { Msg.err(p, "That item cannot be traded."); return; }
        ItemStack[] offer = s.offerOf(p.getUniqueId());
        int free = -1;
        for (int i = 0; i < offer.length; i++) if (offer[i] == null) { free = i; break; }
        if (free < 0) { Msg.err(p, "Your offer is full."); return; }
        offer[free] = item.clone();
        p.getInventory().setItem(invSlot, null);        // the item now exists ONLY in escrow
        s.resetAgreement();
        persistEscrow();
        refresh(s);
        p.updateInventory();
    }

    /** Return an offered item to its owner. */
    public void removeOffer(TradeSession s, Player p, int index) {
        if (!valid(s, p) || s.phase != TradeSession.Phase.EDITING) return;
        ItemStack[] offer = s.offerOf(p.getUniqueId());
        ItemStack item = offer[index];
        if (item == null) return;
        if (!InventoryUtil.canFit(p.getInventory(), item)) { Msg.err(p, "Your inventory is full."); return; }
        offer[index] = null;
        p.getInventory().addItem(item);
        s.resetAgreement();
        persistEscrow();
        refresh(s);
    }

    public void changeCoins(TradeSession s, Player p, double step, boolean subtract) {
        if (!valid(s, p) || s.phase != TradeSession.Phase.EDITING) return;
        double now = s.coinsOf(p.getUniqueId());
        double next = subtract ? Math.max(0, now - step) : now + step;
        if (!subtract && !plugin.getEconomyManager().has(p, next)) { Msg.err(p, "You do not have that many coins."); return; }
        s.setCoins(p.getUniqueId(), next);
        s.resetAgreement();
        refresh(s);
    }

    public void clearCoins(TradeSession s, Player p) {
        if (!valid(s, p) || s.phase != TradeSession.Phase.EDITING) return;
        s.setCoins(p.getUniqueId(), 0);
        s.resetAgreement();
        refresh(s);
    }

    public void toggleReady(TradeSession s, Player p) {
        if (!valid(s, p) || s.phase != TradeSession.Phase.EDITING) return;
        UUID me = p.getUniqueId();
        if (!s.ready.remove(me)) s.ready.add(me);
        if (s.ready.size() == 2) {
            if (s.isEmpty()) { s.ready.clear(); Msg.err(p, "Nobody is offering anything."); refresh(s); return; }
            s.phase = TradeSession.Phase.CONFIRMING;
            s.confirmed.clear();
            s.confirmOpenedAt = System.currentTimeMillis();
        }
        refresh(s);
    }

    public void backToEditing(TradeSession s, Player p) {
        if (!valid(s, p)) return;
        s.resetAgreement();
        refresh(s);
    }

    public void confirm(TradeSession s, Player p) {
        if (!valid(s, p) || s.phase != TradeSession.Phase.CONFIRMING) return;
        long delay = plugin.getGameplayConfig().main().getLong("trade.confirm-delay-ms", 2500);
        if (System.currentTimeMillis() - s.confirmOpenedAt < delay) { Msg.err(p, "Check the trade carefully - you can confirm in a moment."); return; }
        s.confirmed.add(p.getUniqueId());
        if (s.confirmed.size() == 2) execute(s); else refresh(s);
    }

    // ==================== completion ====================

    private void execute(TradeSession s) {
        Player pa = Bukkit.getPlayer(s.a), pb = Bukkit.getPlayer(s.b);
        if (pa == null || pb == null) { cancel(s, "A player went offline."); return; }
        var cfg = plugin.getGameplayConfig().main();
        if (cfg.getBoolean("trade.block-in-combat", true) && (plugin.getCombatManager().isTagged(pa) || plugin.getCombatManager().isTagged(pb))) { cancel(s, "A player entered combat."); return; }
        var eco = plugin.getEconomyManager();
        if (!eco.has(pa, s.coinsA) || !eco.has(pb, s.coinsB)) { failBack(s, "A player no longer has the offered coins."); return; }
        if (!InventoryUtil.canFitAll(pa.getInventory(), compact(s.offerB)) ) { failBack(s, pa.getName() + " does not have enough inventory space."); return; }
        if (!InventoryUtil.canFitAll(pb.getInventory(), compact(s.offerA))) { failBack(s, pb.getName() + " does not have enough inventory space."); return; }

        double tax = Math.min(90, Math.max(0, cfg.getDouble("trade.tax-percent", 0)));
        // coins first (both withdrawals were pre-validated; withdraw cannot fail here)
        if (s.coinsA > 0 && !eco.withdraw(s.a, s.coinsA, TxType.TRADE_SENT, "Trade with " + pb.getName())) { failBack(s, "Coin transfer failed."); return; }
        if (s.coinsB > 0 && !eco.withdraw(s.b, s.coinsB, TxType.TRADE_SENT, "Trade with " + pa.getName())) {
            if (s.coinsA > 0) eco.depositRaw(s.a, s.coinsA, TxType.OTHER_IN, "Trade refund");
            failBack(s, "Coin transfer failed."); return;
        }
        if (s.coinsA > 0) eco.depositRaw(s.b, Math.floor(s.coinsA * (1 - tax / 100.0)), TxType.TRADE_RECEIVED, "Trade with " + pa.getName());
        if (s.coinsB > 0) eco.depositRaw(s.a, Math.floor(s.coinsB * (1 - tax / 100.0)), TxType.TRADE_RECEIVED, "Trade with " + pb.getName());

        StringBuilder log = new StringBuilder("[Trade] " + pa.getName() + " <-> " + pb.getName() + ": A gives " + (long) s.coinsA + "c");
        for (ItemStack i : compact(s.offerA)) { pb.getInventory().addItem(i); log.append(' ').append(i.getAmount()).append('x').append(i.getType()); }
        log.append(" | B gives ").append((long) s.coinsB).append('c');
        for (ItemStack i : compact(s.offerB)) { pa.getInventory().addItem(i); log.append(' ').append(i.getAmount()).append('x').append(i.getType()); }
        Arrays.fill(s.offerA, null);
        Arrays.fill(s.offerB, null);
        s.coinsA = s.coinsB = 0;
        s.phase = TradeSession.Phase.DONE;
        if (cfg.getBoolean("trade.log", true)) plugin.getLogger().info(log.toString());
        end(s);
        Msg.ok(pa, "Trade with " + pb.getName() + " completed!");
        Msg.ok(pb, "Trade with " + pa.getName() + " completed!");
        pa.playSound(pa.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        pb.playSound(pb.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        plugin.getProgressManager().add(s.a, Stat.TRADES_COMPLETED, 1);
        plugin.getProgressManager().add(s.b, Stat.TRADES_COMPLETED, 1);
    }

    private void failBack(TradeSession s, String reason) {
        s.resetAgreement();
        for (UUID u : List.of(s.a, s.b)) { Player p = Bukkit.getPlayer(u); if (p != null) Msg.err(p, reason); }
        refresh(s);
    }

    /** Cancel and return everything. Safe to call more than once. */
    public void cancel(TradeSession s, String reason) {
        if (s.phase == TradeSession.Phase.DONE) return;
        s.phase = TradeSession.Phase.DONE;
        for (UUID u : List.of(s.a, s.b)) {
            ItemStack[] offer = s.offerOf(u);
            Player p = Bukkit.getPlayer(u);
            for (int i = 0; i < offer.length; i++) {
                ItemStack it = offer[i];
                if (it == null) continue;
                offer[i] = null;
                if (p != null) plugin.getFeatureStore().giveOrQueue(p, it); else plugin.getFeatureStore().queue(u, it);
            }
            if (p != null) Msg.send(p, "<red>Trade cancelled: <gray>" + reason);
        }
        end(s);
    }

    private void end(TradeSession s) {
        byPlayer.remove(s.a, s);
        byPlayer.remove(s.b, s);
        persistEscrow();
        for (UUID u : List.of(s.a, s.b)) {
            Player p = Bukkit.getPlayer(u);
            if (p != null && !u.equals(s.closing) && p.getOpenInventory().getTopInventory().getHolder(false) instanceof TradeGui) p.closeInventory();
            if (p != null) p.updateInventory();
        }
    }

    /** Merge the escrow array into stackable ItemStacks (preserves each stack as-is; no splitting/merging of meta). */
    private ItemStack[] compact(ItemStack[] offer) {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack i : offer) if (i != null) out.add(i.clone());
        return out.toArray(new ItemStack[0]);
    }

    public void onGuiClosed(TradeSession s, Player p) {
        if (s.phase != TradeSession.Phase.DONE && byPlayer.get(p.getUniqueId()) == s) {
            s.closing = p.getUniqueId();
            cancel(s, p.getName() + " closed the trade window.");
        }
    }

    public void shutdown() {
        for (TradeSession s : new HashSet<>(byPlayer.values())) cancel(s, "The server is restarting.");
    }

    // ==================== maintenance / events ====================

    private void tick() {
        long now = System.currentTimeMillis();
        requests.values().removeIf(r -> r.expires() < now);
        double max = plugin.getGameplayConfig().main().getDouble("trade.max-distance", 20);
        for (TradeSession s : new HashSet<>(byPlayer.values())) {
            Player a = Bukkit.getPlayer(s.a), b = Bukkit.getPlayer(s.b);
            if (a == null || b == null) { cancel(s, "A player went offline."); continue; }
            if (max > 0 && max < 1000 && (!a.getWorld().equals(b.getWorld()) || a.getLocation().distance(b.getLocation()) > max * 2)) cancel(s, "Players moved too far apart.");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        TradeSession s = byPlayer.get(event.getPlayer().getUniqueId());
        if (s != null) cancel(s, event.getPlayer().getName() + " left the server.");
        requests.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        TradeSession s = byPlayer.get(event.getEntity().getUniqueId());
        if (s != null) cancel(s, event.getEntity().getName() + " died.");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        TradeSession s = byPlayer.get(victim.getUniqueId());
        if (s != null && plugin.getGameplayConfig().main().getBoolean("trade.cancel-on-damage", true)) cancel(s, victim.getName() + " was attacked.");
    }

    // ==================== command ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        if (args.length == 0) { Msg.send(p, "Usage: /trade <player> | /trade accept [player] | /trade deny | /trade cancel"); return true; }
        String a0 = args[0].toLowerCase(Locale.ROOT);
        switch (a0) {
            case "accept" -> {
                Request r = requests.get(p.getUniqueId());
                if (r == null || r.expires() < System.currentTimeMillis()) { Msg.err(p, "You have no pending trade request."); return true; }
                Player from = Bukkit.getPlayer(r.from());
                if (from == null) { Msg.err(p, "That player is no longer online."); requests.remove(p.getUniqueId()); return true; }
                accept(p, from);
            }
            case "deny" -> {
                Request r = requests.remove(p.getUniqueId());
                if (r == null) { Msg.err(p, "You have no pending trade request."); return true; }
                Player from = Bukkit.getPlayer(r.from());
                if (from != null) Msg.send(from, "<red>" + Msg.esc(p.getName()) + " declined your trade request.");
                Msg.ok(p, "Trade request declined.");
            }
            case "cancel" -> {
                TradeSession s = byPlayer.get(p.getUniqueId());
                if (s != null) cancel(s, p.getName() + " cancelled the trade.");
                else Msg.err(p, "You are not trading.");
            }
            default -> {
                Player target = Bukkit.getPlayerExact(args[0]);
                if (target == null) { Msg.err(p, "That player is not online."); return true; }
                sendRequest(p, target);
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) { out.addAll(List.of("accept", "deny", "cancel")); for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName()); }
        return out;
    }
}
