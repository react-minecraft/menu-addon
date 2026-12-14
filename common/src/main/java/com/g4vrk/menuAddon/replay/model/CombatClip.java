package com.g4vrk.menuAddon.replay.model;

import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * An immutable, oldest-first slice of a fight. The end time uses epoch milliseconds.
 */
public record CombatClip(
        @NotNull UUID attackerId,
        @NotNull String attackerName,
        long recordedAt,
        @NotNull List<CombatFrame> frames
) {

    public CombatClip {

        frames = List.copyOf(frames);

    }

}
