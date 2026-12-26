package com.g4vrk.menuAddon.menu.custom;

import com.g4vrk.menuAddon.api.MenuAPI;
import com.g4vrk.menuAddon.api.MenuClick;
import com.g4vrk.menuAddon.api.MenuClickHandler;
import com.g4vrk.menuAddon.api.MenuClickType;
import com.g4vrk.menuAddon.api.MenuPlaceholders;
import com.g4vrk.menuAddon.config.CustomMenuTemplate;
import com.g4vrk.menuAddon.config.ItemConfiguration;
import com.g4vrk.menuAddon.menu.MenuHolder;
import com.g4vrk.menuAddon.menu.MenuManager;
import com.g4vrk.menuAddon.menu.MenuType;
import com.g4vrk.menuAddon.menu.bukkit.BukkitMenuItemRenderer;
import com.g4vrk.menuAddon.menu.render.MenuItemData;
import com.g4vrk.menuAddon.text.MenuTextRenderer;
import com.g4vrk.menuAddon.util.InventoryViewCompat;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Bukkit implementation of {@link MenuAPI}: keeps the registered templates and click handlers and
 * draws them into inventories that the {@link MenuManager} tracks like its own menus.
 */
public final class CustomMenuService implements MenuAPI {

    private static final Pattern MENU_ID = Pattern.compile("[a-z0-9_.-]{1,64}");

    private final MenuManager menus;
    private final TaskScheduler<Player> scheduler;
    private final Logger logger;
    private final Map<String, CustomMenuTemplate> templates = new ConcurrentHashMap<>();
    private final Map<String, Map<String, MenuClickHandler>> handlers = new ConcurrentHashMap<>();

    public CustomMenuService(
            final @NotNull MenuManager menus,
            final @NotNull TaskScheduler<Player> scheduler,
            final @NotNull Logger logger
    ) {

        this.menus = menus;
        this.scheduler = scheduler;
        this.logger = logger;

    }

    @Override
    public void register(
            final @NotNull String menuId,
            final @NotNull String yaml
    ) {

        checkId(menuId);
        this.templates.put(menuId, CustomMenuTemplate.parse(yaml));

    }

    @Override
    public void register(
            final @NotNull String menuId,
            final @NotNull ClassLoader loader,
            final @NotNull String resource
    ) {

        try (InputStream stream = loader.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalArgumentException("Missing menu resource: " + resource);
            }
            this.register(menuId, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (final IOException exception) {
            throw new IllegalArgumentException("Could not read menu resource: " + resource, exception);
        }

    }

    @Override
    public void unregister(final @NotNull String menuId) {

        this.templates.remove(menuId);
        this.handlers.remove(menuId);
        for (final Player viewer : this.menus.viewers()) {
            try {
                this.scheduler.scheduleEntity(viewer, () -> {
                    final MenuHolder holder = customHolder(viewer);
                    final CustomMenuView view = holder == null ? null : holder.custom();
                    if (view != null && view.menuId().equals(menuId) && !this.current(view)) {
                        viewer.closeInventory();
                    }
                }, TickSchedule.instant());
            } catch (final IllegalPluginAccessException ignored) {
                // The plugin is disabling (server stop): the server closes the inventories itself.
            }
        }

    }

    @Override
    public boolean registered(final @NotNull String menuId) {

        return this.templates.containsKey(menuId);

    }

    @Override
    public void onClick(
            final @NotNull String menuId,
            final @NotNull String buttonId,
            final @NotNull MenuClickHandler handler
    ) {

        checkId(menuId);
        this.handlers.computeIfAbsent(menuId, ignored -> new ConcurrentHashMap<>()).put(buttonId, handler);

    }

    @Override
    public boolean open(
            final @NotNull UUID playerId,
            final @NotNull String menuId,
            final @NotNull MenuPlaceholders placeholders
    ) {

        final CustomMenuTemplate template = this.templates.get(menuId);
        final Player player = Bukkit.getPlayer(playerId);
        if (template == null || player == null || !player.isOnline()) {
            return false;
        }

        final CustomMenuView view = new CustomMenuView(menuId, template, placeholders, ConcurrentHashMap.newKeySet());
        this.scheduler.scheduleEntity(player, () -> this.openNow(player, view), TickSchedule.instant());
        return true;

    }

    @Override
    public void refresh(final @NotNull UUID playerId) {

        final Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            return;
        }
        this.scheduler.scheduleEntity(player, () -> {
            final MenuHolder holder = customHolder(player);
            if (holder != null) {
                this.redraw(player, holder);
            }
        }, TickSchedule.instant());

    }

    @Override
    public void close(final @NotNull UUID playerId) {

        final Player player = Bukkit.getPlayer(playerId);
        if (player == null) {
            return;
        }
        this.scheduler.scheduleEntity(player, () -> {
            if (customHolder(player) != null) {
                player.closeInventory();
            }
        }, TickSchedule.instant());

    }

    private void openNow(
            final @NotNull Player player,
            final @NotNull CustomMenuView view
    ) {

        if (!player.isOnline() || !this.current(view)) {
            return;
        }

        final MenuHolder holder = new MenuHolder(MenuType.CUSTOM, 0, 1, null, view);
        final Map<String, String> values = this.values(player, view);
        final Inventory inventory = Bukkit.createInventory(
                holder,
                view.template().size(),
                this.menus.renderer().title(view.template().title(), values)
        );

        holder.attach(inventory);
        this.draw(holder, view, values);
        if (!this.current(view)) {
            return;
        }
        this.menus.openCustom(player, holder, inventory, this::redraw);
        if (!this.current(view) && InventoryViewCompat.getTopInventory(player).getHolder() == holder) {
            player.closeInventory();
        }

    }

    private boolean current(final @NotNull CustomMenuView view) {

        return this.templates.get(view.menuId()) == view.template();

    }

    private boolean redraw(
            final @NotNull Player viewer,
            final @NotNull MenuHolder holder
    ) {

        final CustomMenuView view = holder.custom();
        if (view == null) {
            return false;
        }
        if (!this.current(view)) {
            viewer.closeInventory();
            return false;
        }

        this.draw(holder, view, this.values(viewer, view));
        return true;

    }

    private void draw(
            final @NotNull MenuHolder holder,
            final @NotNull CustomMenuView view,
            final @NotNull Map<String, String> values
    ) {

        holder.reset(0, 1);
        for (final CustomMenuTemplate.Button button : view.template().buttons()) {
            final ItemStack stack = this.item(view, button, values);
            if (stack == null) {
                continue;
            }

            for (final int slot : button.item().slots()) {
                holder.getInventory().setItem(slot, stack);
                holder.bind(slot, (viewer, clickType) -> this.click(viewer, holder, button.id(), slot, clickType));
            }
        }

    }

    private @Nullable ItemStack item(
            final @NotNull CustomMenuView view,
            final @NotNull CustomMenuTemplate.Button button,
            final @NotNull Map<String, String> values
    ) {

        final ItemConfiguration item = button.item();
        final String material = MenuTextRenderer.replacePlaceholders(item.material(), values).trim().toLowerCase(Locale.ROOT);
        if (material.isEmpty() || material.equals("air") || material.equals("minecraft:air")) {
            return null;
        }

        final ItemConfiguration resolved = new ItemConfiguration(
                material,
                item.color(),
                item.name(),
                item.lore(),
                item.slots(),
                List.of(),
                List.of()
        );
        MenuItemData data = this.menus.renderer().staticItem(resolved, values);

        if (button.owner() != null) {
            try {
                final UUID owner = UUID.fromString(MenuTextRenderer.replacePlaceholders(button.owner(), values).trim());
                data = new MenuItemData(data.material(), data.color(), data.name(), data.lore(), owner);
            } catch (final IllegalArgumentException ignored) {
                // The placeholder holds no UUID, so the item keeps the default head.
            }
        }

        try {
            return BukkitMenuItemRenderer.render(data);
        } catch (final RuntimeException exception) {
            this.warnOnce(view, "item:" + button.id(), "Menu " + view.menuId() + " item " + button.id() + " is not drawn", exception);
            return null;
        }

    }

    private @NotNull Map<String, String> values(
            final @NotNull Player viewer,
            final @NotNull CustomMenuView view
    ) {

        try {
            return view.placeholders().resolve(viewer.getUniqueId());
        } catch (final RuntimeException exception) {
            this.warnOnce(view, "placeholders", "Menu " + view.menuId() + " placeholders failed", exception);
            return Map.of();
        }

    }

    private void click(
            final @NotNull Player viewer,
            final @NotNull MenuHolder holder,
            final @NotNull String buttonId,
            final int slot,
            final @NotNull ClickType clickType
    ) {

        final CustomMenuView view = holder.custom();
        final MenuClickType type = type(clickType);
        if (view == null || type == null) {
            return;
        }

        final MenuClickHandler handler = this.handlers.getOrDefault(view.menuId(), Map.of()).get(buttonId);
        if (handler == null || !this.current(view)) {
            return;
        }

        try {
            handler.click(new MenuClick(viewer.getUniqueId(), view.menuId(), buttonId, type, slot));
        } catch (final RuntimeException exception) {
            this.logger.error("Click handler of menu {} button {} failed", view.menuId(), buttonId, exception);
        }

        if (InventoryViewCompat.getTopInventory(viewer).getHolder() == holder) {
            this.redraw(viewer, holder);
        }

    }

    private void warnOnce(
            final @NotNull CustomMenuView view,
            final @NotNull String key,
            final @NotNull String message,
            final @NotNull RuntimeException exception
    ) {

        if (view.warned().add(key)) {
            this.logger.warn(message, exception);
        }

    }

    private static @Nullable MenuHolder customHolder(final @NotNull Player viewer) {

        if (InventoryViewCompat.getTopInventory(viewer).getHolder() instanceof MenuHolder holder && holder.custom() != null) {
            return holder;
        }
        return null;

    }

    private static @Nullable MenuClickType type(final @NotNull ClickType clickType) {

        return switch (clickType) {
            case LEFT -> MenuClickType.LEFT;
            case RIGHT -> MenuClickType.RIGHT;
            case SHIFT_LEFT -> MenuClickType.SHIFT_LEFT;
            case SHIFT_RIGHT -> MenuClickType.SHIFT_RIGHT;
            default -> null;
        };

    }

    private static void checkId(final @NotNull String menuId) {

        if (!MENU_ID.matcher(menuId).matches()) {
            throw new IllegalArgumentException("Menu id must be 1-64 of a-z, 0-9, _, - or .: " + menuId);
        }

    }

}
