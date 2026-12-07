package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.gui.ConfirmGUI;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Clans (<code>/clan</code>, <code>/cc</code>): create, invite/accept/deny, leave, kick, promote/demote, transfer, disband,
 * info/list/top, clan chat, friendly-fire toggle and a shared coin bank. Persisted in clans.yml after every change.
 * Settings (create cost, member cap, name rules) are in gameplay.yml &rarr; clans.*.
 *
 * <p>Roles: LEADER (everything), OFFICER (invite, kick members), MEMBER. Clan-mates cannot damage each other unless the
 * leader enables friendly fire, and cannot claim bounties on each other.</p>
 */
public final class ClanManager implements Listener, CommandExecutor, TabCompleter {
    public enum Role { MEMBER, OFFICER, LEADER }

    /** A clan. */
    public static final class Clan {
        public String tag, name;
        public final Map<UUID, Role> members = new LinkedHashMap<>();
        public long created = System.currentTimeMillis();
        public int kills;
        public boolean friendlyFire;
        public double bank;
        public String key() { return tag.toLowerCase(Locale.ROOT); }
        public UUID leader() { for (Map.Entry<UUID, Role> e : members.entrySet()) if (e.getValue() == Role.LEADER) return e.getKey(); return null; }
    }

    private record Invite(String clanKey, UUID inviter, long expires) { }

    private final UprisingCore plugin;
    private final File file;
    private final Map<String, Clan> clans = new LinkedHashMap<>();
    private final Map<UUID, String> memberIndex = new HashMap<>();
    private final Map<UUID, Invite> invites = new HashMap<>();
    private final Set<UUID> clanChat = new HashSet<>();

    public ClanManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "clans.yml");
        load();
    }

    // ==================== persistence ====================

    private void load() {
        clans.clear();
        memberIndex.clear();
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("clans");
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            ConfigurationSection c = sec.getConfigurationSection(k);
            if (c == null) continue;
            Clan clan = new Clan();
            clan.tag = c.getString("tag", k);
            clan.name = c.getString("name", k);
            clan.created = c.getLong("created", 0);
            clan.kills = c.getInt("kills", 0);
            clan.friendlyFire = c.getBoolean("friendly-fire", false);
            clan.bank = c.getDouble("bank", 0);
            ConfigurationSection m = c.getConfigurationSection("members");
            if (m != null) for (String u : m.getKeys(false)) {
                try {
                    Role r = Role.valueOf(m.getString(u, "MEMBER"));
                    UUID id = UUID.fromString(u);
                    clan.members.put(id, r);
                    memberIndex.put(id, clan.key());
                } catch (IllegalArgumentException ignored) { }
            }
            if (!clan.members.isEmpty() && clan.leader() != null) clans.put(clan.key(), clan);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Clan c : clans.values()) {
            String b = "clans." + c.key();
            y.set(b + ".tag", c.tag); y.set(b + ".name", c.name); y.set(b + ".created", c.created);
            y.set(b + ".kills", c.kills); y.set(b + ".friendly-fire", c.friendlyFire); y.set(b + ".bank", c.bank);
            for (Map.Entry<UUID, Role> e : c.members.entrySet()) y.set(b + ".members." + e.getKey(), e.getValue().name());
        }
        plugin.getAsyncIO().write(file, y.saveToString());
    }

    // ==================== queries ====================

    public Clan clanOf(UUID uuid) { String k = memberIndex.get(uuid); return k == null ? null : clans.get(k); }
    public boolean sameClan(UUID a, UUID b) { String x = memberIndex.get(a); return x != null && x.equals(memberIndex.get(b)); }

    public List<Map.Entry<String, Double>> topClans(int limit) {
        List<Map.Entry<String, Double>> out = new ArrayList<>();
        for (Clan c : clans.values()) if (c.kills > 0) out.add(Map.entry("[" + c.tag + "] " + c.name, (double) c.kills));
        out.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        return new ArrayList<>(out.subList(0, Math.min(limit, out.size())));
    }

    private String nameOf(UUID u) { String n = Bukkit.getOfflinePlayer(u).getName(); return n == null ? "Unknown" : n; }

    private void broadcastClan(Clan c, String mm) {
        for (UUID u : c.members.keySet()) { Player p = Bukkit.getPlayer(u); if (p != null) Msg.send(p, mm); }
    }

    // ==================== events ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Entity d = event.getDamager();
        Player attacker = d instanceof Player p ? p : (d instanceof Projectile pr && pr.getShooter() instanceof Player sp ? sp : null);
        if (attacker == null || attacker.equals(victim)) return;
        Clan c = clanOf(attacker.getUniqueId());
        if (c != null && !c.friendlyFire && sameClan(attacker.getUniqueId(), victim.getUniqueId())) {
            event.setCancelled(true);
            Msg.err(attacker, "Friendly fire is disabled in your clan.");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onKill(PlayerDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer.equals(event.getEntity())) return;
        Clan c = clanOf(killer.getUniqueId());
        if (c == null || sameClan(killer.getUniqueId(), event.getEntity().getUniqueId())) return;
        c.kills++;
        save();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        if (!clanChat.contains(event.getPlayer().getUniqueId())) return;
        Clan c = clanOf(event.getPlayer().getUniqueId());
        if (c == null) { clanChat.remove(event.getPlayer().getUniqueId()); return; }
        event.setCancelled(true);
        sendClanChat(c, event.getPlayer(), PlainTextComponentSerializer.plainText().serialize(event.message()));
    }

    private void sendClanChat(Clan c, Player from, String text) {
        Component line = Msg.mm("<dark_aqua>[Clan] <white>" + Msg.esc(from.getName()) + "<gray>: ").append(Component.text(text));
        for (UUID u : c.members.keySet()) { Player p = Bukkit.getPlayer(u); if (p != null) p.sendMessage(line); }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) { clanChat.remove(event.getPlayer().getUniqueId()); invites.remove(event.getPlayer().getUniqueId()); }

    // ==================== commands ====================

    /** /cc <message> */
    public final class ChatCommand implements CommandExecutor {
        @Override
        public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
            if (!(sender instanceof Player p)) return true;
            Clan c = clanOf(p.getUniqueId());
            if (c == null) { Msg.err(p, "You are not in a clan."); return true; }
            if (args.length == 0) { toggleChat(p); return true; }
            sendClanChat(c, p, String.join(" ", args));
            return true;
        }
    }

    public ChatCommand chatCommand() { return new ChatCommand(); }

    private void toggleChat(Player p) {
        if (clanOf(p.getUniqueId()) == null) { Msg.err(p, "You are not in a clan."); return; }
        if (!clanChat.remove(p.getUniqueId())) { clanChat.add(p.getUniqueId()); Msg.ok(p, "Clan chat ON - your messages go to your clan only."); }
        else Msg.ok(p, "Clan chat OFF.");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("uprisingcore.clan")) { Msg.err(sender, "You do not have permission."); return true; }
        if (args.length == 0) { help(sender); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (sub.equals("list") || sub.equals("top") || sub.equals("info") && !(sender instanceof Player && args.length == 1)) return readOnly(sender, sub, args);
        if (sub.equals("admin")) return admin(sender, args);
        if (!(sender instanceof Player p)) { Msg.err(sender, "Players only."); return true; }
        UUID me = p.getUniqueId();
        Clan mine = clanOf(me);
        var cfg = plugin.getGameplayConfig().main();
        switch (sub) {
            case "create" -> {
                if (mine != null) { Msg.err(p, "Leave your current clan first."); return true; }
                if (args.length < 3) { Msg.err(p, "Usage: /clan create <tag> <name>"); return true; }
                int tmin = cfg.getInt("clans.tag-min", 2), tmax = cfg.getInt("clans.tag-max", 5), nmax = cfg.getInt("clans.name-max", 20);
                String tag = args[1], name = String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                if (!Pattern.matches("[A-Za-z0-9]{" + tmin + "," + tmax + "}", tag)) { Msg.err(p, "Tag must be " + tmin + "-" + tmax + " letters/numbers."); return true; }
                if (!Pattern.matches("[A-Za-z0-9 ]{3," + nmax + "}", name)) { Msg.err(p, "Name must be 3-" + nmax + " letters/numbers/spaces."); return true; }
                for (Clan c : clans.values()) if (c.key().equals(tag.toLowerCase(Locale.ROOT)) || c.name.equalsIgnoreCase(name)) { Msg.err(p, "That tag or name is taken."); return true; }
                double cost = Math.max(0, cfg.getDouble("clans.create-cost", 5000));
                if (!plugin.getEconomyManager().withdraw(me, cost, TxType.CLAN_FEE, "Create clan " + tag)) { Msg.err(p, "Creating a clan costs " + Msg.num((long) cost) + " coins."); return true; }
                Clan c = new Clan();
                c.tag = tag; c.name = name;
                c.members.put(me, Role.LEADER);
                clans.put(c.key(), c);
                memberIndex.put(me, c.key());
                save();
                plugin.getProgressManager().add(me, Stat.CLANS_JOINED, 1);
                Bukkit.getServer().sendMessage(Msg.mm("<dark_aqua>⚔ <white>" + Msg.esc(p.getName()) + " <gray>founded the clan <aqua>[" + Msg.esc(tag) + "] " + Msg.esc(name) + "<gray>!"));
            }
            case "invite" -> {
                if (mine == null) { Msg.err(p, "You are not in a clan."); return true; }
                if (mine.members.get(me) == Role.MEMBER) { Msg.err(p, "Only officers and the leader can invite."); return true; }
                if (args.length < 2) { Msg.err(p, "Usage: /clan invite <player>"); return true; }
                Player t = Bukkit.getPlayerExact(args[1]);
                if (t == null) { Msg.err(p, "That player is not online."); return true; }
                if (clanOf(t.getUniqueId()) != null) { Msg.err(p, "They are already in a clan."); return true; }
                if (mine.members.size() >= cfg.getInt("clans.max-members", 10)) { Msg.err(p, "Your clan is full."); return true; }
                long ttl = Math.max(10, cfg.getLong("clans.invite-seconds", 60)) * 1000L;
                invites.put(t.getUniqueId(), new Invite(mine.key(), me, System.currentTimeMillis() + ttl));
                Msg.ok(p, "Invited " + t.getName() + ".");
                Msg.send(t, "<aqua>" + Msg.esc(p.getName()) + " <gray>invited you to <aqua>[" + Msg.esc(mine.tag) + "] " + Msg.esc(mine.name) + "<gray>. Use <green>/clan accept <gray>or <red>/clan deny<gray>.");
            }
            case "accept" -> {
                Invite inv = invites.get(me);
                if (inv == null || inv.expires() < System.currentTimeMillis()) { Msg.err(p, "You have no pending clan invite."); invites.remove(me); return true; }
                if (mine != null) { Msg.err(p, "Leave your current clan first."); return true; }
                Clan c = clans.get(inv.clanKey());
                if (c == null) { Msg.err(p, "That clan no longer exists."); invites.remove(me); return true; }
                if (c.members.size() >= cfg.getInt("clans.max-members", 10)) { Msg.err(p, "That clan is full."); return true; }
                invites.remove(me);
                c.members.put(me, Role.MEMBER);
                memberIndex.put(me, c.key());
                save();
                plugin.getProgressManager().add(me, Stat.CLANS_JOINED, 1);
                broadcastClan(c, "<green>" + Msg.esc(p.getName()) + " joined the clan!");
            }
            case "deny" -> { invites.remove(me); Msg.ok(p, "Invite declined."); }
            case "leave" -> {
                if (mine == null) { Msg.err(p, "You are not in a clan."); return true; }
                if (mine.members.get(me) == Role.LEADER) {
                    if (mine.members.size() > 1) { Msg.err(p, "Transfer leadership (/clan transfer <player>) or /clan disband first."); return true; }
                    disband(mine, p.getName() + " (last member left)");
                    return true;
                }
                mine.members.remove(me); memberIndex.remove(me); clanChat.remove(me);
                save();
                Msg.ok(p, "You left the clan.");
                broadcastClan(mine, "<yellow>" + Msg.esc(p.getName()) + " left the clan.");
            }
            case "kick" -> {
                if (mine == null || args.length < 2) { Msg.err(p, "Usage: /clan kick <player> (must be in a clan)"); return true; }
                UUID t = plugin.findPlayerUuid(args[1]);
                if (t == null || !mine.members.containsKey(t) || t.equals(me)) { Msg.err(p, "That is not one of your clan members."); return true; }
                Role mine0 = mine.members.get(me), theirs = mine.members.get(t);
                if (mine0 == Role.MEMBER || theirs.ordinal() >= mine0.ordinal()) { Msg.err(p, "You cannot kick that member."); return true; }
                mine.members.remove(t); memberIndex.remove(t); clanChat.remove(t);
                save();
                broadcastClan(mine, "<red>" + Msg.esc(nameOf(t)) + " was kicked by " + Msg.esc(p.getName()) + ".");
                Player kicked = Bukkit.getPlayer(t);
                if (kicked != null) Msg.send(kicked, "<red>You were kicked from your clan.");
            }
            case "promote", "demote" -> {
                if (mine == null || mine.members.get(me) != Role.LEADER || args.length < 2) { Msg.err(p, "Only the leader can do this: /clan " + sub + " <player>"); return true; }
                UUID t = plugin.findPlayerUuid(args[1]);
                if (t == null || !mine.members.containsKey(t) || t.equals(me)) { Msg.err(p, "That is not one of your clan members."); return true; }
                Role r = mine.members.get(t);
                if (sub.equals("promote")) { if (r != Role.MEMBER) { Msg.err(p, "Already an officer (use /clan transfer for leadership)."); return true; } mine.members.put(t, Role.OFFICER); }
                else { if (r != Role.OFFICER) { Msg.err(p, "They are not an officer."); return true; } mine.members.put(t, Role.MEMBER); }
                save();
                broadcastClan(mine, "<aqua>" + Msg.esc(nameOf(t)) + " is now " + mine.members.get(t).name().toLowerCase() + ".");
            }
            case "transfer" -> {
                if (mine == null || mine.members.get(me) != Role.LEADER || args.length < 2) { Msg.err(p, "Only the leader can do this: /clan transfer <player>"); return true; }
                UUID t = plugin.findPlayerUuid(args[1]);
                if (t == null || !mine.members.containsKey(t) || t.equals(me)) { Msg.err(p, "That is not one of your clan members."); return true; }
                mine.members.put(t, Role.LEADER);
                mine.members.put(me, Role.OFFICER);
                save();
                broadcastClan(mine, "<gold>" + Msg.esc(nameOf(t)) + " is the new clan leader.");
            }
            case "disband" -> {
                if (mine == null || mine.members.get(me) != Role.LEADER) { Msg.err(p, "Only the clan leader can disband."); return true; }
                final String key = mine.key();
                new ConfirmGUI(p, "Disband " + mine.tag, "Permanently disband <white>" + mine.name + "<gray>? The bank is lost.",
                    player -> { Clan c = clans.get(key); if (c != null && c.members.get(player.getUniqueId()) == Role.LEADER) disband(c, player.getName()); },
                    player -> Msg.send(player, "<gray>Cancelled.")).open();
            }
            case "chat" -> toggleChat(p);
            case "ff" -> {
                if (mine == null || mine.members.get(me) != Role.LEADER) { Msg.err(p, "Only the leader can toggle friendly fire."); return true; }
                mine.friendlyFire = !mine.friendlyFire;
                save();
                broadcastClan(mine, "Friendly fire is now " + (mine.friendlyFire ? "<red>ON" : "<green>OFF") + "<gray>.");
            }
            case "deposit", "withdraw" -> {
                if (mine == null || args.length < 2) { Msg.err(p, "Usage: /clan " + sub + " <amount>"); return true; }
                double amt = PayCommand.parseAmount(args[1]);
                if (amt <= 0) { Msg.err(p, "Enter a whole amount above zero."); return true; }
                if (sub.equals("deposit")) {
                    if (!plugin.getEconomyManager().withdraw(me, amt, TxType.CLAN_BANK, "Deposit to " + mine.tag)) { Msg.err(p, "You do not have enough coins."); return true; }
                    mine.bank += amt;
                    save();
                    Msg.ok(p, "Deposited " + Msg.num((long) amt) + " coins. Clan bank: " + Msg.num((long) mine.bank));
                } else {
                    if (mine.members.get(me) != Role.LEADER) { Msg.err(p, "Only the leader can withdraw."); return true; }
                    if (mine.bank < amt) { Msg.err(p, "The clan bank only has " + Msg.num((long) mine.bank) + " coins."); return true; }
                    mine.bank -= amt;
                    save();                                  // persist BEFORE paying out
                    plugin.getEconomyManager().depositRaw(me, amt, TxType.CLAN_BANK, "Withdraw from " + mine.tag);
                    Msg.ok(p, "Withdrew " + Msg.num((long) amt) + " coins. Clan bank: " + Msg.num((long) mine.bank));
                }
            }
            case "info" -> { if (mine == null) Msg.err(p, "You are not in a clan."); else info(p, mine); }
            default -> help(sender);
        }
        return true;
    }

    private void disband(Clan c, String by) {
        for (UUID u : c.members.keySet()) { memberIndex.remove(u); clanChat.remove(u); }
        clans.remove(c.key());
        save();
        Bukkit.getServer().sendMessage(Msg.mm("<dark_aqua>⚔ <gray>The clan <aqua>[" + Msg.esc(c.tag) + "] " + Msg.esc(c.name) + " <gray>was disbanded."));
    }

    private boolean readOnly(CommandSender s, String sub, String[] args) {
        switch (sub) {
            case "list" -> {
                Msg.send(s, "<aqua>Clans (" + clans.size() + "):");
                for (Clan c : clans.values()) Msg.raw(s, "<gray> [" + Msg.esc(c.tag) + "] <white>" + Msg.esc(c.name) + " <dark_gray>- <gray>" + c.members.size() + " members, " + c.kills + " kills");
            }
            case "top" -> {
                int i = 1;
                Msg.send(s, "<aqua>Top clans:");
                for (Map.Entry<String, Double> e : topClans(10)) Msg.raw(s, "<gray> " + i++ + ". <white>" + Msg.esc(e.getKey()) + " <dark_gray>- <gold>" + e.getValue().intValue() + " kills");
            }
            default -> {
                if (args.length < 2) { Msg.err(s, "Usage: /clan info <tag|player>"); return true; }
                Clan c = clans.get(args[1].toLowerCase(Locale.ROOT));
                if (c == null) { UUID u = plugin.findPlayerUuid(args[1]); if (u != null) c = clanOf(u); }
                if (c == null) Msg.err(s, "Clan not found."); else info(s, c);
            }
        }
        return true;
    }

    private void info(CommandSender s, Clan c) {
        Msg.send(s, "<aqua>[" + Msg.esc(c.tag) + "] " + Msg.esc(c.name) + " <gray>- kills <white>" + c.kills + "<gray>, bank <gold>" + Msg.num((long) c.bank)
            + "<gray>, friendly fire " + (c.friendlyFire ? "<red>on" : "<green>off"));
        for (Role r : new Role[]{Role.LEADER, Role.OFFICER, Role.MEMBER}) {
            List<String> names = new ArrayList<>();
            for (Map.Entry<UUID, Role> e : c.members.entrySet()) if (e.getValue() == r) names.add((Bukkit.getPlayer(e.getKey()) != null ? "<green>" : "<gray>") + Msg.esc(nameOf(e.getKey())));
            if (!names.isEmpty()) Msg.raw(s, "<dark_gray> " + r.name().toLowerCase() + ": " + String.join("<gray>, ", names));
        }
    }

    private boolean admin(CommandSender s, String[] args) {
        if (!s.hasPermission("uprisingcore.clan.admin")) { Msg.err(s, "You do not have permission."); return true; }
        if (args.length >= 3 && args[1].equalsIgnoreCase("disband")) {
            Clan c = clans.get(args[2].toLowerCase(Locale.ROOT));
            if (c == null) { Msg.err(s, "Clan not found."); return true; }
            disband(c, s.getName());
            Msg.ok(s, "Disbanded.");
        } else Msg.send(s, "Usage: /clan admin disband <tag>");
        return true;
    }

    private void help(CommandSender s) {
        Msg.send(s, "/clan create <tag> <name> | invite | accept | deny | leave | kick | promote | demote | transfer | disband");
        Msg.send(s, "/clan info [tag] | list | top | chat | ff | deposit <n> | withdraw <n>   -   /cc <message>");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) return List.of("create", "invite", "accept", "deny", "leave", "kick", "promote", "demote", "transfer", "disband", "info", "list", "top", "chat", "ff", "deposit", "withdraw");
        List<String> out = new ArrayList<>();
        if (args.length == 2 && List.of("invite", "kick", "promote", "demote", "transfer").contains(args[0].toLowerCase(Locale.ROOT)))
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        if (args.length == 2 && args[0].equalsIgnoreCase("info")) for (Clan c : clans.values()) out.add(c.tag);
        return out;
    }
}
