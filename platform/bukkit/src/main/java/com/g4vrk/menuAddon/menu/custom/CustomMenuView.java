package com.g4vrk.menuAddon.menu.custom;

import com.g4vrk.menuAddon.api.MenuPlaceholders;
import com.g4vrk.menuAddon.config.CustomMenuTemplate;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/**
 * What an open API menu needs to draw itself again.
 *
 * @param menuId       the registered menu id
 * @param template     the template that was current when the menu opened
 * @param placeholders supplies the values of the menu
 * @param warned       the problems that were already logged for this view
 */
public record CustomMenuView(
        @NotNull String menuId,
        @NotNull CustomMenuTemplate template,
        @NotNull MenuPlaceholders placeholders,
        @NotNull Set<String> warned
) {

}
