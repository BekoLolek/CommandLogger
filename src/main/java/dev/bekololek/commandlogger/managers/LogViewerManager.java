package dev.bekololek.commandlogger.managers;

import com.terranova.versionadapter.api.Materials;
import dev.bekololek.commandlogger.Main;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class LogViewerManager implements Listener {

    private static final Component GUI_TITLE = Component.text("Command Logs");
    private static final int PAGE_SIZE = 45;
    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    private final Main plugin;
    private final DatabaseManager databaseManager;

    // Per-player session data: stores current filter state while GUI is open
    private final Map<UUID, ViewerSession> sessions = new HashMap<>();

    public LogViewerManager(Main plugin, DatabaseManager databaseManager) {
        this.plugin = plugin;
        this.databaseManager = databaseManager;
    }

    /**
     * Open the log viewer GUI for a player with the given filters.
     */
    public void openViewer(Player viewer, String playerFilter, String commandFilter, int hoursAgo) {
        openPage(viewer, playerFilter, commandFilter, hoursAgo, 0);
    }

    private void openPage(Player viewer, String playerFilter, String commandFilter, int hoursAgo, int page) {
        databaseManager.queryLogsAsync(playerFilter, commandFilter, hoursAgo, page, entries -> {
            if (!viewer.isOnline()) return;

            Inventory gui = Bukkit.createInventory(null, 54, GUI_TITLE);

            // Place log items (up to 45 slots: 5 rows)
            for (int i = 0; i < entries.size() && i < PAGE_SIZE; i++) {
                DatabaseManager.LogEntry entry = entries.get(i);
                gui.setItem(i, createLogItem(entry));
            }

            // Bottom row (slots 45-53): navigation buttons + filler panes

            // Filler pane
            Material fillerMat = Materials.getOrDefault("LIGHT_GRAY_STAINED_GLASS_PANE",
                    Material.matchMaterial("LIGHT_GRAY_STAINED_GLASS_PANE"));
            ItemStack filler = new ItemStack(fillerMat != null ? fillerMat : Material.STONE);
            ItemMeta fillerMeta = filler.getItemMeta();
            fillerMeta.displayName(Component.text(" "));
            filler.setItemMeta(fillerMeta);

            for (int slot = 45; slot <= 53; slot++) {
                gui.setItem(slot, filler);
            }

            // Previous Page: slot 48
            if (page > 0) {
                Material prevMat = Materials.getOrDefault("RED_WOOL",
                        Material.matchMaterial("RED_WOOL"));
                ItemStack prevBtn = new ItemStack(prevMat != null ? prevMat : Material.STONE);
                ItemMeta prevMeta = prevBtn.getItemMeta();
                prevMeta.displayName(Component.text("Previous Page", NamedTextColor.RED)
                        .decoration(TextDecoration.ITALIC, false));
                prevBtn.setItemMeta(prevMeta);
                gui.setItem(48, prevBtn);
            }

            // Next Page: slot 50 (only if we got a full page of results)
            if (entries.size() >= PAGE_SIZE) {
                Material nextMat = Materials.getOrDefault("GREEN_WOOL",
                        Material.matchMaterial("GREEN_WOOL"));
                ItemStack nextBtn = new ItemStack(nextMat != null ? nextMat : Material.STONE);
                ItemMeta nextMeta = nextBtn.getItemMeta();
                nextMeta.displayName(Component.text("Next Page", NamedTextColor.GREEN)
                        .decoration(TextDecoration.ITALIC, false));
                nextBtn.setItemMeta(nextMeta);
                gui.setItem(50, nextBtn);
            }

            // Close button: slot 53
            ItemStack closeBtn = new ItemStack(Material.BARRIER);
            ItemMeta closeMeta = closeBtn.getItemMeta();
            closeMeta.displayName(Component.text("Close", NamedTextColor.RED)
                    .decoration(TextDecoration.ITALIC, false));
            closeBtn.setItemMeta(closeMeta);
            gui.setItem(53, closeBtn);

            // Store session data
            sessions.put(viewer.getUniqueId(), new ViewerSession(playerFilter, commandFilter, hoursAgo, page));

            viewer.openInventory(gui);
        });
    }

    private ItemStack createLogItem(DatabaseManager.LogEntry entry) {
        String baseCmd = entry.command().split(" ")[0].replaceFirst("/", "").toLowerCase();

        // Look up icon from items.yml
        String materialName = plugin.getItemConfig().getString("commands." + baseCmd,
                plugin.getItemConfig().getString("default", "PAPER"));

        Material mat = Materials.get(materialName.toUpperCase());
        if (mat == null) {
            mat = Materials.getOrDefault("PAPER", Material.PAPER);
        }

        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(entry.playerName(), NamedTextColor.YELLOW)
                .decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>();
        lore.add(Component.text(entry.command(), NamedTextColor.DARK_PURPLE)
                .decoration(TextDecoration.ITALIC, false));
        lore.add(Component.text(DATE_FORMAT.format(entry.time()), NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(lore);

        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (!GUI_TITLE.equals(event.getView().title())) return;

        event.setCancelled(true);
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        ViewerSession session = sessions.get(player.getUniqueId());
        if (session == null) return;

        Component displayName = clicked.getItemMeta().displayName();
        if (displayName == null) return;

        // Check button clicks by slot
        int slot = event.getRawSlot();
        if (slot == 50) {
            // Next page
            openPage(player, session.playerFilter, session.commandFilter,
                    session.hoursAgo, session.page + 1);
        } else if (slot == 48 && session.page > 0) {
            // Previous page
            openPage(player, session.playerFilter, session.commandFilter,
                    session.hoursAgo, session.page - 1);
        } else if (slot == 53) {
            // Close
            sessions.remove(player.getUniqueId());
            player.closeInventory();
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (!GUI_TITLE.equals(event.getView().title())) return;
        sessions.remove(player.getUniqueId());
    }

    private static class ViewerSession {
        final String playerFilter;
        final String commandFilter;
        final int hoursAgo;
        final int page;

        ViewerSession(String playerFilter, String commandFilter, int hoursAgo, int page) {
            this.playerFilter = playerFilter;
            this.commandFilter = commandFilter;
            this.hoursAgo = hoursAgo;
            this.page = page;
        }
    }
}
