package io.github.hiveko.presentationtweaks.fire;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;

import net.minecraft.world.level.BlockGetter;

/**
 * The world copy Sodium's chunk builder works on: its field {@code level}, which the builder sets for each chunk
 * section it builds and which lives in the parent class of {@code BlockRenderer} (in a different package in older
 * Sodium builds). The field is looked up by name once, so this mod needs no Sodium at build time; reading it
 * afterwards is one call per fire block.
 * <p>
 * If the field is not there, holds something that is no world, or cannot be read, that is told to
 * {@link TightFire#chunkBuilderHasNoWorld} once: fire in chunks then keeps the game's height, and so does the
 * frame. A field that is simply empty at the moment is not such a failure.
 */
public final class RendererWorld {
    private static volatile MethodHandle getter = null;
    private static volatile boolean failed = false;

    private RendererWorld() {}

    /** The world of this Sodium block renderer, or null when it has none or it cannot be read. */
    public static BlockGetter of(Object renderer) {
        if (failed) return null;
        MethodHandle handle = getter;
        if (handle == null) {
            handle = find(renderer.getClass());
            if (handle == null) return null;
        }
        Object value;
        try {
            value = handle.invoke(renderer);
        } catch (Error e) {
            throw e; // out of memory and the like are not this mod's to hide
        } catch (Throwable e) {
            return fail("reading its world failed (" + e + ")");
        }
        if (value == null) return null;
        if (value instanceof BlockGetter world) return world;
        return fail("its world is a " + value.getClass().getName() + ", which this mod cannot ask for blocks");
    }

    private static synchronized MethodHandle find(Class<?> type) {
        if (getter != null) return getter;
        if (failed) return null;
        String why = "it has no field named level";
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField("level");
                field.setAccessible(true);
                getter = MethodHandles.lookup().unreflectGetter(field);
                return getter;
            } catch (NoSuchFieldException e) {
                // look in the parent class
            } catch (ReflectiveOperationException | RuntimeException e) {
                why = "its field level cannot be opened (" + e + ")";
                break;
            }
        }
        fail(why);
        return null;
    }

    private static BlockGetter fail(String why) {
        failed = true;
        TightFire.chunkBuilderHasNoWorld(why);
        return null;
    }
}
