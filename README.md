# CommandLogger

A Minecraft Paper plugin that logs all player commands to a MySQL database and provides an in-game GUI viewer for administrators to browse, filter, and audit command history.

**Paper 1.21.4+ | Java 21**

## Features

- **MySQL Command Logging** — Every player command is logged asynchronously with player name, UUID, full command text, and timestamp. Zero main-thread impact.
- **In-Game GUI Viewer** — Paginated inventory GUI to browse command logs. Filter by player, command text, or time window.
- **Custom Item Icons** — Configure Material icons per command in `items.yml` for visual identification in the GUI.
- **Ignored Commands** — Skip logging for specified commands (e.g. `/msg`, `/r`, `/whisper`).
- **Statistics & Leaderboards** — Tracks commands logged, unique commands, and most-used command per player.
- **PlaceholderAPI Support** — Exposes all stats as placeholders for scoreboards, holograms, etc.
- **Hot-Reload** — Reload config and reconnect database without restarting.

## Commands

| Command | Description | Permission |
|---------|-------------|------------|
| `/cmdlog reload` | Reload config and items | `commandlogger.admin` |
| `/cmdlog view [filters]` | Open GUI log viewer | `commandlogger.view` |
| `/cmdlog stats` | View your own stats | `commandlogger.stats` |
| `/cmdlog stats <player>` | View another player's stats | `commandlogger.stats.others` |
| `/cmdlog stats top [stat]` | View top 10 leaderboard | `commandlogger.stats` |

### GUI Filter Syntax

```
/cmdlog view player:Steve command:give hours:24
```

All filters are optional and can be combined.

## Permissions

| Permission | Description | Default |
|------------|-------------|---------|
| `commandlogger.admin` | Reload config and database settings | OP |
| `commandlogger.view` | Access the in-game GUI log viewer | OP |
| `commandlogger.stats` | View own command statistics | Everyone |
| `commandlogger.stats.others` | View other players' stats | OP |

## Configuration

```yaml
database:
  url: "jdbc:mysql://localhost:3306/minecraft"
  user: "root"
  password: "password"

ignored-commands:
  - "/msg"
  - "/r"
  - "/me"
  - "/tell"
  - "/whisper"
  - "/reply"
```

### items.yml

Map commands to Material types for GUI icons:

```yaml
commands:
  give: DIAMOND
  tp: ENDER_PEARL
  gamemode: COMMAND_BLOCK
```

## Database

The plugin auto-creates a `command_logs` table:

| Column | Type | Description |
|--------|------|-------------|
| `id` | INT | Auto-increment primary key |
| `player_uuid` | VARCHAR(36) | Player UUID |
| `player_name` | VARCHAR(16) | Player name |
| `command` | TEXT | Full command text |
| `time` | TIMESTAMP | When the command was run |

## Placeholders

Requires [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/).

| Placeholder | Description |
|-------------|-------------|
| `%commandlogger_stat_commands_logged%` | Player's total commands logged |
| `%commandlogger_stat_unique_commands%` | Player's distinct command count |
| `%commandlogger_stat_most_used_command%` | Player's most used command |
| `%commandlogger_global_total_commands_logged%` | Server-wide total |
| `%commandlogger_global_most_active_player%` | Most active player |
| `%commandlogger_top_<stat>_<pos>%` | Leaderboard player name |
| `%commandlogger_topvalue_<stat>_<pos>%` | Leaderboard value |

## Dependencies

| Dependency | Required |
|------------|----------|
| [VersionAdapter](https://github.com/BekoLolek/VersionAdapter) | Yes |
| MySQL Database | Yes |
| [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) | No |
| [Vault](https://www.spigotmc.org/resources/vault.34315/) | No |

## Installation

1. Place `CommandLogger.v1-BL.jar` in your server's `plugins/` folder.
2. Ensure `VersionAdapter.jar` is also in the `plugins/` folder.
3. Restart the server.
4. Edit `plugins/CommandLogger/config.yml` with your MySQL credentials.
5. Restart or run `/cmdlog reload`.

## Part of the BekoLolek Plugin Ecosystem

Built by **Lolek** for the BekoLolek Minecraft network.
