package com.g4vrk.menuAddon.replay.view;

import com.g4vrk.menuAddon.replay.model.CombatFrame;
import com.g4vrk.menuAddon.replay.playback.ReplayTimeline;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCamera;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Projects the duel into the viewer's loaded chunks. Both actors share one translation.
 */
public final class ReplayStage implements AutoCloseable {

    private final Player viewer;
    private final User user;
    private final ReplayActor attacker;
    private final Location anchor;
    private final int camera;
    private final double centerX;
    private final double centerZ;
    private final double baseY;
    private final double stageX;
    private final double stageZ;
    private ReplayActor target;
    private String targetName;
    private boolean attached;
    private boolean closed;

    public ReplayStage(
            final @NotNull Player viewer,
            final @NotNull User user,
            final @NotNull String name,
            final @NotNull CombatFrame first
    ) {

        this.viewer = viewer;
        this.user = user;
        this.camera = viewer.getEntityId();
        this.anchor = viewer.getLocation();
        this.attacker = new ReplayActor(user, name, true);
        this.centerX = (first.x() + first.targetX()) * 0.5;
        this.centerZ = (first.z() + first.targetZ()) * 0.5;
        this.baseY = this.anchor.getY() - first.y();
        final double yaw = Math.toRadians(this.anchor.getYaw());
        this.stageX = this.anchor.getX() - Math.sin(yaw) * 5;
        this.stageZ = this.anchor.getZ() + Math.cos(yaw) * 5;

    }

    public boolean inRange() {

        return this.anchor.getWorld() == this.viewer.getWorld()
                && this.anchor.distanceSquared(this.viewer.getLocation()) < 64;

    }

    public void render(
            final @NotNull ReplayTimeline timeline,
            final boolean pov,
            final boolean hit
    ) {

        if (this.closed) {
            return;
        }
        final CombatFrame a = timeline.current();
        final CombatFrame b = timeline.next();
        final double t = timeline.fraction();
        final double u = a.targetName().equals(b.targetName()) ? t : 0;
        if (!a.targetName().equals(this.targetName)) {
            if (this.target != null) {
                this.target.close();
            }
            this.targetName = a.targetName();
            this.target = new ReplayActor(this.user, this.targetName, false);
        }
        final double x = lerp(a.x(), b.x(), t);
        final double y = lerp(a.y(), b.y(), t);
        final double z = lerp(a.z(), b.z(), t);
        final double tx = lerp(a.targetX(), b.targetX(), u);
        final double ty = lerp(a.targetY(), b.targetY(), u);
        final double tz = lerp(a.targetZ(), b.targetZ(), u);
        final double dx = this.stageX - (pov ? this.centerX : (x + tx) * 0.5);
        final double dz = this.stageZ - (pov ? this.centerZ : (z + tz) * 0.5);
        final double dy = pov ? this.baseY : this.anchor.getY() - Math.min(y, ty);
        this.attacker.move(new Vector3d(x + dx, y + dy, z + dz),
                angle(a.yaw(), b.yaw(), t), (float) lerp(a.pitch(), b.pitch(), t));
        this.target.move(new Vector3d(tx + dx, ty + dy, tz + dz),
                angle(a.targetYaw(), b.targetYaw(), u), (float) lerp(a.targetPitch(), b.targetPitch(), u));
        if (pov != this.attached) {
            this.user.sendPacket(new WrapperPlayServerCamera(pov ? this.attacker.id() : this.camera));
            this.attached = pov;
        }
        if (hit) {
            this.attacker.swing();
            this.viewer.spawnParticle(Particle.CRIT, tx + dx, ty + dy + 1.15, tz + dz, 9, 0.23, 0.28, 0.23, 0.06);
            this.viewer.playSound(this.anchor, "entity.player.attack.strong", 0.34F, 1.12F);
        }

    }

    private static double lerp(
            final double from,
            final double to,
            final double t
    ) {

        return from + (to - from) * t;

    }

    private static float angle(
            final float from,
            final float to,
            final double t
    ) {

        return (float) (from + Math.IEEEremainder((double) to - from, 360) * t);

    }

    @Override
    public void close() {

        if (this.closed) {
            return;
        }
        this.closed = true;
        try {
            if (this.attached) {
                this.user.sendPacket(new WrapperPlayServerCamera(this.camera));
            }
        } finally {
            try {
                this.attacker.close();
            } finally {
                if (this.target != null) {
                    this.target.close();
                }
            }
        }

    }

}
