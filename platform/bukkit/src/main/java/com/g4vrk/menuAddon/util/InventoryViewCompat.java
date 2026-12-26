package com.g4vrk.menuAddon.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Bridges the InventoryView class/interface change and optional region ownership checks.
 */
public final class InventoryViewCompat {

    private static final Method GET_TOP_INVENTORY = resolveTopInventoryMethod();
    private static final @Nullable Method OWNS_ENTITY = ownershipMethod();

    private InventoryViewCompat() {

    }

    public static boolean owns(final @NotNull Player player) {

        if (OWNS_ENTITY == null) {
            return Bukkit.isPrimaryThread();
        }
        try {
            return (boolean) OWNS_ENTITY.invoke(null, player);
        } catch (final ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot check inventory thread ownership", failure);
        }

    }

    private static @Nullable Method ownershipMethod() {

        try {
            return Bukkit.class.getMethod("isOwnedByCurrentRegion", Entity.class);
        } catch (final NoSuchMethodException unavailable) {
            return null;
        }

    }

    public static @NotNull Inventory getTopInventory(
            final @NotNull Player player
    ) {

        return getTopInventory((Object) player.getOpenInventory());

    }

    public static @NotNull Inventory getTopInventory(
            final @NotNull Object view
    ) {

        try {
            return (Inventory) GET_TOP_INVENTORY.invoke(view);
        } catch (final IllegalAccessException exception) {
            throw new IllegalStateException(
                    "Cannot access InventoryView#getTopInventory",
                    exception
            );
        } catch (final InvocationTargetException exception) {
            throw new IllegalStateException(
                    "InventoryView#getTopInventory threw an exception",
                    exception.getCause()
            );
        }

    }

    private static @NotNull Method resolveTopInventoryMethod() {

        try {

            final Class<?> inventoryView = Class.forName("org.bukkit.inventory.InventoryView");

            return inventoryView.getMethod("getTopInventory");

        } catch (final ReflectiveOperationException exception) {

            throw new ExceptionInInitializerError(exception);

        }

    }

}
