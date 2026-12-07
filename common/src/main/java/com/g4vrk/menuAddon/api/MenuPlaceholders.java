package com.g4vrk.menuAddon.api;

import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.UUID;

/**
 * Supplies the placeholder values of an open API menu.
 *
 * <p>The menu asks again when it opens, once a second and after every click. Use the keys as
 * {@code {key}} in the title, names, lore, materials and the {@code owner} of the template. An item
 * whose material resolves to an empty string or {@code air} is not drawn.</p>
 */
@FunctionalInterface
public interface MenuPlaceholders {

    /**
     * Resolves the placeholders for one viewer. Keep it fast and free of blocking calls.
     *
     * @param playerId the viewer
     * @return the values by key, without braces
     */
    @NotNull Map<String, String> resolve(final @NotNull UUID playerId);

}
