package com.uprisingmc.core.weaponshop;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.util.MessageUtil;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.Arrays;
import java.util.List;

public final class WeaponShopCommand implements CommandExecutor, TabCompleter {
    private final UprisingCore plugin;
    public WeaponShopCommand(UprisingCore plugin) { this.plugin = plugin; }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) { MessageUtil.send(sender, "<red>Players only."); return true; }
            if (!player.hasPermission("uprisingcore.weaponshop")) { MessageUtil.send(player, "<red>You do not have permission."); return true; }
            new WeaponShopGUI(plugin, player).open(); return true;
        }
        if (!sender.hasPermission("uprisingcore.weaponshop.admin")) { MessageUtil.send(sender, "<red>You do not have permission."); return true; }
        switch (args[0].toLowerCase()) {
            case "add" -> {
                if (args.length < 5) { MessageUtil.send(sender, "<red>Usage: /weaponshop add <id> <material> <amount> <price> [display name]"); return true; }
                if (!args[1].matches("[A-Za-z0-9_-]+")) { MessageUtil.send(sender, "<red>Trade IDs may only contain letters, numbers, _ and -."); return true; }
                Material material = Material.matchMaterial(args[2]);
                if (material == null || material.isAir()) { MessageUtil.send(sender, "<red>Invalid item material."); return true; }
                try {
                    int amount = Integer.parseInt(args[3]); double price = Double.parseDouble(args[4]);
                    if (amount < 1 || amount > material.getMaxStackSize() || price < 0 || !Double.isFinite(price)) throw new NumberFormatException();
                    String name = args.length > 5 ? String.join(" ", Arrays.copyOfRange(args, 5, args.length)) : "<white>" + material.name().replace('_', ' ');
                    boolean added = plugin.getWeaponShopManager().add(new WeaponTrade(args[1].toLowerCase(), material, amount, price, name));
                    MessageUtil.send(sender, added ? "<green>Trade added to WeaponShop." : "<red>That trade ID already exists.");
                } catch (NumberFormatException ex) { MessageUtil.send(sender, "<red>Amount or price is invalid."); }
            }
            case "remove" -> {
                if (args.length != 2) { MessageUtil.send(sender, "<red>Usage: /weaponshop remove <id>"); return true; }
                MessageUtil.send(sender, plugin.getWeaponShopManager().remove(args[1]) ? "<green>Trade removed." : "<red>Trade not found.");
            }
            case "edit" -> {
                if (args.length == 3) {
                    try { double price = Double.parseDouble(args[2]); MessageUtil.send(sender, plugin.getWeaponShopManager().setPrice(args[1], price) ? "<green>Trade price updated." : "<red>Trade not found or invalid price."); }
                    catch (NumberFormatException ex) { MessageUtil.send(sender, "<red>Price must be a number."); }
                    return true;
                }
                if (args.length < 5) { MessageUtil.send(sender, "<red>Usage: /weaponshop edit <id> <material> <amount> <price> [display name]"); return true; }
                WeaponTrade old = plugin.getWeaponShopManager().get(args[1]);
                Material material = Material.matchMaterial(args[2]);
                if (old == null || material == null || material.isAir()) { MessageUtil.send(sender, "<red>Trade or material not found."); return true; }
                try {
                    int amount = Integer.parseInt(args[3]); double price = Double.parseDouble(args[4]);
                    if (amount < 1 || amount > material.getMaxStackSize() || price < 0 || !Double.isFinite(price)) throw new NumberFormatException();
                    String name = args.length > 5 ? String.join(" ", Arrays.copyOfRange(args, 5, args.length)) : old.name();
                    boolean updated = plugin.getWeaponShopManager().update(new WeaponTrade(old.id(), material, amount, price, name));
                    MessageUtil.send(sender, updated ? "<green>Trade updated." : "<red>Could not update trade.");
                } catch (NumberFormatException ex) { MessageUtil.send(sender, "<red>Amount or price is invalid."); }
            }
            case "list" -> {
                MessageUtil.send(sender, "<gold>WeaponShop trades:");
                for (WeaponTrade trade : plugin.getWeaponShopManager().getTrades()) MessageUtil.send(sender, "<gray>- <white>" + trade.id() + " <dark_gray>| <yellow>" + trade.material().name() + " x" + trade.amount() + " <dark_gray>| <gold>" + plugin.getEconomyManager().format(trade.price()));
            }
            case "reload" -> { plugin.getWeaponShopManager().load(); MessageUtil.send(sender, "<green>WeaponShop reloaded."); }
            default -> MessageUtil.send(sender, "<gold>Usage: /weaponshop [add|edit|remove|list|reload]");
        }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) return List.of("add", "edit", "remove", "list", "reload").stream().filter(s -> s.startsWith(args[0].toLowerCase())).toList();
        if (args.length == 3 && args[0].equalsIgnoreCase("add")) return Arrays.stream(Material.values()).filter(m -> !m.isAir()).map(m -> m.name().toLowerCase()).filter(s -> s.startsWith(args[2].toLowerCase())).limit(30).toList();
        return List.of();
    }
}
