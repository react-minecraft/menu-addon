package com.g4vrk.menuAddon.api;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * Lets another addon register its own menus and open them for players.
 *
 * <p>The menu addon registers this service in its environment. Declare it as an optional
 * dependency and find the service before use; without it the menus are simply not available.
 * Prefix menu ids with the name of your addon, for example {@code collect.main}.</p>
 *
 * <p>A template is a YAML document:</p>
 * <pre>
 * title: "&amp;8Title {key}"
 * size: 27
 * items:
 *   start:
 *     slots: [13, "3-5"]
 *     material: "{start-material}"
 *     name: "Name"
 *     lore: ["Line"]
 *     owner: "{player-uuid}"
 * </pre>
 *
 * <p>The item ids are the button ids of the click handlers. {@code owner} is optional and gives the
 * head of a player when the material is a player head.</p>
 */
@ApiStatus.NonExtendable
public interface MenuAPI {

    /**
     * Registers or replaces a menu template.
     *
     * @param menuId the menu id, 1-64 lowercase letters, digits, {@code _}, {@code -} or {@code .}
     * @param yaml   the template
     * @throws IllegalArgumentException when the id or the template is invalid
     */
    void register(
            final @NotNull String menuId,
            final @NotNull String yaml
    );

    /**
     * Registers or replaces a menu template read from a resource.
     *
     * @param menuId   the menu id, as in {@link #register(String, String)}
     * @param loader   the class loader that holds the resource
     * @param resource the resource path
     * @throws IllegalArgumentException when the resource is missing or the template is invalid
     */
    void register(
            final @NotNull String menuId,
            final @NotNull ClassLoader loader,
            final @NotNull String resource
    );

    /**
     * Removes a template and its click handlers and closes the menu for its viewers.
     *
     * @param menuId the menu id
     */
    void unregister(final @NotNull String menuId);

    /**
     * Checks whether a template is registered.
     *
     * @param menuId the menu id
     * @return {@code true} when the template exists
     */
    boolean registered(final @NotNull String menuId);

    /**
     * Sets the handler of one button, replacing an earlier one.
     *
     * @param menuId   the menu id
     * @param buttonId the item id in the template
     * @param handler  the handler
     */
    void onClick(
            final @NotNull String menuId,
            final @NotNull String buttonId,
            final @NotNull MenuClickHandler handler
    );

    /**
     * Opens a menu. Safe to call from any thread.
     *
     * @param playerId     the player
     * @param menuId       the menu id
     * @param placeholders supplies the values of the menu while it is open
     * @return {@code false} when the player is offline or the menu is not registered
     */
    boolean open(
            final @NotNull UUID playerId,
            final @NotNull String menuId,
            final @NotNull MenuPlaceholders placeholders
    );

    /**
     * Draws the menu the player has open again. Does nothing for other menus.
     *
     * @param playerId the player
     */
    void refresh(final @NotNull UUID playerId);

    /**
     * Closes the API menu the player has open. Does nothing for other menus.
     *
     * @param playerId the player
     */
    void close(final @NotNull UUID playerId);

}
