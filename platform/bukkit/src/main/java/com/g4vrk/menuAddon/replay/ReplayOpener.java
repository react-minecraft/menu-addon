package com.g4vrk.menuAddon.replay;

import com.g4vrk.react.api.player.TrackedPlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

@FunctionalInterface
public interface ReplayOpener {

    void open(
            @NotNull Player viewer,
            @NotNull TrackedPlayer target,
            boolean flagged
    );

}
