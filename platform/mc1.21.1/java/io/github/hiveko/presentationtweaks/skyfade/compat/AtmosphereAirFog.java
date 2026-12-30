package io.github.hiveko.presentationtweaks.skyfade.compat;

import java.lang.reflect.Field;

import io.github.hiveko.presentationtweaks.skyfade.FogRange;
import io.github.hiveko.presentationtweaks.skyfade.SkyFade;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The fog Atmosphere Tweaks puts into the air on Minecraft 1.21.1 (biomes, rain), for {@link DhFog}. The game has a
 * single fog there, so that mod adds this one to the terrain shaders itself, and Distant Horizons neither removes it
 * nor knows of it. Its distances are read from the fields {@code on}, {@code from} and {@code to} of its class AirFog.
 */
public final class AtmosphereAirFog {
    private static Field on = null;
    private static Field from = null;
    private static Field to = null;
    private static boolean looked = false;

    private AtmosphereAirFog() {}

    /** Start and end in blocks, or null while there is no such fog. */
    public static FogRange distances() {
        if (!looked) find();
        if (to == null) return null;
        try {
            return on.getBoolean(null) ? new FogRange(from.getFloat(null), to.getFloat(null)) : null;
        } catch (IllegalAccessException | RuntimeException e) {
            failed(e);
            return null;
        }
    }

    private static void find() {
        looked = true;
        if (!FabricLoader.getInstance().isModLoaded("atmosphere-tweaks")) return;
        try {
            Class<?> fog = Class.forName("io.github.hiveko.atmospheretweaks.AirFog");
            on = field(fog, "on");
            from = field(fog, "from");
            to = field(fog, "to");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            failed(e);
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void failed(Throwable e) {
        to = null;
        SkyFade.LOGGER.warn("Sky Fade could not read Atmosphere Tweaks' fog ({}); Distant Horizons does not get it", e.toString());
    }
}
