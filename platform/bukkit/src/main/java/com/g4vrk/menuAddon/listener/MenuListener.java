package com.g4vrk.menuAddon.listener;

import com.g4vrk.menuAddon.menu.MenuHolder;
import com.g4vrk.menuAddon.menu.MenuManager;
import com.g4vrk.menuAddon.util.InventoryViewCompat;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.jetbrains.annotations.NotNull;

/**
 * Blocks inventory transfers immediately and runs menu actions on the viewer's next tick.
 */
public final class MenuListener implements Listener {

    private final TaskScheduler<Player> scheduler;
    private final MenuManager menus;

    public MenuListener(
            final @NotNull TaskScheduler<Player> scheduler,
            final @NotNull MenuManager menus
    ) {

        this.scheduler = scheduler;
        this.menus = menus;

    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryClick(
            final @NotNull InventoryClickEvent event
    ) {

        final Inventory topInventory = InventoryViewCompat.getTopInventory(event.getView());

        if (!(topInventory.getHolder() instanceof MenuHolder holder)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        final int rawSlot = event.getRawSlot();

        if (rawSlot < 0 || rawSlot >= topInventory.getSize()) {
            return;
        }

        final ClickType click = event.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT
                && click != ClickType.SHIFT_LEFT && click != ClickType.SHIFT_RIGHT) {
            return;
        }

        final MenuHolder.ClickHandler handler = holder.clickHandler(rawSlot);
        if (handler == null) {
            return;
        }

        this.scheduler.scheduleEntity(player, () -> {
            if (player.isOnline() && InventoryViewCompat.getTopInventory(player).getHolder() == holder
                    && (holder.custom() == null || holder.clickHandler(rawSlot) == handler)) {
                handler.handle(player, click);
            }
        }, TickSchedule.instant());

    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDrag(
            final @NotNull InventoryDragEvent event
    ) {

        final Inventory topInventory = InventoryViewCompat.getTopInventory(event.getView());

        if (!(topInventory.getHolder() instanceof MenuHolder)) {
            return;
        }

        final int topSize = topInventory.getSize();
        for (final int slot : event.getRawSlots()) {
            if (slot < topSize) {
                event.setCancelled(true);
                return;
            }
        }

    }

    @EventHandler
    public void onInventoryClose(final @NotNull InventoryCloseEvent event) {

        if (event.getInventory().getHolder() instanceof MenuHolder holder) {
            holder.stopRefresh();
            if (event.getPlayer() instanceof Player player) {
                this.menus.menuClosed(player, holder);
            }
        }

    }

    @EventHandler
    public void onQuit(final @NotNull PlayerQuitEvent event) {

        this.menus.viewerClosed(event.getPlayer().getUniqueId());

    }

}
