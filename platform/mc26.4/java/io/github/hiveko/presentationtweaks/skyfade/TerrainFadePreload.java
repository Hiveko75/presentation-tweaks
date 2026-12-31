package io.github.hiveko.presentationtweaks.skyfade;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout.Subpass;
import io.github.hiveko.presentationtweaks.Overlaps;
import io.github.hiveko.presentationtweaks.PreloadOptions;
import io.github.hiveko.presentationtweaks.Tweaks;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainChecks;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainPipeline;
import io.github.hiveko.presentationtweaks.fxaa.ShaderPacks;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.ShaderCompilationParameters;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;

/** The Sky Fade and bloom hooks are independent. Both use Sodium's own program cache. */
public final class TerrainFadePreload {
    private TerrainFadePreload() {}

    public static void run(Minecraft mc) {
        prepare(mc, false);
    }

    /** Called only through the guarded bloom hook, including when a separate Sky Fade owns the fade. */
    public static void bloom(Minecraft mc) {
        prepare(mc, true);
    }

    /** The fade also prepares the see-through layer, which Improved Transparency draws another way. Bloom does not. */
    private static boolean supportedRenderer(Minecraft mc, boolean bloom) {
        if (!RenderSystem.isOnRenderThread() || mc.options == null || mc.gameRenderer == null
                || !bloom && (mc.gameRenderer.useImprovedTransparency() || mc.options.improvedTransparency().get())
                || ShaderPacks.inUse() || !Supported.VALUE) return false;
        String backend = RenderSystem.getDevice().getDeviceInfo().backendName();
        return "Vulkan".equalsIgnoreCase(backend) || "OpenGL".equalsIgnoreCase(backend);
    }

    private static void prepare(Minecraft mc, boolean bloom) {
        if (!supportedRenderer(mc, bloom)) return;
        boolean fog = mc.options.improvedFog().get();
        // Only our fade mixin can supply PT_SKY_FADE. Its shader source is patched at reload.
        // Voxy can pause it between draws without a reload, so prepare both marked forms.
        boolean fade = fog && Overlaps.installed(Overlaps.SKY_FADE) == null && SodiumCheck.matches()
                && Tweaks.skyFade() && PreloadOptions.allowed("skyFadePipelines");
        if (!bloom && (!fade || !SkyFade.active())) return;

        Method floats = floatApi();
        if (bloom && floats == null) return;
        warmPasses(bloom, fog, fade, floats);
    }

    private static void warmPasses(boolean bloom, boolean fog, boolean fade, Method floats) {
        var format = ChunkMeshFormats.getCurrent();
        boolean spherical = SodiumClientMod.options().performance.useSphericalRenderFog;
        var base = RenderPassLayouts.COLOR_DEPTH.subpass(0);
        int ready = 0, variants = 0;
        var passes = bloom
                ? List.of(DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT)
                : List.of(DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT, DefaultTerrainRenderPasses.TRANSLUCENT);
        for (var pass : passes) {
            for (boolean mask : new boolean[]{false, true}) {
                var parameters = new ShaderCompilationParameters(pass, null, fog, false, mask, spherical, format);
                var plain = SodiumTerrainPipelines.compileProgram(parameters);
                if (plain == null) continue;
                if (bloom && warmMarked(floats, plain, base)) ready++;
                if (!fade) continue;
                var faded = TerrainFadePipeline.variant(plain);
                if (faded == plain) continue;
                if (bloom) {
                    if (warmMarked(floats, faded, base)) variants++;
                } else if (RenderSystem.getCompiledPipelineNullable(faded, base) != null) {
                    ready++;
                    if (warmFloat(floats, faded, base)) variants++;
                }
            }
        }
        if (bloom) SkyFade.LOGGER.info("Bloom terrain preload float={} withFade={}", ready, variants);
        else SkyFade.LOGGER.info("Sky Fade preload ready={} float={}", ready, variants);
    }

    /** Share the CBBG format selection and the pinned legacy fallback with celestial draws. */
    public static boolean warmFloat(RenderPipeline pipeline, Subpass base) {
        return warmFloat(floatApi(), pipeline, base);
    }

    private static boolean warmMarked(Method method, RenderPipeline pipeline, Subpass base) {
        var variant = BloomTerrainPipeline.variant(pipeline);
        return variant != pipeline && warmFloat(method, variant, base);
    }

    private static boolean warmFloat(Method method, RenderPipeline pipeline, Subpass base) {
        if (method == null) return false;
        try {
            return Boolean.TRUE.equals(method.invoke(null, pipeline, base));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            SkyFade.LOGGER.warn("Skipping optional float pipeline {}", pipeline.getLocation(), failure);
            return false;
        }
    }

    private static Method floatApi() {
        if (!FabricLoader.getInstance().isModLoaded("cbbg")) return null;
        try {
            return Class.forName("com.qb20nh.cbbg.compat.PipelineWarmUp")
                    .getMethod("warm", RenderPipeline.class, Subpass.class);
        } catch (ClassNotFoundException legacy) {
            // Older CBBG has no API. Only Patches can verify its exact private layout.
            try {
                return Class.forName("io.github.hiveko.vanillafinest.fixes.performance.ResourcePreload")
                        .getMethod("warmLegacyFloat", RenderPipeline.class, Subpass.class);
            } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
                return null;
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return null;
        }
    }

    // Drawing supports more versions than eager compilation. Verify the same descriptors as the old preload.
    private static final class Supported {
        static final boolean VALUE = checked();

        private static boolean checked() {
            var loader = FabricLoader.getInstance();
            if (!"26.4.1".equals(loader.getModContainer("minecraft").orElseThrow().getMetadata()
                    .getVersion().getFriendlyString())) return false;
            var classes = Map.of(
                    "net/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer.class",
                    "C2656775733E5A08A300126F2D84E610CC4EDD35E16A4746058B18841EC3F538",
                    "net/caffeinemc/mods/sodium/client/render/chunk/ShaderChunkRenderer.class",
                    "4D91058B3A49067D55E3268ABE6F97D9C6DC2E350FDA811D9255B28666B53982",
                    "net/caffeinemc/mods/sodium/client/render/chunk/shader/ShaderCompilationParameters.class",
                    "1E684C2A360E41E1F387FA610E50CF7DECDA2F641785EF86D2D22DD0155517B2",
                    "net/caffeinemc/mods/sodium/client/render/chunk/shader/SodiumTerrainPipelines.class",
                    "E321A11DC3E9B0FC18E76D2EE9187280A9B8E105DC72ED9A5FCB31EE2E885137",
                    "net/caffeinemc/mods/sodium/client/render/chunk/terrain/DefaultTerrainRenderPasses.class",
                    "0F16663D97DB3EB5D6F99F0A9F358C01792EAC16479F3CA8167D9942D5CAF6DD",
                    "net/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats.class",
                    "5356997C910505DAF002DC72D203EF7BB2DF487BA7035DBE2DD2F0818A278F8C");
            return BloomTerrainChecks.matches("sodium", "0.9.4+mc26.4", classes);
        }
    }
}
