package com.g4vrk.menuAddon.replay.playback;

import com.g4vrk.menuAddon.replay.config.ReplayConfig;
import com.g4vrk.menuAddon.replay.model.CombatClip;
import com.g4vrk.menuAddon.replay.view.ReplayStage;
import com.g4vrk.react.api.player.HistoryEntry;
import com.g4vrk.schedula.task.Task;
import com.github.retrooper.packetevents.protocol.player.User;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The recording is immutable while watched, including after a target leaves or starts another fight.
 */
public final class ReplaySession implements AutoCloseable {

    private final ReplayTimeline timeline;
    private final ReplayStage stage;
    private final Player viewer;
    private final CombatClip clip;
    private final ReplayConfig config;
    private final List<HistoryEntry> scores;
    private boolean firstPerson;
    private boolean dirty = true;
    private boolean showHit;
    private boolean closed;
    private long expires;
    private int ticks;
    private int finished;
    private Task task;

    public ReplaySession(
            final @NotNull Player viewer,
            final @NotNull User user,
            final @NotNull CombatClip clip,
            final @NotNull List<HistoryEntry> history,
            final @NotNull ReplayConfig config
    ) {

        this.viewer = viewer;
        this.config = config;
        this.clip = clip;
        this.timeline = new ReplayTimeline(clip, config.speed());
        this.stage = new ReplayStage(viewer, user, clip.attackerName(), this.timeline.current());
        this.firstPerson = config.pov();
        this.showHit = this.timeline.current().hit();
        final long start = clip.recordedAt() - this.timeline.duration();
        this.scores = history.stream().filter(entry -> entry.timestamp() >= start && entry.timestamp() <= clip.recordedAt())
                .sorted(java.util.Comparator.comparingLong(HistoryEntry::timestamp)).toList();
        this.expires = System.nanoTime() + config.timeout() * 1_000_000_000L;

    }

    public synchronized void attach(
            final @NotNull Task task
    ) {

        if (this.closed) {
            task.cancel();
        } else {
            this.task = task;
        }

    }

    public synchronized boolean tick() {

        if (this.closed || !this.viewer.isOnline() || this.viewer.isDead() || !this.stage.inRange()
                || System.nanoTime() > this.expires || this.finished >= 32) {
            return false;
        }
        final boolean hit = this.showHit || this.timeline.advance(this.dirty ? 0 : 50);
        if (this.dirty || !this.timeline.paused()) {
            this.stage.render(this.timeline, this.firstPerson, hit);
        }
        if (this.dirty || hit || this.ticks++ % 4 == 0) {
            display();
        }
        this.dirty = false;
        this.showHit = false;
        if (this.timeline.millis() >= this.timeline.duration() && !this.timeline.paused()) {
            this.finished++;
        }
        return true;

    }

    public synchronized void control(
            final @NotNull String action
    ) {

        if (this.closed) {
            return;
        }
        switch (action) {
            case "pause" -> this.timeline.pause();
            case "back" -> this.timeline.seek(this.timeline.millis() - 1000);
            case "forward" -> this.timeline.seek(this.timeline.millis() + 1000);
            case "speed" -> this.timeline.cycleSpeed();
            case "camera" -> this.firstPerson = !this.firstPerson;
            case "prev", "next" -> {
                this.timeline.jump("next".equals(action));
                this.showHit = this.timeline.current().hit();
            }
            case "restart" -> {
                this.timeline.seek(0);
                if (this.timeline.paused()) {
                    this.timeline.pause();
                }
                this.showHit = this.timeline.current().hit();
            }
            default -> {
                return;
            }
        }
        this.finished = 0;
        this.dirty = true;
        this.expires = System.nanoTime() + this.config.timeout() * 1_000_000_000L;

    }

    private void display() {

        final long time = this.timeline.millis();
        final long total = this.timeline.duration();
        final int progress = (int) (time * 12 / Math.max(1, total));
        final long stamp = this.clip.recordedAt() - total + time;
        String score = "";
        for (int i = this.scores.size() - 1; i >= 0; i--) {
            final HistoryEntry entry = this.scores.get(i);
            if (entry.timestamp() <= stamp) {
                score = "  ·  " + Math.round(entry.probability() * 100) + "%";
                break;
            }
        }
        final var frame = this.timeline.current();
        final String mode = this.firstPerson ? this.config.camera() : this.config.overview();
        final String angles = this.timeline.paused()
                ? "  Y " + Math.round(Math.IEEEremainder(frame.yaw(), 360) * 10) / 10.0
                + "°  P " + Math.round(frame.pitch() * 10) / 10.0 + "°" : "";
        final Component bar = Component.text(
                (this.timeline.paused() ? "Ⅱ " : "▶ ") + mode + " ×" + this.timeline.speed() + "  ",
                net.kyori.adventure.text.format.NamedTextColor.AQUA
        ).append(Component.text(seconds(time) + " ", net.kyori.adventure.text.format.NamedTextColor.WHITE))
                .append(Component.text("▰".repeat(progress), net.kyori.adventure.text.format.NamedTextColor.GREEN))
                .append(Component.text("▱".repeat(12 - progress), net.kyori.adventure.text.format.NamedTextColor.GRAY))
                .append(Component.text(" " + seconds(total) + "  ·  " + this.config.hits() + " " + this.timeline.hitNumber()
                        + "/" + this.timeline.hitCount(), net.kyori.adventure.text.format.NamedTextColor.WHITE))
                .append(Component.text("  " + frame.targetName() + score + angles,
                        net.kyori.adventure.text.format.NamedTextColor.YELLOW));
        this.viewer.sendActionBar(bar);

    }

    private static @NotNull String seconds(
            final long millis
    ) {

        return millis / 1000 + "." + millis / 100 % 10;

    }

    @Override
    public synchronized void close() {

        if (this.closed) {
            return;
        }
        this.closed = true;
        if (this.task != null) {
            this.task.cancel();
        }
        this.stage.close();

    }

}
