package com.g4vrk.menuAddon.replay.capture;

import com.g4vrk.menuAddon.replay.model.CombatClip;
import com.g4vrk.menuAddon.replay.model.CombatFrame;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.UUID;

/**
 * Recent movement for a single attacker. The packet and event threads share only numbers and identifiers.
 */
final class CombatTrack {

    private static final long FOLLOW_MILLIS = 4000;
    private static final long SAMPLE_MILLIS = 25;

    private final UUID attacker;
    private final String name;
    private final int window;
    private final int capacity;
    private final ArrayDeque<CombatFrame> frames = new ArrayDeque<>();
    private final Pose source = new Pose();
    private final Pose opponent = new Pose();

    private UUID target;
    private String targetName;
    private long lastSample;
    private volatile long followUntil;
    private volatile boolean active;

    CombatTrack(
            final @NotNull UUID attacker,
            final @NotNull String name,
            final int window
    ) {

        this.attacker = attacker;
        this.name = name;
        this.window = window;
        this.capacity = window / 20 + 2;

    }

    @NotNull UUID attacker() {

        return this.attacker;

    }

    @NotNull String name() {

        return this.name;

    }

    @Nullable UUID target() {

        return this.target;

    }

    long expires() {

        return this.followUntil + 300_000L;

    }

    boolean following(
            final long now
    ) {

        return this.active && now <= this.followUntil;

    }

    synchronized void hit(
            final @NotNull Location from,
            final @NotNull UUID victim,
            final @NotNull String victimName,
            final @NotNull Location to,
            final long now
    ) {

        if (!following(now)) {
            this.frames.clear();
        }
        this.source.reset(from);
        this.opponent.reset(to);
        this.target = victim;
        this.targetName = victimName;
        this.followUntil = now + Math.min(FOLLOW_MILLIS, this.window);
        this.active = true;
        append(now, true);

    }

    synchronized void stop(
            final long now
    ) {

        if (following(now) && now > this.lastSample) {
            append(now, false);
        }
        this.followUntil = Math.min(this.followUntil, now);
        this.active = false;

    }

    synchronized void move(
            final @NotNull UUID id,
            final @NotNull Location location,
            final long now
    ) {

        final Pose pose = participant(id, now);
        if (pose == null) {
            return;
        }
        pose.move(location);
        if (now - this.lastSample >= SAMPLE_MILLIS) {
            append(now, false);
        }

    }

    synchronized void rotate(
            final @NotNull UUID id,
            final float yaw,
            final float pitch,
            final long now
    ) {

        final Pose pose = participant(id, now);
        if (pose == null) {
            return;
        }
        pose.yaw = yaw;
        pose.pitch = pitch;
        if (now - this.lastSample >= SAMPLE_MILLIS) {
            append(now, false);
        }

    }

    private @Nullable Pose participant(
            final @NotNull UUID id,
            final long now
    ) {

        if (!following(now) || now < this.lastSample) {
            return null;
        }
        if (this.attacker.equals(id)) {
            return this.source;
        }
        return id.equals(this.target) ? this.opponent : null;

    }

    private void append(
            final long now,
            final boolean hit
    ) {

        this.lastSample = Math.max(this.lastSample, now);
        while (!this.frames.isEmpty() && (this.frames.size() >= this.capacity
                || this.lastSample - this.frames.getFirst().millis() > this.window)) {
            this.frames.removeFirst();
        }
        this.frames.addLast(frame(this.lastSample, hit));

    }

    private @NotNull CombatFrame frame(
            final long timestamp,
            final boolean hit
    ) {

        return new CombatFrame(
                timestamp, this.source.x, this.source.y, this.source.z, this.source.yaw, this.source.pitch,
                this.targetName, this.opponent.x, this.opponent.y, this.opponent.z,
                this.opponent.yaw, this.opponent.pitch, hit
        );

    }

    synchronized @Nullable CombatClip snapshot(
            final long now
    ) {

        if (this.frames.isEmpty() || now >= expires()) {
            return null;
        }
        final long end = Math.max(this.lastSample, Math.min(now, this.followUntil));
        long start = -1L;
        final ArrayList<CombatFrame> copy = new ArrayList<>(this.frames.size() + 1);
        for (final CombatFrame sample : this.frames) {
            if (sample.millis() < end - this.window) {
                continue;
            }
            if (start < 0) {
                start = sample.millis();
            }
            copy.add(new CombatFrame(
                    sample.millis() - start, sample.x(), sample.y(), sample.z(), sample.yaw(), sample.pitch(),
                    sample.targetName(), sample.targetX(), sample.targetY(), sample.targetZ(),
                    sample.targetYaw(), sample.targetPitch(), sample.hit()
            ));
        }
        if (start < 0) {
            return null;
        }
        if (end > this.lastSample) {
            copy.add(frame(end - start, false));
        }
        return new CombatClip(this.attacker, this.name, end, copy);

    }

    private static final class Pose {

        private double x;
        private double y;
        private double z;
        private float yaw;
        private float pitch;

        private void reset(
                final @NotNull Location location
        ) {

            move(location);
            this.yaw = location.getYaw();
            this.pitch = location.getPitch();

        }

        private void move(
                final @NotNull Location location
        ) {

            this.x = location.getX();
            this.y = location.getY();
            this.z = location.getZ();

        }

    }

}
