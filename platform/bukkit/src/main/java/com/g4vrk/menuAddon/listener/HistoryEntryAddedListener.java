package com.g4vrk.menuAddon.listener;

import com.g4vrk.menuAddon.menu.MenuManager;
import com.g4vrk.react.api.event.EventPriority;
import com.g4vrk.react.api.event.bus.Subscribe;
import com.g4vrk.react.api.event.check.InferenceResultEvent;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Batches results until the next scheduler run so a burst redraws each viewer only once.
 */
public final class HistoryEntryAddedListener {

    private final MenuManager menuManager;
    private final TaskScheduler<Player> scheduler;
    private Set<UUID> pending = new HashSet<>();

    public HistoryEntryAddedListener(
            final @NotNull MenuManager menuManager,
            final @NotNull TaskScheduler<Player> scheduler
    ) {

        this.menuManager = menuManager;
        this.scheduler = scheduler;

    }

    @Subscribe(priority = EventPriority.MONITOR)
    public void onInferenceResult(final @NotNull InferenceResultEvent event) {

        if (!this.menuManager.hasOpenMenus()) {
            return;
        }

        final UUID id = event.check().player().uniqueId();
        synchronized (this) {
            if (!this.pending.add(id) || this.pending.size() > 1) {
                return;
            }
        }

        try {
            this.scheduler.schedule(this::refresh, TickSchedule.instant());
        } catch (final RuntimeException failure) {
            synchronized (this) {
                this.pending.clear();
            }
            throw failure;
        }

    }

    private void refresh() {

        final Set<UUID> changed;
        synchronized (this) {
            changed = this.pending;
            this.pending = new HashSet<>();
        }
        this.menuManager.refresh(changed);

    }

}
