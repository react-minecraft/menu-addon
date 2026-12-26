package com.g4vrk.menuAddon.replay;

import com.g4vrk.menuAddon.menu.MenuManager;
import com.g4vrk.menuAddon.replay.capture.CombatRecorder;
import com.g4vrk.menuAddon.replay.capture.FlagArchive;
import com.g4vrk.menuAddon.replay.config.ReplayConfig;
import com.g4vrk.menuAddon.replay.model.CombatClip;
import com.g4vrk.menuAddon.replay.playback.ReplaySession;
import com.g4vrk.react.api.extension.environment.AddonEnvironment;
import com.g4vrk.react.api.player.TrackedPlayer;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.player.User;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.incendo.cloud.parser.standard.StringParser;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns the recorder and the replay sessions running on individual viewer schedulers.
 */
public final class ReplayController implements Listener, AutoCloseable {

    private static final String[] CONTROLS = {
            "back", "pause", "forward", "speed", "camera", "prev", "next", "restart", "stop"
    };
    private static final String[] ICONS = {"−1s", "Ⅱ/▶", "+1s", "×", "◉", "◀│", "│▶", "↺", "✕"};

    private final ConcurrentHashMap<UUID, ReplaySession> viewers = new ConcurrentHashMap<>();
    private final AddonEnvironment environment;
    private final MenuManager menus;
    private final String literal;
    private final TaskScheduler<Player> scheduler;
    private final CombatRecorder recorder;
    private final FlagArchive archive;
    private volatile ReplayConfig config;
    private volatile boolean closed;

    public ReplayController(
            final @NotNull AddonEnvironment environment,
            final @NotNull MenuManager menus,
            final @NotNull String literal,
            final @NotNull ReplayConfig config
    ) {

        this.environment = environment;
        this.menus = menus;
        this.literal = literal;
        this.scheduler = environment.scheduler().mapEntity(environment.platform()::adaptPlayer);
        this.recorder = new CombatRecorder(config.seconds(), config.maxPlayers());
        this.archive = new FlagArchive(this.recorder, config.maxPlayers());
        this.config = config;

    }

    public void start() {

        this.environment.listeners().register(this.recorder);
        this.environment.listeners().register(this.archive);
        this.environment.listeners().register(this);
        if (this.config.enabled()) {
            this.recorder.start();
        }
        final var commands = this.environment.commands();
        for (final String source : List.of("replay", "flagged")) {
            commands.register("react", commands.command("react").literal(this.literal).literal(source)
                .permission(this.menus.viewPermission())
                .required("player", StringParser.stringParser())
                .handler(context -> {
                    if (context.sender().unwrap(CommandSender.class) instanceof Player viewer) {
                        final String name = context.get("player");
                        this.scheduler.scheduleEntity(viewer, () -> open(
                                viewer, name, null, "flagged".equals(source)
                        ), TickSchedule.instant());
                    }
                }));
        }
        for (final String action : CONTROLS) {
            commands.register("react", commands.command("react").literal(this.literal).literal("playback")
                    .literal(action).permission(this.menus.viewPermission()).handler(context -> {
                        if (context.sender().unwrap(CommandSender.class) instanceof Player viewer) {
                            this.scheduler.scheduleEntity(viewer, () -> control(viewer, action), TickSchedule.instant());
                        }
                    }));
        }

    }

    public void reload(
            final @NotNull ReplayConfig next
    ) {

        if (this.config.seconds() != next.seconds() || this.config.maxPlayers() != next.maxPlayers()) {
            throw new IllegalStateException("Changing the combat buffer size requires restarting the addon");
        }
        this.config = next;
        if (!next.enabled()) {
            this.recorder.close();
            this.archive.clear();
            closeAll();
        } else {
            this.recorder.start();
        }

    }

    private boolean allowed(
            final @NotNull Player viewer
    ) {

        return !this.closed && this.config.enabled() && this.menus.canView(viewer)
                && viewer.hasPermission(this.config.permission());

    }

    public void open(
            final @NotNull Player viewer,
            final @NotNull TrackedPlayer target,
            final boolean flagged
    ) {

        open(viewer, target.name(), target.uniqueId(), flagged);

    }

    private void open(
            final @NotNull Player viewer,
            final @NotNull String name,
            final @Nullable UUID id,
            final boolean flagged
    ) {

        if (!allowed(viewer)) {
            viewer.sendMessage(Component.text(this.config.denied(), NamedTextColor.RED));
            return;
        }
        final CombatClip clip = flagged ? this.archive.get(id, name)
                : id == null ? this.recorder.snapshot(name) : this.recorder.snapshot(id);
        if (clip == null || clip.frames().isEmpty()) {
            viewer.sendMessage(Component.text(flagged ? this.config.noFlag() : this.config.missing(), NamedTextColor.YELLOW));
            return;
        }
        final User user = PacketEvents.getAPI().getPlayerManager().getUser(viewer);
        if (user == null || !viewer.isOnline()) {
            return;
        }
        final TrackedPlayer tracked = this.environment.players().get(clip.attackerId());
        if (tracked != null && tracked.platform().handle() instanceof Player live && !viewer.canSee(live)) {
            viewer.sendMessage(Component.text(this.config.missing(), NamedTextColor.YELLOW));
            return;
        }
        stop(viewer);
        viewer.closeInventory();
        final ReplaySession session = new ReplaySession(
                viewer, user, clip, tracked == null ? List.of() : tracked.history(), this.config
        );
        final UUID key = viewer.getUniqueId();
        this.viewers.put(key, session);
        try {
            if (!allowed(viewer) || !viewer.isOnline()) {
                this.viewers.remove(key, session);
                session.close();
                return;
            }
            session.attach(this.scheduler.scheduleEntity(viewer, task -> {
                try {
                    if (allowed(viewer) && session.tick()) {
                        return;
                    }
                } catch (final RuntimeException failure) {
                    this.environment.logger().warn("Stopped a combat replay", failure);
                }
                if (this.viewers.remove(key, session)) {
                    session.close();
                }
                task.cancel();
            }, TickSchedule.repeating(1, 1)));
        } catch (final RuntimeException failure) {
            this.viewers.remove(key, session);
            session.close();
            throw failure;
        }
        Component controls = Component.text((flagged ? "⚑ " : "▶ ") + clip.attackerName() + " ", NamedTextColor.AQUA)
                .hoverEvent(Component.text(this.config.help()));
        for (int i = 0; i < CONTROLS.length; i++) {
            controls = controls.append(Component.text(" " + ICONS[i] + " ",
                    i == 8 ? NamedTextColor.RED : NamedTextColor.WHITE)
                    .hoverEvent(Component.text(this.config.help())).clickEvent(
                    ClickEvent.runCommand("/react " + this.literal + " playback " + CONTROLS[i])
            ));
        }
        viewer.sendMessage(controls);

    }

    private void control(
            final @NotNull Player viewer,
            final @NotNull String action
    ) {

        if ("stop".equals(action) || !allowed(viewer)) {
            stop(viewer);
            return;
        }
        final ReplaySession session = this.viewers.get(viewer.getUniqueId());
        if (session != null) {
            session.control(action);
        }

    }

    private void stop(
            final @NotNull Player viewer
    ) {

        final ReplaySession session = this.viewers.remove(viewer.getUniqueId());
        if (session != null) {
            session.close();
            if (viewer.isOnline()) {
                viewer.sendActionBar(Component.text(this.config.stopped(), NamedTextColor.GRAY));
            }
        }

    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSlot(
            final @NotNull PlayerItemHeldEvent event
    ) {

        if (this.viewers.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            control(event.getPlayer(), CONTROLS[event.getNewSlot()]);
        }

    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(
            final @NotNull PlayerToggleSneakEvent event
    ) {

        if (event.isSneaking()) {
            stop(event.getPlayer());
        }

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(
            final @NotNull EntityDamageEvent event
    ) {

        if (event.getEntity() instanceof Player viewer) {
            stop(viewer);
        }

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(
            final @NotNull PlayerTeleportEvent event
    ) {

        stop(event.getPlayer());

    }

    @EventHandler
    public void onQuit(
            final @NotNull PlayerQuitEvent event
    ) {

        stop(event.getPlayer());

    }

    private void closeAll() {

        this.viewers.forEach((id, session) -> {
            if (this.viewers.remove(id, session)) {
                try {
                    session.close();
                } catch (final RuntimeException failure) {
                    this.environment.logger().warn("Could not close combat replay for {}", id, failure);
                }
            }
        });

    }

    @Override
    public void close() {

        this.closed = true;
        try {
            this.recorder.close();
        } finally {
            this.archive.clear();
            closeAll();
        }

    }

}
