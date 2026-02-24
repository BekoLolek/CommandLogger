package dev.bekololek.commandlogger.commands;

import dev.bekololek.commandlogger.Main;
import dev.bekololek.commandlogger.managers.DatabaseManager;
import dev.bekololek.commandlogger.managers.LogViewerManager;
import dev.bekololek.commandlogger.managers.StatsManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class CommandLoggerCommand implements CommandExecutor, TabCompleter {

    private final Main plugin;
    private final DatabaseManager databaseManager;
    private final LogViewerManager logViewerManager;
    private final StatsManager statsManager;

    public CommandLoggerCommand(Main plugin, DatabaseManager databaseManager,
                                 LogViewerManager logViewerManager, StatsManager statsManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.logViewerManager = logViewerManager;
        this.statsManager = statsManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender, label);
            return true;
        }

        switch (args[0].toLowerCase()) {

            case "reload" -> {
                if (!sender.hasPermission("commandlogger.admin")) {
                    sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
                    return true;
                }
                plugin.reloadConfig();
                plugin.loadItemConfig();
                databaseManager.reload();
                sender.sendMessage(Component.text("CommandLogger config reloaded.", NamedTextColor.GREEN));
            }

            case "view" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(Component.text("Only players can use this command.", NamedTextColor.RED));
                    return true;
                }
                if (!player.hasPermission("commandlogger.view")) {
                    player.sendMessage(Component.text("No permission.", NamedTextColor.RED));
                    return true;
                }

                String playerFilter = null;
                String commandFilter = null;
                int hoursAgo = -1;

                for (int i = 1; i < args.length; i++) {
                    String arg = args[i];
                    if (arg.startsWith("player:")) {
                        playerFilter = arg.substring(7);
                    } else if (arg.startsWith("command:")) {
                        commandFilter = arg.substring(8);
                    } else if (arg.startsWith("hours:")) {
                        try {
                            hoursAgo = Integer.parseInt(arg.substring(6));
                        } catch (NumberFormatException ignored) {
                            sender.sendMessage(Component.text("Invalid hours value.", NamedTextColor.RED));
                            return true;
                        }
                    }
                }

                logViewerManager.openViewer(player, playerFilter, commandFilter, hoursAgo);
            }

            case "stats" -> handleStats(sender, label, args);

            default -> sendUsage(sender, label);
        }
        return true;
    }

    // ── Stats subcommand ───────────────────────────────────────────────────────

    private void handleStats(CommandSender sender, String label, String[] args) {
        if (!sender.hasPermission("commandlogger.stats")) {
            sender.sendMessage(Component.text("No permission.", NamedTextColor.RED));
            return;
        }

        // /commandlogger stats top [stat]
        if (args.length >= 2 && args[1].equalsIgnoreCase("top")) {
            String statName = args.length >= 3 ? args[2].toLowerCase() : "commands_logged";
            if (!StatsManager.leaderboardStats().contains(statName)) {
                sender.sendMessage(Component.text("Unknown stat. Available: "
                        + String.join(", ", StatsManager.leaderboardStats()), NamedTextColor.RED));
                return;
            }
            List<Map.Entry<String, Number>> top = statsManager.getTopPlayers(statName, 10);
            sender.sendMessage(Component.text("--- Top " + StatsManager.statLabel(statName) + " ---",
                    NamedTextColor.GOLD));
            if (top.isEmpty()) {
                sender.sendMessage(Component.text("  No data yet.", NamedTextColor.GRAY));
                return;
            }
            for (int i = 0; i < top.size(); i++) {
                Map.Entry<String, Number> entry = top.get(i);
                sender.sendMessage(Component.text("  " + (i + 1) + ". " + entry.getKey()
                        + " - " + entry.getValue(), NamedTextColor.AQUA));
            }
            return;
        }

        // /commandlogger stats <player>
        if (args.length >= 2) {
            if (!sender.hasPermission("commandlogger.stats.others")) {
                sender.sendMessage(Component.text("No permission to view other players' stats.",
                        NamedTextColor.RED));
                return;
            }
            @SuppressWarnings("deprecation")
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
            if (!target.hasPlayedBefore() && !target.isOnline()) {
                sender.sendMessage(Component.text("Player '" + args[1] + "' not found.",
                        NamedTextColor.RED));
                return;
            }
            showPlayerStats(sender, target.getUniqueId(),
                    target.getName() != null ? target.getName() : args[1]);
            return;
        }

        // /commandlogger stats (own)
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Component.text("Usage: /" + label + " stats <player>",
                    NamedTextColor.YELLOW));
            return;
        }
        showPlayerStats(sender, player.getUniqueId(), player.getName());
    }

    private void showPlayerStats(CommandSender sender, UUID uuid, String name) {
        sender.sendMessage(Component.text("--- " + name + "'s Command Stats ---", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("  Commands Logged: "
                + statsManager.getPlayerStat(uuid, "commands_logged"), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("  Unique Commands: "
                + statsManager.getPlayerStat(uuid, "unique_commands"), NamedTextColor.AQUA));
        sender.sendMessage(Component.text("  Most Used Command: "
                + statsManager.getPlayerStat(uuid, "most_used_command"), NamedTextColor.AQUA));

        // Global highlights
        sender.sendMessage(Component.text("--- Global ---", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("  Total Logged: "
                + statsManager.getGlobalStat("total_commands_logged"), NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  Most Active: "
                + statsManager.getGlobalStat("most_active_player"), NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  Most Used Command: "
                + statsManager.getGlobalStat("most_used_command"), NamedTextColor.YELLOW));
    }

    private void sendUsage(CommandSender sender, String label) {
        sender.sendMessage(Component.text("CommandLogger commands:", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("  /" + label + " view [player:<name>] [command:<text>] [hours:<n>]"
                + " - Browse command logs", NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /" + label + " stats         - View command statistics",
                NamedTextColor.YELLOW));
        sender.sendMessage(Component.text("  /" + label + " reload        - Reload config [admin]",
                NamedTextColor.YELLOW));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>();
            if (sender.hasPermission("commandlogger.admin")) options.add("reload");
            if (sender.hasPermission("commandlogger.view")) options.add("view");
            if (sender.hasPermission("commandlogger.stats")) options.add("stats");
            return options.stream()
                    .filter(s -> s.startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("view")) {
            // Suggest filter prefixes that haven't been used yet
            List<String> suggestions = new ArrayList<>();
            boolean hasPlayer = false, hasCommand = false, hasHours = false;
            for (int i = 1; i < args.length - 1; i++) {
                if (args[i].startsWith("player:")) hasPlayer = true;
                if (args[i].startsWith("command:")) hasCommand = true;
                if (args[i].startsWith("hours:")) hasHours = true;
            }
            if (!hasPlayer) suggestions.add("player:");
            if (!hasCommand) suggestions.add("command:");
            if (!hasHours) suggestions.add("hours:");
            return suggestions.stream()
                    .filter(s -> s.startsWith(args[args.length - 1].toLowerCase()))
                    .collect(Collectors.toList());
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("stats")) {
            List<String> options = new ArrayList<>();
            options.add("top");
            for (Player p : Bukkit.getOnlinePlayers()) {
                options.add(p.getName());
            }
            return options.stream()
                    .filter(s -> s.toLowerCase().startsWith(args[1].toLowerCase()))
                    .collect(Collectors.toList());
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("stats")
                && args[1].equalsIgnoreCase("top")) {
            return StatsManager.leaderboardStats().stream()
                    .filter(s -> s.startsWith(args[2].toLowerCase()))
                    .collect(Collectors.toList());
        }

        return List.of();
    }
}
