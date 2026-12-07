package com.g4vrk.menuAddon.api;

import org.jetbrains.annotations.NotNull;

/**
 * Reacts to a click on a button of an API menu.
 *
 * <p>The handler runs on the thread that owns the clicking player. The menu is drawn again right
 * after it returns, so changes of the placeholders show at once.</p>
 */
@FunctionalInterface
public interface MenuClickHandler {

    /**
     * Handles a click.
     *
     * @param click the click
     */
    void click(final @NotNull MenuClick click);

}
