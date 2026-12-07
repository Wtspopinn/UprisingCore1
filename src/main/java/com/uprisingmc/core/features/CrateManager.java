package com.uprisingmc.core.features;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.InventoryUtil;
import org.bukkit.*;
import org.bukkit.block.Block;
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
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Crates with physical keys, rarities and configurable rewards (crates.yml).
 *
 * <ul>
 *   <li><b>Keys</b> are real items tagged with a persistent-data crate id. They can be traded, stored in vaults, bought in the
 *       coin shop (category "keys") and won from other crates (reward {@code key: <crate>}).</li>
 *   <li><b>Crates</b> are placed blocks (<code>/crate set &lt;id&gt;</code>, stored in crate-locations.yml). Right-click opens with a
 *       key, left-click previews the prizes with their drop chance.</li>
 *   <li><b>Anti-duplication:</b> the prize is rolled and the inventory space is checked BEFORE anything is taken; the key is then
 *       removed from the exact inventory slot (verified) and the prize is paid in the same tick. The animation is cosmetic only,
 *       so closing it, disconnecting or crashing cannot repeat or lose a prize. Crate blocks are protected from breaking,
 *       explosions and pistons; key items cannot be placed as blocks.</li>
 * </ul>
 */
public final class CrateManager implements Listener, CommandExecutor, TabCompleter {

    /** A prize inside a crate. */
    public record CrateReward(String id, String rarity, double weight, ItemStack display, Reward reward, boolean announce) { }

    /** A crate definition. */
    public static final class Crate {
        public final String id;
        public String name;
        public Map<String, Object> keyItem = new LinkedHashMap<>();
        public boolean shopEnabled;
        public double shopPrice;
        public final List<CrateReward> rewards = new ArrayList<>();
        Crate(String id) { this.id = id; }
        public double totalWeight() { double t = 0; for (CrateReward r : rewards) t += Math.max(0, r.weight()); return t; }
    }

    private final UprisingCore plugin;
    private final NamespacedKey keyTag;
    private final Map<String, Crate> crates = new LinkedHashMap<>();
    /** "world;x;y;z" -> crate id */
    private final Map<String, String> locations = new HashMap<>();
    private final Set<UUID> busy = new HashSet<>();
    private final Map<UUID, Long> lastOpen = new HashMap<>();
    private final File locationFile;

    public CrateManager(UprisingCore plugin) {
        this.plugin = plugin;
        this.keyTag = new NamespacedKey(plugin, "crate_key");
        this.locationFile = new File(plugin.getDataFolder(), "crate-locations.yml");
        load();
        loadLocations();
        bootstrapShop();
    }

    // ==================== config ====================

    public void load() {
        crates.clear();
        YamlConfiguration cfg = plugin.getGameplayConfig().get("crates.yml");
        ConfigurationSection sec = cfg.getConfigurationSection("crates");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection cs = sec.getConfigurationSection(id);
            if (cs == null) continue;
            Crate crate = new Crate(id.toLowerCase(Locale.ROOT));
            crate.name = cs.getString("name", id);
            ConfigurationSection key = cs.getConfigurationSection("key");
            if (key != null) crate.keyItem.putAll(key.getValues(false));
            crate.keyItem.putIfAbsent("material", "TRIPWIRE_HOOK");
            crate.keyItem.putIfAbsent("name", crate.name + " <white>Key");
            crate.shopEnabled = cs.getBoolean("shop.enabled", false);
            crate.shopPrice = Math.max(0, cs.getDouble("shop.price", 0));
            ConfigurationSection rs = cs.getConfigurationSection("rewards");
            if (rs != null) for (String rid : rs.getKeys(false)) {
                ConfigurationSection r = rs.getConfigurationSection(rid);
                if (r == null) continue;
                Reward reward = Reward.parse(r.getConfigurationSection("reward"));
                if (reward.isEmpty()) { plugin.getLogger().warning("Crate " + id + " reward " + rid + " is empty; skipped."); continue; }
                ItemStack display = r.isConfigurationSection("display")
                    ? ItemParser.parse(r.getConfigurationSection("display"))
                    : new ItemStack(reward.iconMaterial());
                if (!r.isConfigurationSection("display") || !r.contains("display.name")) {
                    ItemMeta dm = display.getItemMeta();
                    if (dm != null) { dm.displayName(Msg.item("<white>" + rid.replace('_', ' '))); display.setItemMeta(dm); }
                }
                crate.rewards.add(new CrateReward(rid, r.getString("rarity", "COMMON").toUpperCase(Locale.ROOT),
                    r.getDouble("weight", 1), display, reward, r.getBoolean("announce", false)));
            }
            crates.put(crate.id, crate);
        }
        plugin.getLogger().info("[Crates] Loaded " + crates.size() + " crate(s).");
    }

    public Collection<Crate> getCrates() { return crates.values(); }
    public Crate getCrate(String id) { return id == null ? null : crates.get(id.toLowerCase(Locale.ROOT)); }

    public String rarityName(String rarity) {
        return plugin.getGameplayConfig().get("crates.yml").getString("rarities." + rarity + ".name", "<white>" + rarity);
    }

    public String rarityColor(String rarity) {
        return plugin.getGameplayConfig().get("crates.yml").getString("rarities." + rarity + ".color", "<white>");
    }

    /** Adds a "keys" category to the coin shop the first time (never re-adds it if an admin removes it). */
    private void bootstrapShop() {
        YamlConfiguration crateCfg = plugin.getGameplayConfig().get("crates.yml");
        var shop = plugin.getConfigManager().getShop();
        boolean done = crateCfg.getBoolean("internal.shop-bootstrapped", false);
        if (done || shop.isConfigurationSection("categories.keys")) return;
        boolean any = false;
        shop.set("categories.keys.name", "<light_purple>🗝 Crate Keys");
        shop.set("categories.keys.icon", "TRIPWIRE_HOOK");
        for (Crate c : crates.values()) {
            if (!c.shopEnabled) continue;
            String base = "categories.keys.items." + c.id + "_key";
            shop.set(base + ".material", String.valueOf(c.keyItem.getOrDefault("material", "TRIPWIRE_HOOK")));
            shop.set(base + ".amount", 1);
            shop.set(base + ".price", c.shopPrice);
            shop.set(base + ".name", String.valueOf(c.keyItem.get("name")));
            shop.set(base + ".lore", List.of("<gray>A physical key for the " + c.name + "<gray>."));
            shop.set(base + ".crate-key", c.id);
            shop.set(base + ".enabled", true);
            any = true;
        }
        if (!any) shop.set("categories.keys", null);
        else {
            plugin.getConfigManager().saveShop();
            plugin.getShopManager().load();
        }
        crateCfg.set("internal.shop-bootstrapped", true);
        plugin.getGameplayConfig().save("crates.yml");
    }

    // ==================== keys ====================

    /** Build a stack of {@code amount} keys (capped at the material's stack size), or null for an unknown crate. */
    public ItemStack createKey(String crateId, int amount) {
        Crate c = getCrate(crateId);
        if (c == null) return null;
        ItemStack key = ItemParser.parse(c.keyItem);
        key.setAmount(Math.max(1, Math.min(amount, key.getMaxStackSize())));
        ItemMeta meta = key.getItemMeta();
        meta.getPersistentDataContainer().set(keyTag, PersistentDataType.STRING, c.id);
        key.setItemMeta(meta);
        return key;
    }

    public String keyCrateId(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(keyTag, PersistentDataType.STRING);
    }

    public boolean isKey(ItemStack item) { return keyCrateId(item) != null; }

    /** Give (possibly several stacks of) keys; whatever does not fit is queued. */
    public void giveKeys(Player player, String crateId, int amount) {
        int left = amount;
        while (left > 0) {
            ItemStack stack = createKey(crateId, left);
            if (stack == null) return;
            left -= stack.getAmount();
            plugin.getFeatureStore().giveOrQueue(player, stack);
        }
    }

    private int findKeySlot(Player p, String crateId) {
        PlayerInventory inv = p.getInventory();
        int hand = inv.getHeldItemSlot();
        if (crateId.equals(keyCrateId(inv.getItem(hand)))) return hand;
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length; i++) if (crateId.equals(keyCrateId(contents[i]))) return i;
        return -1;
    }

    // ==================== opening ====================

    public CrateReward roll(Crate crate) {
        double total = crate.totalWeight();
        if (total <= 0) return null;
        double r = ThreadLocalRandom.current().nextDouble(total);
        for (CrateReward cr : crate.rewards) {
            r -= Math.max(0, cr.weight());
            if (r < 0) return cr;
        }
        return crate.rewards.get(crate.rewards.size() - 1);
    }

    /** Attempt to open the crate with a key from the player's inventory. */
    public void tryOpen(Player p, Crate crate) {
        YamlConfiguration cfg = plugin.getGameplayConfig().get("crates.yml");
        if (!p.hasPermission("uprisingcore.crate.use")) { Msg.err(p, "You do not have permission to open crates."); return; }
        if (busy.contains(p.getUniqueId())) return;
        long now = System.currentTimeMillis();
        if (now - lastOpen.getOrDefault(p.getUniqueId(), 0L) < 1000) return;
        if (cfg.getBoolean("settings.block-in-combat", true) && plugin.getCombatManager().isTagged(p)) {
            Msg.err(p, "You cannot open crates while in combat."); return;
        }
        if (plugin.getTradeManager() != null && plugin.getTradeManager().isTrading(p)) { Msg.err(p, "Finish your trade first."); return; }
        int slot = findKeySlot(p, crate.id);
        if (slot < 0) { Msg.err(p, "You need a " + "<white>" + crate.name + " Key<red>. Buy one in <white>/shop<red>."); new CratePreviewGui(plugin, p, crate, 0).open(); return; }

        CrateReward won = roll(crate);
        if (won == null) { Msg.err(p, "This crate has no rewards configured."); return; }

        // Space check BEFORE taking anything: a failed open never consumes the key.
        List<ItemStack> need = new ArrayList<>();
        for (ItemStack i : won.reward().items) need.add(i.clone());
        if (won.reward().keyCrate != null) {
            ItemStack k = createKey(won.reward().keyCrate, won.reward().keyAmount);
            if (k != null) need.add(k);
        }
        if (!need.isEmpty() && !InventoryUtil.canFitAll(p.getInventory(), need.toArray(new ItemStack[0]))) {
            Msg.err(p, "Make room in your inventory before opening this crate."); return;
        }

        // Consume exactly one key from the verified slot.
        PlayerInventory inv = p.getInventory();
        ItemStack stack = inv.getItem(slot);
        if (stack == null || !crate.id.equals(keyCrateId(stack)) || stack.getAmount() < 1) return;
        if (stack.getAmount() == 1) inv.setItem(slot, null); else stack.setAmount(stack.getAmount() - 1);

        lastOpen.put(p.getUniqueId(), now);
        plugin.getRewardService().grant(p.getUniqueId(), won.reward(), TxType.CRATE_REWARD, "Crate: " + crate.id);
        plugin.getProgressManager().add(p.getUniqueId(), Stat.CRATES_OPENED, 1);

        String rarityLabel = rarityName(won.rarity());
        Msg.send(p, "<gray>You opened the " + crate.name + "<gray> and received <white>" + won.id().replace('_', ' ') + " " + rarityLabel + "<gray>!");
        if (won.announce() || cfg.getStringList("settings.announce-rarities").contains(won.rarity())) {
            Bukkit.getServer().sendMessage(Msg.mm("<gold>✦ <white>" + Msg.esc(p.getName()) + " <gray>won <white>" + won.id().replace('_', ' ')
                + " " + rarityLabel + " <gray>from the " + crate.name + "<gray>!"));
        }
        if (cfg.getBoolean("settings.animation", true)) {
            busy.add(p.getUniqueId());
            new CrateAnimationGui(plugin, p, crate, won, () -> busy.remove(p.getUniqueId())).start();
        } else {
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        }
    }

    // ==================== locations ====================

    private static String locKey(Block b) { return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ(); }

    private void loadLocations() {
        locations.clear();
        if (!locationFile.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(locationFile);
        ConfigurationSection s = y.getConfigurationSection("crates");
        if (s != null) for (String k : s.getKeys(false)) locations.put(k.replace('|', ';'), s.getString(k));
    }

    private void saveLocations() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, String> e : locations.entrySet()) y.set("crates." + e.getKey().replace(';', '|'), e.getValue());
        plugin.getAsyncIO().write(locationFile, y.saveToString());
    }

    public String crateAt(Block b) { return locations.get(locKey(b)); }
    public boolean isCrateBlock(Block b) { return locations.containsKey(locKey(b)); }

    // ==================== listeners ====================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null) return;
        String id = crateAt(event.getClickedBlock());
        if (id == null) return;
        event.setCancelled(true);                       // never open the underlying container
        if (event.getHand() != EquipmentSlot.HAND) return;
        Crate crate = getCrate(id);
        Player p = event.getPlayer();
        if (crate == null) { Msg.err(p, "This crate is not configured."); return; }
        if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) tryOpen(p, crate);
        else if (event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK) new CratePreviewGui(plugin, p, crate, 0).open();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (isCrateBlock(event.getBlock())) {
            event.setCancelled(true);
            Msg.err(event.getPlayer(), "This is a crate. Admins can remove it with /crate remove.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) { event.blockList().removeIf(this::isCrateBlock); }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) { event.blockList().removeIf(this::isCrateBlock); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) { for (Block b : event.getBlocks()) if (isCrateBlock(b)) { event.setCancelled(true); return; } }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) { for (Block b : event.getBlocks()) if (isCrateBlock(b)) { event.setCancelled(true); return; } }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isKey(event.getItemInHand())) { event.setCancelled(true); Msg.err(event.getPlayer(), "Crate keys cannot be placed."); }
    }

    // ==================== command ====================

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) { help(sender); return true; }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> {
                Msg.send(sender, "Crates: <white>" + (crates.isEmpty() ? "none" : String.join(", ", crates.keySet())) + "<gray> | placed: <white>" + locations.size());
            }
            case "preview" -> {
                if (!(sender instanceof Player p)) return true;
                if (args.length < 2 || getCrate(args[1]) == null) { Msg.err(p, "Usage: /crate preview <crate>"); return true; }
                new CratePreviewGui(plugin, p, getCrate(args[1]), 0).open();
            }
            case "keys" -> {
                if (!(sender instanceof Player p)) return true;
                Map<String, Integer> counts = new TreeMap<>();
                for (ItemStack i : p.getInventory().getStorageContents()) { String id = keyCrateId(i); if (id != null) counts.merge(id, i.getAmount(), Integer::sum); }
                Msg.send(p, counts.isEmpty() ? "You have no crate keys." : "Your keys: <white>" + counts);
            }
            case "give" -> {
                if (!sender.hasPermission("uprisingcore.crate.admin.give")) { Msg.err(sender, "You do not have permission."); return true; }
                if (args.length < 3) { Msg.err(sender, "Usage: /crate give <player> <crate> [amount]"); return true; }
                Player target = Bukkit.getPlayerExact(args[1]);
                Crate crate = getCrate(args[2]);
                int amount = args.length > 3 ? parseAmount(args[3]) : 1;
                if (target == null || crate == null || amount <= 0) { Msg.err(sender, "Unknown player/crate or invalid amount (1-2304)."); return true; }
                giveKeys(target, crate.id, amount);
                Msg.ok(sender, "Gave " + amount + " " + crate.id + " key(s) to " + target.getName() + ".");
                Msg.send(target, "<green>You received <white>" + amount + "x " + crate.id + " key<green>.");
            }
            case "giveall" -> {
                if (!sender.hasPermission("uprisingcore.crate.admin.give")) { Msg.err(sender, "You do not have permission."); return true; }
                if (args.length < 2) { Msg.err(sender, "Usage: /crate giveall <crate> [amount]"); return true; }
                Crate crate = getCrate(args[1]);
                int amount = args.length > 2 ? parseAmount(args[2]) : 1;
                if (crate == null || amount <= 0) { Msg.err(sender, "Unknown crate or invalid amount (1-2304)."); return true; }
                for (Player t : Bukkit.getOnlinePlayers()) giveKeys(t, crate.id, amount);
                Msg.ok(sender, "Gave " + amount + " " + crate.id + " key(s) to everyone online.");
            }
            case "set", "remove" -> {
                if (!sender.hasPermission("uprisingcore.crate.admin")) { Msg.err(sender, "You do not have permission."); return true; }
                if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
                Block target = p.getTargetBlockExact(6);
                if (target == null) { Msg.err(p, "Look at a block within 6 blocks."); return true; }
                if (sub.equals("set")) {
                    Crate crate = args.length > 1 ? getCrate(args[1]) : null;
                    if (crate == null) { Msg.err(p, "Usage: /crate set <crate>"); return true; }
                    locations.put(locKey(target), crate.id);
                    saveLocations();
                    Msg.ok(p, "That block is now a " + crate.id + " crate.");
                } else {
                    if (locations.remove(locKey(target)) == null) { Msg.err(p, "That block is not a crate."); return true; }
                    saveLocations();
                    Msg.ok(p, "Crate removed.");
                }
            }
            case "reload" -> {
                if (!sender.hasPermission("uprisingcore.crate.admin")) { Msg.err(sender, "You do not have permission."); return true; }
                plugin.getGameplayConfig().reload();
                load();
                Msg.ok(sender, "Crates reloaded.");
            }
            default -> help(sender);
        }
        return true;
    }

    private int parseAmount(String s) { try { int n = Integer.parseInt(s); return n >= 1 && n <= 2304 ? n : -1; } catch (NumberFormatException e) { return -1; } }

    private void help(CommandSender s) {
        Msg.send(s, "/crate list | preview <crate> | keys");
        if (s.hasPermission("uprisingcore.crate.admin")) Msg.send(s, "/crate set <crate> | remove | reload | give <player> <crate> [n] | giveall <crate> [n]");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) return List.of("list", "preview", "keys", "give", "giveall", "set", "remove", "reload");
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2 && (sub.equals("preview") || sub.equals("giveall") || sub.equals("set"))) return new ArrayList<>(crates.keySet());
        if (args.length == 2 && sub.equals("give")) { List<String> n = new ArrayList<>(); for (Player p : Bukkit.getOnlinePlayers()) n.add(p.getName()); return n; }
        if (args.length == 3 && sub.equals("give")) return new ArrayList<>(crates.keySet());
        return List.of();
    }
}
