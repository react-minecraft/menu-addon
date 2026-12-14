package com.g4vrk.menuAddon.replay.config;

import org.jetbrains.annotations.NotNull;
import org.spongepowered.configurate.ConfigurationNode;

public record ReplayConfig(
        boolean enabled,
        int seconds,
        int maxPlayers,
        double speed,
        boolean pov,
        int timeout,
        @NotNull String permission,
        @NotNull String help,
        @NotNull String missing,
        @NotNull String noFlag,
        @NotNull String denied,
        @NotNull String stopped,
        @NotNull String hits,
        @NotNull String camera,
        @NotNull String overview
) {

    public static @NotNull ReplayConfig read(
            final @NotNull ConfigurationNode node
    ) {

        final int window = node.node("seconds").getInt(15);
        final int limit = node.node("max-players").getInt(128);
        final double speed = node.node("speed").getDouble(0.5);
        final int timeout = node.node("timeout-seconds").getInt(120);
        final String permission = node.node("permission").getString("react.menu.replay").trim();
        if (window < 1 || window > 60 || limit < 1 || limit > 512 || timeout < 15 || timeout > 600
                || (speed != 1 && speed != 0.5 && speed != 0.25) || permission.isEmpty()) {
            throw new IllegalArgumentException("Invalid replay.yml window, capacity, speed, permission or timeout");
        }
        final ConfigurationNode ui = node.node("messages");
        return new ReplayConfig(
                node.node("enabled").getBoolean(true), window, limit, speed,
                node.node("first-person").getBoolean(true), timeout, permission,
                ui.node("help").getString("1/3 ±1s · 2 Pause · 4 Speed · 5 Camera · 6/7 Hit · Sneak Exit"),
                ui.node("missing").getString("No recent melee recording for this player."),
                ui.node("no-flag").getString("No recent flagged fight."),
                ui.node("denied").getString("Replay is unavailable."),
                ui.node("stopped").getString("Replay closed."),
                ui.node("hits").getString("Hits"),
                ui.node("camera").getString("POV"),
                ui.node("overview").getString("Overview")
        );

    }

}
