package com.g4vrk.menuAddon.replay.capture;

import com.g4vrk.menuAddon.replay.model.CombatClip;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-confirmed melee hits start capture. Packet callbacks only publish look angles.
 * Bukkit listener registration belongs to the addon environment.
 */
public final class CombatRecorder implements Listener, AutoCloseable {

    private final int window;
    private final int maxPlayers;
    private final LinkedHashMap<UUID, CombatTrack> clips = new LinkedHashMap<>();
    private final ConcurrentHashMap<UUID, CombatTrack[]> routes = new ConcurrentHashMap<>();
    private final RotationListener rotations = new RotationListener();

    private volatile boolean running;
    private long nextCleanup;

    public CombatRecorder(
            final int seconds,
            final int maxPlayers
    ) {

        if (seconds < 1 || seconds > 120 || maxPlayers < 1 || maxPlayers > 1024) {
            throw new IllegalArgumentException("Expected 1–120 seconds and 1–1024 replay slots");
        }
        this.window = seconds * 1000;
        this.maxPlayers = maxPlayers;

    }

    public synchronized void start() {

        if (!this.running) {
            PacketEvents.getAPI().getEventManager().registerListener(this.rotations);
            this.running = true;
        }

    }

    @Override
    public synchronized void close() {

        if (!this.running) {
            return;
        }
        this.running = false;
        try {
            PacketEvents.getAPI().getEventManager().unregisterListener(this.rotations);
        } finally {
            this.routes.clear();
            this.clips.clear();
        }

    }

    synchronized @Nullable CombatClip recent(
            final @NotNull UUID attacker,
            final long now
    ) {

        final CombatTrack track = this.clips.get(attacker);
        return this.running && track != null && track.following(now) ? track.snapshot(now) : null;

    }

    public @Nullable CombatClip snapshot(
            final @NotNull UUID attacker
    ) {

        final CombatTrack track;
        final long now = System.currentTimeMillis();
        synchronized (this) {
            cleanup(now);
            track = this.clips.get(attacker);
        }
        return track == null ? null : track.snapshot(now);

    }

    public @Nullable CombatClip snapshot(
            final @NotNull String playerName
    ) {

        CombatTrack latest = null;
        final long now = System.currentTimeMillis();
        synchronized (this) {
            cleanup(now);
            for (final CombatTrack track : this.clips.values()) {
                if (track.name().equalsIgnoreCase(playerName)) {
                    latest = track;
                }
            }
        }
        return latest == null ? null : latest.snapshot(now);

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(
            final @NotNull EntityDamageByEntityEvent event
    ) {

        if (!this.running || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
                || !(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof Player victim) || attacker == victim) {
            return;
        }
        final UUID id = attacker.getUniqueId();
        final UUID target = victim.getUniqueId();
        final Location from = attacker.getLocation();
        final Location to = victim.getLocation();
        if (from.getWorld() != to.getWorld()) {
            return;
        }
        synchronized (this) {
            if (!this.running) {
                return;
            }
            final long now = System.currentTimeMillis();
            cleanup(now);
            CombatTrack track = this.clips.remove(id);
            if (track == null || !track.name().equals(attacker.getName())) {
                if (track != null) {
                    detach(track);
                }
                if (this.clips.size() >= this.maxPlayers) {
                    final Iterator<CombatTrack> oldest = this.clips.values().iterator();
                    detach(oldest.next());
                    oldest.remove();
                }
                track = new CombatTrack(id, attacker.getName(), this.window);
            }
            this.clips.put(id, track);
            final UUID previous = track.target();
            if (previous != null && !previous.equals(target)) {
                unlink(previous, track);
            }
            track.hit(from, target, victim.getName(), to, now);
            link(id, track);
            link(target, track);
        }

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(
            final @NotNull PlayerMoveEvent event
    ) {

        if (!this.running || this.routes.isEmpty()) {
            return;
        }
        final UUID id = event.getPlayer().getUniqueId();
        final CombatTrack[] tracks = this.routes.get(id);
        final Location to = event.getTo();
        if (tracks == null || to == null) {
            return;
        }
        final long now = System.currentTimeMillis();
        for (final CombatTrack track : tracks) {
            if (track.following(now)) {
                track.move(id, to, now);
            }
        }

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(
            final @NotNull PlayerTeleportEvent event
    ) {

        stop(event.getPlayer().getUniqueId());

    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(
            final @NotNull PlayerQuitEvent event
    ) {

        stop(event.getPlayer().getUniqueId());

    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(
            final @NotNull PlayerDeathEvent event
    ) {

        stop(event.getEntity().getUniqueId());

    }

    private synchronized void stop(
            final @NotNull UUID id
    ) {

        final CombatTrack[] tracks = this.routes.get(id);
        if (tracks != null) {
            final long now = System.currentTimeMillis();
            for (final CombatTrack track : tracks) {
                track.stop(now);
                detach(track);
            }
        }

    }

    private void cleanup(
            final long now
    ) {

        if (now < this.nextCleanup) {
            return;
        }
        this.nextCleanup = now + 5000;
        final Iterator<CombatTrack> iterator = this.clips.values().iterator();
        while (iterator.hasNext()) {
            final CombatTrack track = iterator.next();
            if (!track.following(now)) {
                detach(track);
            }
            if (now >= track.expires()) {
                iterator.remove();
            }
        }

    }

    private void detach(
            final @NotNull CombatTrack track
    ) {

        unlink(track.attacker(), track);
        final UUID target = track.target();
        if (target != null) {
            unlink(target, track);
        }

    }

    private void link(
            final @NotNull UUID id,
            final @NotNull CombatTrack track
    ) {

        final CombatTrack[] current = this.routes.get(id);
        if (current == null) {
            this.routes.put(id, new CombatTrack[]{track});
            return;
        }
        for (final CombatTrack existing : current) {
            if (existing == track) {
                return;
            }
        }
        final CombatTrack[] next = Arrays.copyOf(current, current.length + 1);
        next[current.length] = track;
        this.routes.put(id, next);

    }

    private void unlink(
            final @NotNull UUID id,
            final @NotNull CombatTrack track
    ) {

        final CombatTrack[] current = this.routes.get(id);
        if (current == null) {
            return;
        }
        for (int i = 0; i < current.length; i++) {
            if (current[i] != track) {
                continue;
            }
            if (current.length == 1) {
                this.routes.remove(id);
            } else {
                final CombatTrack[] next = Arrays.copyOf(current, current.length - 1);
                if (i < next.length) {
                    next[i] = current[next.length];
                }
                this.routes.put(id, next);
            }
            return;
        }

    }

    private final class RotationListener extends PacketListenerAbstract {

        private RotationListener() {

            super(PacketListenerPriority.MONITOR);

        }

        @Override
        public void onPacketReceive(
                final @NotNull PacketReceiveEvent event
        ) {

            final PacketTypeCommon type = event.getPacketType();
            if (type != PacketType.Play.Client.PLAYER_ROTATION
                    && type != PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
                return;
            }
            if (event.isCancelled() || !running || routes.isEmpty()) {
                return;
            }
            final UUID id = event.getUser().getUUID();
            final CombatTrack[] tracks = id == null ? null : routes.get(id);
            if (tracks == null) {
                return;
            }
            final long now = System.currentTimeMillis();
            for (int i = 0; i < tracks.length; i++) {
                if (!tracks[i].following(now)) {
                    continue;
                }
                final var location = new WrapperPlayClientPlayerFlying(event).getLocation();
                final float yaw = location.getYaw();
                final float pitch = location.getPitch();
                if (Float.isFinite(yaw) && Float.isFinite(pitch) && Math.abs(pitch) <= 90) {
                    for (int j = i; j < tracks.length; j++) {
                        if (tracks[j].following(now)) {
                            tracks[j].rotate(id, yaw, pitch, now);
                        }
                    }
                }
                return;
            }

        }

    }

}
