package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkVertexType;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.minecraft.client.renderer.oit.OitStage;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

/**
 * 26.3 uses the live colour format and one cached pipeline per terrain pass.
 *
 * <p>For four Sodium builds, told apart by the fingerprints of the classes this touches ({@link Supported}). All keep
 * the terrain programs in the same static map and build them the same way; what differs is how the program of a
 * pass is asked for. In 0.9.2 and 0.9.3-beta.1 that is {@code compileProgram(pass, stage)}. In 0.9.3 and 0.9.4 the method takes a third
 * argument, a record with the "spherical render distance fog" setting, which only Sodium can make, and the programs
 * are built again when that setting changes. There {@code begin(pass, stage)} is called instead: it makes the record
 * from the setting, asks for the program and keeps it in {@code activeProgram}, and does nothing else. A program
 * prepared here is therefore the one the first frame draws with; after a change of that setting Sodium's new
 * programs get their bloom variant at their first draw.</p>
 */
public final class BloomTerrainPreload {
    private BloomTerrainPreload() {}

    public static void run(Minecraft mc) {
        if (!Supported.VALUE) return;
        var target = FxaaCompat.colorOwner(mc.gameRenderer.mainRenderTarget());
        if (target == null || target.getColorTexture() == null) return;
        GpuFormat format = target.getColorTexture().getFormat();
        if (format != GpuFormat.RGBA16_FLOAT && format != GpuFormat.RGBA32_FLOAT) return;
        var programs = new Programs(ChunkMeshFormats.getCurrent());
        int ready = 0;
        for (var pass : List.of(DefaultTerrainRenderPasses.SOLID, DefaultTerrainRenderPasses.CUTOUT)) {
            var base = programs.of(pass);
            var variant = BloomTerrainPipeline.variant(base, format);
            if (variant != base && RenderSystem.getCompiledPipelineNullable(variant) != null) ready++;
        }
        LoggerFactory.getLogger("Presentation Tweaks").info("Bloom terrain preload ready={} format={}", ready, format);
    }

    // Same adapter as Modpack Patches. ShaderChunkRenderer stores the vertex format and uses its
    // static programs map. No DefaultChunkRenderer, draw context or temporary image is created.
    private static final class Programs extends ShaderChunkRenderer {
        Programs(ChunkVertexType type) {
            super(type);
        }

        /** {@code begin(pass, stage)} of Sodium 0.9.3 and 0.9.4; not looked for with the two older builds. */
        private static final MethodHandle BEGIN = Supported.NEW ? findBegin() : null;

        private static MethodHandle findBegin() {
            try {
                // protected in Sodium's class: found from here, a subclass, and only callable on this class
                return MethodHandles.lookup().findVirtual(Programs.class, "begin",
                        MethodType.methodType(void.class, TerrainRenderPass.class, OitStage.class));
            } catch (ReflectiveOperationException | RuntimeException missing) {
                return null;
            }
        }

        RenderPipeline of(TerrainRenderPass pass) {
            // A null stage is what begin() passes while Improved Transparency is off.
            if (!Supported.NEW) return compileProgram(pass, null);
            if (BEGIN == null) throw new IllegalStateException("Sodium's begin(pass, stage) was not found");
            try {
                BEGIN.invokeExact(this, pass, (OitStage) null);
            } catch (RuntimeException | Error error) {
                throw error;
            } catch (Throwable checked) {
                throw new IllegalStateException(checked);
            }
            RenderPipeline program = activeProgram;
            // all that Sodium's end() does
            activeProgram = null;
            return program;
        }

        @Override public void prepare(ChunkRenderListIterable lists, CameraTransform camera, boolean translucent) {}

        @Override public void render(ChunkRenderMatrices matrices, ChunkRenderListIterable lists, TerrainRenderPass pass,
                CameraTransform camera, FogParameters fog, boolean indexed, RenderPass renderPass, GpuSampler sampler,
                GpuBufferSlice slice, GpuBuffer buffer, OitStage stage) {}

        @Override public void rotate() {}
    }

    private static final class Supported {
        // The classes that differ between the builds. They stand first: the checks below read them.
        private static final String OLD_DRAW = "E83545A59EDE6438A5FB9E6F2615FF7BDEA505B8ACFBD3BBF1D34E2303134B55";
        private static final String NEW_DRAW = "D842999610BFAD58D0D9CAA84642E78DAB67741FA62281EE088BC561BA54D948";
        private static final String OLD_SHADER = "D8F347E89B4B35EB30418AE5D6227703E8C87446C58EF1483D31AD5787E907B0";
        private static final String SHADER_0_9_3 = "038143F288F601AC181D2519C1F201860EE37B1E75FACC735BD68DC0A5E93E12";
        private static final String SHADER_0_9_4 = "788D4D71810E5CEF2A5349724473D484139D8101CF2ECFA68D6B33507A2C9494";
        private static final String OLD_SECTIONS = "E6649305507D88355B694A673FCD2BC200444DC166B774BA4A65AAFA1F9440CC";
        private static final String NEW_SECTIONS = "2A9CD02B65FB14EEB9FC2F083236CB24834D76BA1AF4BED4182123760BF52C86";

        // Iris can change vertex selection even before a world exists. Keep the same pins as Patches.
        // (Sodium 0.9.3 and 0.9.4 do not start with Iris 1.12.0 or older, so with them this means: no Iris.)
        private static final boolean IRIS = !FabricLoader.getInstance().isModLoaded("iris")
                || BloomTerrainChecks.matches("iris", "1.11.7+mc26.3", Map.of(
                        "net/irisshaders/iris/compat/sodium/mixin/MixinShaderChunkRenderer.class",
                        "18D5E3DA2D58D9AF72E34AA08FAE62961FEB5814777CF0F9F05F7EE1C2B655FE"));
        /** Sodium 0.9.3-beta.1 and 0.9.2, whose seven classes are the very same files: {@code compileProgram(pass, stage)}. */
        private static final boolean OLD = IRIS && (sodium("0.9.3-beta.1", OLD_DRAW, OLD_SHADER, OLD_SECTIONS)
                || sodium("0.9.2", OLD_DRAW, OLD_SHADER, OLD_SECTIONS));
        /**
         * Sodium 0.9.4 and 0.9.3 for 26.3 (the files on Modrinth of 7 December and 21 November 2026):
         * {@code begin(pass, stage)}. The two differ in one of the seven classes, and there only in a shader define
         * (0.9.3 still sets USE_FOG).
         */
        static final boolean NEW = IRIS && !OLD && (sodium("0.9.4", NEW_DRAW, SHADER_0_9_4, NEW_SECTIONS)
                || sodium("0.9.3", NEW_DRAW, SHADER_0_9_3, NEW_SECTIONS));
        static final boolean VALUE = OLD || NEW;

        /** This Sodium version, with the seven classes the preload relies on. The four without a name here are the same in all. */
        private static boolean sodium(String version, String draw, String shader, String sections) {
            return BloomTerrainChecks.matches("sodium", version + "+mc26.3", Map.of(
                    "net/caffeinemc/mods/sodium/client/render/chunk/ChunkRenderer.class",
                    "442213E7B32D2F7D6AE109C6BCD102C289D90B5A230CABA009F1C3007CE240CB",
                    "net/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer.class", draw,
                    "net/caffeinemc/mods/sodium/client/render/chunk/ShaderChunkRenderer.class", shader,
                    "net/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager.class", sections,
                    "net/caffeinemc/mods/sodium/client/render/chunk/terrain/DefaultTerrainRenderPasses.class",
                    "0F16663D97DB3EB5D6F99F0A9F358C01792EAC16479F3CA8167D9942D5CAF6DD",
                    "net/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass.class",
                    "9711D563D3C57A4F15F7895B649A3E98158D9ABCA2C2DB9946474F0F02320583",
                    "net/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats.class",
                    "5356997C910505DAF002DC72D203EF7BB2DF487BA7035DBE2DD2F0818A278F8C"));
        }
    }
}
