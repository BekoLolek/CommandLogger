package dev.bekololek.commandlogger.managers;

import dev.bekololek.commandlogger.Main;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class StatsManager {

    private final Main plugin;
    private final File statsFile;
    private final Map<UUID, PlayerStats> players = new HashMap<>();

    // ── Stat schema ────────────────────────────────────────────────────────────
    // Defines every stat the website can render. Order here = display order.
    // Types: "int", "string" — must match what is stored in the file.

    private static final List<StatDef> PLAYER_SCHEMA = List.of(
            new StatDef("commands_logged",  "Commands Logged",   "int",    null, true),
            new StatDef("unique_commands",  "Unique Commands",   "int",    null, true),
            new StatDef("most_used_command","Most Used Command", "string", null, false)
    );

    private static final List<StatDef> GLOBAL_SCHEMA = List.of(
            new StatDef("total_commands_logged", "Total Commands Logged", "int",    null, false),
            new StatDef("most_active_player",    "Most Active Player",    "string", null, false),
            new StatDef("most_used_command",     "Most Used Command",     "string", null, false)
    );

    record StatDef(String key, String label, String type, String unit, boolean leaderboard) {}

    public StatsManager(Main plugin) {
        this.plugin = plugin;
        this.statsFile = new File(plugin.getDataFolder(), "stats.yml");
    }

    // ── Data class ─────────────────────────────────────────────────────────────

    public static class PlayerStats {
        String name;
        int commandsLogged;
        final Map<String, Integer> commandCounts = new LinkedHashMap<>();

        int uniqueCommands() {
            return commandCounts.size();
        }

        String mostUsedCommand() {
            String best = null;
            int max = 0;
            for (var entry : commandCounts.entrySet()) {
                if (entry.getValue() > max) {
                    max = entry.getValue();
                    best = entry.getKey();
                }
            }
            return best != null ? best : "None";
        }
    }

    // ── Load / Save ────────────────────────────────────────────────────────────

    public void load() {
        if (!statsFile.exists()) return;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(statsFile);

        ConfigurationSection playersSection = yaml.getConfigurationSection("players");
        if (playersSection == null) return;

        for (String uuidStr : playersSection.getKeys(false)) {
            UUID uuid;
            try { uuid = UUID.fromString(uuidStr); }
            catch (IllegalArgumentException e) { continue; }

            ConfigurationSection sec = playersSection.getConfigurationSection(uuidStr);
            if (sec == null) continue;

            PlayerStats ps = new PlayerStats();
            ps.name = sec.getString("name", "Unknown");
            ps.commandsLogged = sec.getInt("commands_logged", 0);

            ConfigurationSection cmdSec = sec.getConfigurationSection("command_counts");
            if (cmdSec != null) {
                for (String cmd : cmdSec.getKeys(false)) {
                    ps.commandCounts.put(cmd, cmdSec.getInt(cmd, 0));
                }
            }
            players.put(uuid, ps);
        }
        plugin.getLogger().info("Loaded stats for " + players.size() + " players.");
    }

    public void save() {
        saveToYaml(true);
    }

    /** Synchronous save — use during onDisable when async tasks cannot be scheduled. */
    public void saveSync() {
        saveToYaml(false);
    }

    private void saveToYaml(boolean async) {
        YamlConfiguration yaml = new YamlConfiguration();

        // ── Plugin identity ────────────────────────────────────────────────────
        yaml.set("plugin", "CommandLogger");
        yaml.set("version", 1);

        // ── Schema (player stats) ──────────────────────────────────────────────
        for (StatDef def : PLAYER_SCHEMA) {
            String base = "schema.player." + def.key();
            yaml.set(base + ".label", def.label());
            yaml.set(base + ".type", def.type());
            if (def.unit() != null) yaml.set(base + ".unit", def.unit());
            yaml.set(base + ".leaderboard", def.leaderboard());
        }

        // ── Schema (global stats) ──────────────────────────────────────────────
        for (StatDef def : GLOBAL_SCHEMA) {
            String base = "schema.global." + def.key();
            yaml.set(base + ".label", def.label());
            yaml.set(base + ".type", def.type());
            if (def.unit() != null) yaml.set(base + ".unit", def.unit());
        }

        // ── Global values (pre-computed, raw typed) ────────────────────────────
        yaml.set("global.total_commands_logged",
                players.values().stream().mapToInt(p -> p.commandsLogged).sum());
        yaml.set("global.most_active_player", computeMostActivePlayer());
        yaml.set("global.most_used_command", computeGlobalMostUsedCommand());

        // ── Player data (raw typed, matches schema) ────────────────────────────
        for (var entry : players.entrySet()) {
            String path = "players." + entry.getKey().toString();
            PlayerStats ps = entry.getValue();
            yaml.set(path + ".name", ps.name);
            yaml.set(path + ".commands_logged", ps.commandsLogged);
            yaml.set(path + ".unique_commands", ps.uniqueCommands());
            yaml.set(path + ".most_used_command", ps.mostUsedCommand());
            for (var cmd : ps.commandCounts.entrySet()) {
                yaml.set(path + ".command_counts." + cmd.getKey(), cmd.getValue());
            }
        }

        if (async) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    try {
                        yaml.save(statsFile);
                    } catch (IOException e) {
                        plugin.getLogger().log(Level.SEVERE, "Failed to save stats.yml", e);
                    }
                }
            }.runTaskAsynchronously(plugin);
        } else {
            try {
                yaml.save(statsFile);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to save stats.yml", e);
            }
        }
    }

    public void startAutoSave() {
        new BukkitRunnable() {
            @Override
            public void run() { save(); }
        }.runTaskTimer(plugin, 6000L, 6000L); // every 5 minutes
    }

    // ── Recording ──────────────────────────────────────────────────────────────

    private PlayerStats getOrCreate(Player player) {
        PlayerStats ps = players.computeIfAbsent(player.getUniqueId(), k -> new PlayerStats());
        ps.name = player.getName();
        return ps;
    }

    public void recordCommand(Player player, String baseCommand) {
        PlayerStats ps = getOrCreate(player);
        ps.commandsLogged++;
        // Strip leading slash for the counts map
        String cmd = baseCommand.startsWith("/") ? baseCommand.substring(1) : baseCommand;
        ps.commandCounts.merge(cmd, 1, Integer::sum);
    }

    /** Update cached name on join. */
    public void updateName(Player player) {
        PlayerStats ps = players.get(player.getUniqueId());
        if (ps != null) ps.name = player.getName();
    }

    // ── Per-player stat access ─────────────────────────────────────────────────

    public Object getPlayerStat(UUID uuid, String statName) {
        PlayerStats ps = players.get(uuid);
        if (ps == null) return statDefault(statName);
        return switch (statName.toLowerCase()) {
            case "commands_logged" -> ps.commandsLogged;
            case "unique_commands" -> ps.uniqueCommands();
            case "most_used_command" -> ps.mostUsedCommand();
            default -> 0;
        };
    }

    private Object statDefault(String statName) {
        return switch (statName.toLowerCase()) {
            case "most_used_command" -> "None";
            default -> 0;
        };
    }

    // ── Global stat access ─────────────────────────────────────────────────────

    public Object getGlobalStat(String statName) {
        return switch (statName.toLowerCase()) {
            case "total_commands_logged" -> players.values().stream().mapToInt(p -> p.commandsLogged).sum();
            case "most_active_player" -> computeMostActivePlayer();
            case "most_used_command" -> computeGlobalMostUsedCommand();
            default -> 0;
        };
    }

    private String computeMostActivePlayer() {
        return players.values().stream()
                .max((a, b) -> Integer.compare(a.commandsLogged, b.commandsLogged))
                .map(ps -> ps.name)
                .orElse("None");
    }

    private String computeGlobalMostUsedCommand() {
        Map<String, Integer> totals = new HashMap<>();
        for (PlayerStats ps : players.values()) {
            for (var entry : ps.commandCounts.entrySet()) {
                totals.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        }
        return totals.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("None");
    }

    // ── Leaderboard ────────────────────────────────────────────────────────────

    /** Returns top players sorted descending by the given stat. Each entry is name -> value. */
    public List<Map.Entry<String, Number>> getTopPlayers(String statName, int limit) {
        List<Map.Entry<String, Number>> list = new ArrayList<>();
        for (var entry : players.entrySet()) {
            PlayerStats ps = entry.getValue();
            Number value = switch (statName.toLowerCase()) {
                case "commands_logged" -> ps.commandsLogged;
                case "unique_commands" -> ps.uniqueCommands();
                default -> 0;
            };
            list.add(new AbstractMap.SimpleEntry<>(ps.name, value));
        }
        list.sort((a, b) -> Double.compare(b.getValue().doubleValue(), a.getValue().doubleValue()));
        return list.subList(0, Math.min(limit, list.size()));
    }

    /** Valid stat names for leaderboard display (derived from schema). */
    public static List<String> leaderboardStats() {
        return PLAYER_SCHEMA.stream().filter(StatDef::leaderboard).map(StatDef::key).toList();
    }

    /** Human-readable label for a stat name (derived from schema). */
    public static String statLabel(String statName) {
        for (StatDef def : PLAYER_SCHEMA) {
            if (def.key().equals(statName.toLowerCase())) return def.label();
        }
        for (StatDef def : GLOBAL_SCHEMA) {
            if (def.key().equals(statName.toLowerCase())) return def.label();
        }
        return statName;
    }
}
