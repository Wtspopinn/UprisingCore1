package com.uprisingmc.core.kits;

import com.uprisingmc.core.UprisingCore;
import com.uprisingmc.core.player.PlayerData;
import com.uprisingmc.core.util.MessageUtil;
import com.uprisingmc.core.util.TimeUtil;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

public class KitsCommand implements CommandExecutor, TabCompleter {

    private final UprisingCore plugin;

    public KitsCommand(UprisingCore plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd,
                             @NotNull String label, @NotNull String[] args) {

        if (!(sender instanceof Player player)) {
            MessageUtil.send(sender, "<red>This command is player-only.");
            return true;
        }

        if (!player.hasPermission("uprisingcore.kits")) {
            MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
            return true;
        }

        // /kit <name>
        if (cmd.getName().equalsIgnoreCase("kit")) {
            if (args.length == 0) {
                new KitsGUI(plugin, player, 0).open();
                return true;
            }
            claimKitByName(player, args[0]);
            return true;
        }

        // /kits
        if (args.length == 0) {
            new KitsGUI(plugin, player, 0).open();
            return true;
        }

        // /kits editor
        if (args[0].equalsIgnoreCase("editor")) {
            if (!player.hasPermission("uprisingcore.kits.editor")) {
                MessageUtil.send(player, plugin.getConfigManager().getMessage("no-permission"));
                return true;
            }
            new KitsEditorGUI(plugin, player, 0).open();
            return true;
        }

        // /kits <name> → claim kit
        claimKitByName(player, args[0]);
        return true;
    }

    private void claimKitByName(Player player, String kitId) {
        KitManager.ClaimResult result = plugin.getKitManager().claimKit(player, kitId);
        switch (result) {
            case SUCCESS -> MessageUtil.send(player,
                plugin.getConfigManager().getMessage("kits.claimed",
                    "{kit}", plugin.getKitManager().getKit(kitId).getName()));
            case NOT_FOUND -> MessageUtil.send(player,
                plugin.getConfigManager().getMessage("kits.not-found", "{kit}", kitId));
            case DISABLED -> MessageUtil.send(player,
                plugin.getConfigManager().getMessage("kits.disabled", "{kit}", kitId));
            case ON_COOLDOWN -> {
                PlayerData data = plugin.getPlayerDataManager().getPlayerData(player);
                long rem = data != null ? data.getKitCooldownRemaining(kitId) : 0;
                MessageUtil.send(player, plugin.getConfigManager().getMessage("kits.on-cooldown",
                    "{time}", TimeUtil.formatDuration(rem)));
            }
            case CANNOT_AFFORD -> MessageUtil.send(player,
                plugin.getConfigManager().getMessage("kits.cannot-afford"));
            case NO_PERMISSION -> MessageUtil.send(player,
                plugin.getConfigManager().getMessage("kits.no-permission"));
            case INVENTORY_FULL -> MessageUtil.send(player,
                plugin.getConfigManager().getMessage("kits.inventory-full"));
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd,
                                      @NotNull String label, @NotNull String[] args) {
        List<String> completions = new ArrayList<>();
        if (args.length == 1) {
            String partial = args[0].toLowerCase();
            if (cmd.getName().equalsIgnoreCase("kits")) {
                if ("editor".startsWith(partial)) completions.add("editor");
            }
            plugin.getKitManager().getEnabledKits().stream()
                .map(Kit::getId)
                .filter(id -> id.startsWith(partial))
                .forEach(completions::add);
        }
        return completions;
    }
}
