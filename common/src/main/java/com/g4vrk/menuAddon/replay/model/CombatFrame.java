package com.g4vrk.menuAddon.replay.model;

import org.jetbrains.annotations.NotNull;

/**
 * Player feet and look angles relative to the start time of the clip.
 * A hit is an uncancelled Bukkit melee damage event, not a client swing.
 */
public record CombatFrame(
        long millis,
        double x,
        double y,
        double z,
        float yaw,
        float pitch,
        @NotNull String targetName,
        double targetX,
        double targetY,
        double targetZ,
        float targetYaw,
        float targetPitch,
        boolean hit
) {

}
