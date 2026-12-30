package io.github.hiveko.presentationtweaks.fxaa;

import java.lang.reflect.Method;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Whether an Iris shader pack is in use. Asked through Iris' public API
 * ({@code net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse()}) by reflection, so Iris stays
 * optional. If Iris is installed but the API cannot be read, a pack is taken to be in use, so FXAA stays off
 * rather than running on top of a shader pack (logged once).
 * <p>
 * The same check as in Hiveko's OpenGL build of Salt's Anti Aliasing, where it was written.
 */
public final class ShaderPacks {
    private static final Logger LOGGER = LoggerFactory.getLogger("Presentation Tweaks");
    private static final boolean IRIS_LOADED = FabricLoader.getInstance().isModLoaded("iris");
    private static volatile boolean failed = false;

    // First used only with Iris installed. Class initialization publishes the receiver and method together.
    private record Iris(Object api, Method inUse) {
        private static final Iris INSTANCE = find();

        boolean active() throws ReflectiveOperationException {
            return Boolean.TRUE.equals(inUse.invoke(api));
        }

        private static Iris find() {
            try {
                Class<?> type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object api = type.getMethod("getInstance").invoke(null);
                return new Iris(api, api.getClass().getMethod("isShaderPackInUse"));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                unreadable(e);
                return null;
            }
        }
    }

    private ShaderPacks() {}

    /** True while Iris has a shader pack in use. Called on the render thread, once per frame
     * while FXAA is on, and twice a second for the sky fade. */
    public static boolean inUse() {
        if (!IRIS_LOADED) return false;
        Iris iris = Iris.INSTANCE;
        if (iris == null || failed) return true;
        try {
            return iris.active();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            unreadable(e);
            return true;
        }
    }

    private static void unreadable(Throwable cause) {
        LOGGER.warn("Iris is installed but its shader pack state could not be read; FXAA and the sky fade stay off", cause);
    }
}
