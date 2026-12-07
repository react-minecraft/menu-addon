package com.g4vrk.menuAddon.config;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A menu that another addon registered through the menu API.
 *
 * <p>Material, name, lore and owner of a button may hold {@code {key}} placeholders that the
 * owner of the menu fills in on every redraw.</p>
 *
 * @param title   the title template
 * @param size    the inventory size, a multiple of nine up to 54
 * @param buttons the buttons in the order they are drawn
 */
public record CustomMenuTemplate(
        @NotNull String title,
        int size,
        @NotNull List<Button> buttons
) {

    private static final Pattern BUTTON_ID = Pattern.compile("[a-z0-9_-]{1,64}");
    private static final int DEFAULT_SIZE = 27;

    public CustomMenuTemplate {

        buttons = List.copyOf(buttons);

    }

    /**
     * Reads a template from a YAML document.
     *
     * @param yaml the document
     * @return the template
     * @throws IllegalArgumentException when the document is not a valid template
     */
    public static @NotNull CustomMenuTemplate parse(final @NotNull String yaml) {

        final ConfigurationNode root;
        try {
            root = YamlConfigurationLoader.builder()
                    .source(() -> new BufferedReader(new StringReader(yaml)))
                    .build()
                    .load();
        } catch (final ConfigurateException exception) {
            throw new IllegalArgumentException("Invalid menu template: " + exception.getMessage(), exception);
        }

        final int size = root.node("size").virtual() ? DEFAULT_SIZE : ConfigurationUtil.inventorySize(root.node("size"));
        final List<Button> buttons = new ArrayList<>();
        for (final ConfigurationNode node : root.node("items").childrenMap().values()) {
            final String id = String.valueOf(node.key());
            if (!BUTTON_ID.matcher(id).matches()) {
                throw new IllegalArgumentException("Invalid button id: " + id);
            }
            buttons.add(new Button(id, readItem(node, size), node.node("owner").getString()));
        }
        if (buttons.isEmpty()) {
            throw new IllegalArgumentException("A menu template needs at least one item");
        }

        return new CustomMenuTemplate(root.node("title").getString("&r"), size, buttons);

    }

    private static @NotNull ItemConfiguration readItem(
            final @NotNull ConfigurationNode node,
            final int size
    ) {

        final String configured = node.node("material").getString();
        final String material = configured != null && configured.indexOf('{') >= 0
                ? configured.trim().toLowerCase(Locale.ROOT)
                : ConfigurationUtil.material(node.node("material"), "minecraft:stone");

        return new ItemConfiguration(
                material,
                ConfigurationUtil.color(node.node("color")),
                node.node("name").getString("&r"),
                ConfigurationUtil.strings(node.node("lore")),
                ConfigurationUtil.slots(node.node("slots"), size),
                List.of(),
                List.of()
        );

    }

    /**
     * One button of the template.
     *
     * @param id    the item id, which click handlers are bound to
     * @param item  the item content and its slots
     * @param owner the placeholder template of the head owner's UUID, or {@code null}
     */
    public record Button(
            @NotNull String id,
            @NotNull ItemConfiguration item,
            @Nullable String owner
    ) {

    }

}
