package dev.bekololek.commandlogger.managers;

import dev.bekololek.commandlogger.Main;
import org.bukkit.scheduler.BukkitRunnable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;

public class DatabaseManager {

    private final Main plugin;
    private Connection connection;
    private String dbUrl;
    private String dbUser;
    private String dbPass;

    public DatabaseManager(Main plugin) {
        this.plugin = plugin;
    }

    public void connect() {
        dbUrl = plugin.getConfig().getString("database.url", "jdbc:mysql://localhost:3306/minecraft");
        dbUser = plugin.getConfig().getString("database.user", "root");
        dbPass = plugin.getConfig().getString("database.password", "password");

        try {
            connection = DriverManager.getConnection(dbUrl, dbUser, dbPass);
            plugin.getLogger().info("Database connected.");

            try (Statement stmt = connection.createStatement()) {
                stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS command_logs (
                        id INT AUTO_INCREMENT PRIMARY KEY,
                        player_uuid VARCHAR(36),
                        player_name VARCHAR(16),
                        command TEXT,
                        time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                    )
                """);
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to connect to database: " + e.getMessage());
        }
    }

    public synchronized Connection getConnection() throws SQLException {
        if (connection == null || connection.isClosed() || !connection.isValid(3)) {
            plugin.getLogger().info("Reconnecting to database...");
            connection = DriverManager.getConnection(dbUrl, dbUser, dbPass);
        }
        return connection;
    }

    public void disconnect() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
                plugin.getLogger().info("Database connection closed.");
            }
        } catch (SQLException e) {
            plugin.getLogger().warning("Error closing database: " + e.getMessage());
        }
    }

    /**
     * Insert a command log entry asynchronously. Never blocks the main thread.
     */
    public void logCommandAsync(String uuid, String name, String command) {
        new BukkitRunnable() {
            @Override
            public void run() {
                try (PreparedStatement ps = getConnection().prepareStatement(
                        "INSERT INTO command_logs (player_uuid, player_name, command) VALUES (?, ?, ?)")) {
                    ps.setString(1, uuid);
                    ps.setString(2, name);
                    ps.setString(3, command);
                    ps.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().warning("Failed to log command: " + e.getMessage());
                }
            }
        }.runTaskAsynchronously(plugin);
    }

    /**
     * Query log entries asynchronously and deliver results to the main thread via callback.
     */
    public void queryLogsAsync(String playerFilter, String commandFilter, int hoursAgo, int page,
                               Consumer<List<LogEntry>> callback) {
        new BukkitRunnable() {
            @Override
            public void run() {
                List<LogEntry> entries = new ArrayList<>();

                StringBuilder sql = new StringBuilder(
                        "SELECT player_name, command, time FROM command_logs WHERE 1=1");
                List<Object> params = new ArrayList<>();

                if (playerFilter != null) {
                    sql.append(" AND player_name = ?");
                    params.add(playerFilter);
                }
                if (commandFilter != null) {
                    sql.append(" AND command LIKE ?");
                    params.add("%" + commandFilter + "%");
                }
                if (hoursAgo >= 0) {
                    sql.append(" AND time >= NOW() - INTERVAL ? HOUR");
                    params.add(hoursAgo);
                }

                sql.append(" ORDER BY time DESC LIMIT ? OFFSET ?");

                try (PreparedStatement ps = getConnection().prepareStatement(sql.toString())) {
                    int index = 1;
                    for (Object param : params) {
                        if (param instanceof Integer) ps.setInt(index++, (Integer) param);
                        else ps.setString(index++, param.toString());
                    }
                    ps.setInt(index++, 45);
                    ps.setInt(index, page * 45);

                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) {
                        entries.add(new LogEntry(
                                rs.getString("player_name"),
                                rs.getString("command"),
                                rs.getTimestamp("time")
                        ));
                    }
                } catch (SQLException e) {
                    plugin.getLogger().warning("Error querying logs: " + e.getMessage());
                }

                // Deliver result on the main thread
                new BukkitRunnable() {
                    @Override
                    public void run() {
                        callback.accept(entries);
                    }
                }.runTask(plugin);
            }
        }.runTaskAsynchronously(plugin);
    }

    /**
     * Reload database credentials from config. Reconnects on next query.
     */
    public void reload() {
        disconnect();
        connect();
    }

    /**
     * Represents a single log entry returned from the database.
     */
    public record LogEntry(String playerName, String command, Timestamp time) {}
}
