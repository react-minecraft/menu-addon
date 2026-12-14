package com.g4vrk.menuAddon.replay.view;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemSwingAnimation;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.player.Equipment;
import com.github.retrooper.packetevents.protocol.player.EquipmentSlot;
import com.github.retrooper.packetevents.protocol.player.GameMode;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.player.UserProfile;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityAnimation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfo;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoRemove;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerInfoUpdate;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnPlayer;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSwingAnimation;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A synthetic player on one connection. Never enters a server world or the player registry.
 */
final class ReplayActor implements AutoCloseable {

    private static final AtomicInteger NEXT_ID = new AtomicInteger(-1_310_000_000);

    private final int id = NEXT_ID.getAndDecrement();
    private final UUID uuid = UUID.randomUUID();
    private final User viewer;
    private final ServerVersion version = PacketEvents.getAPI().getServerManager().getVersion();
    private final UserProfile profile;
    private final boolean attacker;
    private boolean spawned;

    ReplayActor(
            final @NotNull User viewer,
            final @NotNull String name,
            final boolean attacker
    ) {

        this.viewer = viewer;
        this.attacker = attacker;
        this.profile = new UserProfile(this.uuid, (attacker ? "A_" : "B_") + name.substring(0, Math.min(14, name.length())));

    }

    int id() {

        return this.id;

    }

    void move(
            final @NotNull Vector3d feet,
            final float yaw,
            final float pitch
    ) {

        if (!this.spawned) {
            spawn(feet, yaw, pitch);
        } else {
            this.viewer.sendPacket(new WrapperPlayServerEntityTeleport(this.id, feet, yaw, pitch, true));
        }
        this.viewer.sendPacket(new WrapperPlayServerEntityHeadLook(this.id, yaw));

    }

    private void spawn(
            final @NotNull Vector3d feet,
            final float yaw,
            final float pitch
    ) {

        this.spawned = true;
        if (this.version.isNewerThanOrEquals(ServerVersion.V_1_19_3)) {
            final var info = new WrapperPlayServerPlayerInfoUpdate.PlayerInfo(this.profile);
            info.setListed(false);
            this.viewer.sendPacket(new WrapperPlayServerPlayerInfoUpdate(
                    WrapperPlayServerPlayerInfoUpdate.Action.ADD_PLAYER, info
            ));
        } else {
            legacyInfo(WrapperPlayServerPlayerInfo.Action.ADD_PLAYER);
        }
        if (this.version.isNewerThanOrEquals(ServerVersion.V_1_20_2)) {
            this.viewer.sendPacket(new WrapperPlayServerSpawnEntity(
                    this.id, this.uuid, EntityTypes.PLAYER, new Location(feet, yaw, pitch), yaw, 0, null
            ));
        } else {
            this.viewer.sendPacket(new WrapperPlayServerSpawnPlayer(this.id, this.uuid, feet, yaw, pitch, List.of()));
        }
        final ItemStack uniform = ItemStack.builder()
                .type(this.attacker ? ItemTypes.DIAMOND_CHESTPLATE : ItemTypes.GOLDEN_CHESTPLATE)
                .amount(1).build();
        this.viewer.sendPacket(new WrapperPlayServerEntityEquipment(this.id, List.of(
                new Equipment(EquipmentSlot.CHEST_PLATE, uniform),
                new Equipment(EquipmentSlot.MAIN_HAND, ItemStack.builder().type(ItemTypes.IRON_SWORD).amount(1).build())
        )));

    }

    private void legacyInfo(
            final WrapperPlayServerPlayerInfo.@NotNull Action action
    ) {

        this.viewer.sendPacket(new WrapperPlayServerPlayerInfo(
                action, new WrapperPlayServerPlayerInfo.PlayerData(null, this.profile, GameMode.SURVIVAL, 0)
        ));

    }

    void swing() {

        if (this.version.isNewerThan(ServerVersion.V_26_2)) {
            this.viewer.sendPacket(new WrapperPlayServerSwingAnimation(
                    this.id, InteractionHand.MAIN_HAND, new ItemSwingAnimation(ItemSwingAnimation.Type.WHACK, 6)
            ));
            return;
        }
        this.viewer.sendPacket(new WrapperPlayServerEntityAnimation(
                this.id, WrapperPlayServerEntityAnimation.EntityAnimationType.SWING_MAIN_ARM
        ));

    }

    @Override
    public void close() {

        if (!this.spawned) {
            return;
        }
        this.spawned = false;
        this.viewer.sendPacket(new WrapperPlayServerDestroyEntities(this.id));
        if (this.version.isNewerThanOrEquals(ServerVersion.V_1_19_3)) {
            this.viewer.sendPacket(new WrapperPlayServerPlayerInfoRemove(this.uuid));
        } else {
            legacyInfo(WrapperPlayServerPlayerInfo.Action.REMOVE_PLAYER);
        }

    }

}
