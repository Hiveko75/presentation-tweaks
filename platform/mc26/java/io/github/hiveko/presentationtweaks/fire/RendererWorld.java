package io.github.hiveko.presentationtweaks.fire;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;

import net.minecraft.world.level.BlockGetter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The world copy Sodium's chunk builder works on: its field {@code level}, which the builder sets for each chunk
 * section it builds and which lives in the parent class of {@code BlockRenderer} (in a different package in older
 * Sodium builds). The field is looked up by name once, so this mod needs no Sodium at build time; reading it
 * afterwards is one call per fire block.
 */
public final class RendererWorld {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    private static volatile MethodHandle getter;
    private static volatile boolean failed;

    private RendererWorld() {}

    /** The world of this Sodium block renderer, or null when it cannot be read (logged once). */
    public static BlockGetter of(Object renderer) {
        MethodHandle handle = getter;
        if (handle == null) {
            if (failed) return null;
            handle = find(renderer.getClass());
            if (handle == null) return null;
        }
        try {
            return handle.invoke(renderer) instanceof BlockGetter world ? world : null;
        } catch (Throwable e) {
            return null;
        }
    }

    private static synchronized MethodHandle find(Class<?> type) {
        if (getter != null) return getter;
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField("level");
                field.setAccessible(true);
                getter = MethodHandles.lookup().unreflectGetter(field);
                return getter;
            } catch (NoSuchFieldException e) {
                // look in the parent class
            } catch (ReflectiveOperationException | RuntimeException e) {
                break;
            }
        }
        failed = true;
        LOGGER.warn("No floating fire: this Sodium build's chunk builder has no world this mod can read."
                + " Fire in chunks keeps the game's height.");
        return null;
    }
}
