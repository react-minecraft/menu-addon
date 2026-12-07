package com.g4vrk.menuAddon.api;

import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * One click on a button of an API menu.
 *
 * @param playerId the clicking player
 * @param menuId   the menu that was clicked
 * @param buttonId the template item id of the clicked button
 * @param type     how the button was clicked
 * @param slot     the clicked inventory slot, which tells apart the slots of one button
 */
public record MenuClick(
        @NotNull UUID playerId,
        @NotNull String menuId,
        @NotNull String buttonId,
        @NotNull MenuClickType type,
        int slot
) {

}
