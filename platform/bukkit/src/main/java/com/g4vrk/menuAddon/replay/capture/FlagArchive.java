package com.g4vrk.menuAddon.replay.capture;

import com.g4vrk.menuAddon.replay.model.CombatClip;
import com.g4vrk.react.api.event.EventPriority;
import com.g4vrk.react.api.event.bus.Subscribe;
import com.g4vrk.react.api.event.check.CheckFlagEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.UUID;

/**
 * Holds a bounded copy of recent flagged fights even when the player changes opponent or leaves.
 */
public final class FlagArchive {

    private static final long LIFETIME = 300_000L;
    private static final long COALESCE = 3000L;

    private final CombatRecorder recorder;
    private final int limit;
    private final LinkedHashMap<UUID, CombatClip> flagged = new LinkedHashMap<>();

    public FlagArchive(
            final @NotNull CombatRecorder recorder,
            final int limit
    ) {

        this.recorder = recorder;
        this.limit = limit;

    }

    @Subscribe(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public synchronized void onFlag(
            final @NotNull CheckFlagEvent event
    ) {

        final UUID id = event.check().player().uniqueId();
        final long now = System.currentTimeMillis();
        final CombatClip previous = this.flagged.get(id);
        if (previous != null && now - previous.recordedAt() < COALESCE) {
            return;
        }
        final CombatClip clip = this.recorder.recent(id, now);
        if (clip == null || clip.frames().isEmpty()) {
            return;
        }
        this.flagged.remove(id);
        if (this.flagged.size() >= this.limit) {
            this.flagged.remove(this.flagged.keySet().iterator().next());
        }
        this.flagged.put(id, clip);

    }

    public synchronized @Nullable CombatClip get(
            final @Nullable UUID id,
            final @NotNull String name
    ) {

        final long cutoff = System.currentTimeMillis() - LIFETIME;
        this.flagged.values().removeIf(clip -> clip.recordedAt() < cutoff);
        if (id != null) {
            return this.flagged.get(id);
        }
        CombatClip latest = null;
        for (final CombatClip clip : this.flagged.values()) {
            if (clip.attackerName().equalsIgnoreCase(name)) {
                latest = clip;
            }
        }
        return latest;

    }

    public synchronized void clear() {

        this.flagged.clear();

    }

}
