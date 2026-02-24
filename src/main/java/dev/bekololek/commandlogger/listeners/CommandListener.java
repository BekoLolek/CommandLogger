package dev.bekololek.commandlogger.listeners;

import dev.bekololek.commandlogger.Main;
import dev.bekololek.commandlogger.managers.DatabaseManager;
import dev.bekololek.commandlogger.managers.StatsManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.List;

public class CommandListener implements Listener {

    private final Main plugin;
    private final DatabaseManager databaseManager;
    private final StatsManager statsManager;

    public CommandListener(Main plugin, DatabaseManager databaseManager, StatsManager statsManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
        this.statsManager = statsManager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (event.isCancelled()) return;

        Player player = event.getPlayer();
        String message = event.getMessage();

        // Check if the base command is in the ignored list
        String baseCommand = message.split(" ")[0].toLowerCase();
        List<String> ignored = plugin.getConfig().getStringList("ignored-commands");
        if (ignored.contains(baseCommand)) return;

        // Verify it is a registered server command (ignore unknown/invalid)
        String commandWithoutSlash = baseCommand.startsWith("/") ? baseCommand.substring(1) : baseCommand;
        if (plugin.getServer().getCommandMap().getCommand(commandWithoutSlash) == null) {
            return;
        }

        // Record stat on the main thread, then insert asynchronously
        statsManager.recordCommand(player, baseCommand);

        databaseManager.logCommandAsync(
                player.getUniqueId().toString(),
                player.getName(),
                message
        );
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        statsManager.updateName(event.getPlayer());
    }
}
