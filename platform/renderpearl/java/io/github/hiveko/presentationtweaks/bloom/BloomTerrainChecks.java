package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.Overlaps;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import java.io.IOException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

/** At resource load or when leaving Off, a menu may have no marked frame. Check the draw settings. */
public final class BloomTerrainChecks {
    private BloomTerrainChecks() {}

    /** At load the separate FXAA hook fetches both chains. On a slider transition fetch just bloom. */
    public static void afterLoad(Runnable terrain) {
        Runnable sky = () -> guarded("sun and moon", () -> {
            if (BloomSettings.sunAndMoon()) BloomPreload.sky(Minecraft.getInstance());
        });
        Runnable geometry = () -> {
            guarded("terrain", terrain);
            sky.run();
        };
        BloomSettings.whenEnabled(() -> {
            if (!RenderSystem.isOnRenderThread()) return;
            FxaaCompat.preloadBloom(Minecraft.getInstance());
            geometry.run();
        }, sky);
        geometry.run();
    }

    private static void guarded(String name, Runnable prepare) {
        try {
            if (allowed(Minecraft.getInstance()) && PreloadOptions.allowed("terrainPipelines")) prepare.run();
        } catch (RuntimeException | LinkageError failure) {
            LoggerFactory.getLogger("Presentation Tweaks").warn("Skipping optional bloom {} preload", name, failure);
        }
    }

    /** Common guard for the additional float variants. Each caller also checks its own policy. */
    public static boolean allowed(Minecraft mc) {
        if (!RenderSystem.isOnRenderThread() || !BloomSettings.available() || BloomSettings.strength() <= 0f
                || Overlaps.installed(Overlaps.FXAA) != null
                || mc.options == null || mc.gameRenderer == null || mc.options.improvedTransparency().get()
                || mc.gameRenderer.useImprovedTransparency() || ShaderPacks.inUse()
                || "false".equalsIgnoreCase(System.getProperty("cbbg.floatPipelineWarmUp"))) return false;
        String backend = RenderSystem.getDevice().getDeviceInfo().backendName();
        return ("Vulkan".equalsIgnoreCase(backend) || "OpenGL".equalsIgnoreCase(backend)) && cbbgOn();
    }

    /**
     * Whether cbbg is on, by its own mode ("DISABLED" also stands for active shaders). Not asked through its
     * {@code isEnabled()}: on 26.3 CbbgLastStepMixin answers "no" there between two frames while the FXAA result is
     * shown, and a reload inside a world ends between two frames.
     */
    static boolean cbbgOn() {
        try {
            return Class.forName("com.qb20nh.cbbg.CbbgClient").getMethod("getEffectiveMode").invoke(null)
                    instanceof Enum<?> mode && !"DISABLED".equals(mode.name());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return false;
        }
    }

    /** Compare untransformed classes once, before entering a version-specific Sodium factory. */
    public static boolean matches(String id, String expectedVersion, Map<String, String> classes) {
        var mod = FabricLoader.getInstance().getModContainer(id).orElse(null);
        if (mod == null || !expectedVersion.equals(mod.getMetadata().getVersion().getFriendlyString())) return false;
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (var entry : classes.entrySet()) {
                var path = mod.findPath(entry.getKey());
                if (path.isEmpty() || !HexFormat.of().formatHex(digest.digest(Files.readAllBytes(path.get())))
                        .equalsIgnoreCase(entry.getValue())) return false;
            }
            return true;
        } catch (IOException | NoSuchAlgorithmException | SecurityException unavailable) {
            return false;
        }
    }
}
