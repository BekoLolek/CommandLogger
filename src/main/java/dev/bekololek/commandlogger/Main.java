package dev.bekololek.commandlogger;

import dev.bekololek.commandlogger.commands.CommandLoggerCommand;
import dev.bekololek.commandlogger.listeners.CommandListener;
import dev.bekololek.commandlogger.managers.DatabaseManager;
import dev.bekololek.commandlogger.managers.LogViewerManager;
import dev.bekololek.commandlogger.managers.StatsManager;
import dev.bekololek.commandlogger.stats.CommandLoggerExpansion;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

public class Main extends JavaPlugin {

    private DatabaseManager databaseManager;
    private LogViewerManager logViewerManager;
    private StatsManager statsManager;
    private FileConfiguration itemConfig;
    private File itemFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadItemConfig();

        // Database
        databaseManager = new DatabaseManager(this);
        databaseManager.connect();

        // Stats
        statsManager = new StatsManager(this);
        statsManager.load();
        statsManager.startAutoSave();

        // Log viewer (GUI)
        logViewerManager = new LogViewerManager(this, databaseManager);

        // Listeners
        var pm = getServer().getPluginManager();
        pm.registerEvents(new CommandListener(this, databaseManager, statsManager), this);
        pm.registerEvents(logViewerManager, this);

        // Commands
        var cmd = getCommand("commandlogger");
        var handler = new CommandLoggerCommand(this, databaseManager, logViewerManager, statsManager);
        if (cmd != null) {
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        // PlaceholderAPI expansion
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new CommandLoggerExpansion(this, statsManager).register();
            getLogger().info("PlaceholderAPI expansion registered.");
        }

        getLogger().info("CommandLogger.v1 - BL enabled.");
    }

    @Override
    public void onDisable() {
        if (statsManager != null) statsManager.saveSync();
        if (databaseManager != null) databaseManager.disconnect();
        getLogger().info("CommandLogger.v1 - BL disabled.");
    }

    public FileConfiguration getItemConfig() {
        return itemConfig;
    }

    public void loadItemConfig() {
        itemFile = new File(getDataFolder(), "items.yml");
        if (!itemFile.exists()) {
            saveResource("items.yml", false);
        }
        itemConfig = YamlConfiguration.loadConfiguration(itemFile);
    }
}
