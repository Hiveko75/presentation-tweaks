package io.github.hiveko.presentationtweaks.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import io.github.hiveko.presentationtweaks.fxaa.FxaaCompat;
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

/** 26.3 uses the live colour format and one cached pipeline per terrain pass. */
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

        RenderPipeline of(TerrainRenderPass pass) {
            // A null stage is what begin() passes while Improved Transparency is off.
            return compileProgram(pass, null);
        }

        @Override public void prepare(ChunkRenderListIterable lists, CameraTransform camera, boolean translucent) {}

        @Override public void render(ChunkRenderMatrices matrices, ChunkRenderListIterable lists, TerrainRenderPass pass,
                CameraTransform camera, FogParameters fog, boolean indexed, RenderPass renderPass, GpuSampler sampler,
                GpuBufferSlice slice, GpuBuffer buffer, OitStage stage) {}

        @Override public void rotate() {}
    }

    private static final class Supported {
        // Iris can change vertex selection even before a world exists. Keep the same pins as Patches.
        static final boolean VALUE = (!FabricLoader.getInstance().isModLoaded("iris")
                || BloomTerrainChecks.matches("iris", "1.11.7+mc26.3", Map.of(
                        "net/irisshaders/iris/compat/sodium/mixin/MixinShaderChunkRenderer.class",
                        "18D5E3DA2D58D9AF72E34AA08FAE62961FEB5814777CF0F9F05F7EE1C2B655FE")))
                && BloomTerrainChecks.matches("sodium", "0.9.3-beta.1+mc26.3", Map.of(
                "net/caffeinemc/mods/sodium/client/render/chunk/ChunkRenderer.class",
                "442213E7B32D2F7D6AE109C6BCD102C289D90B5A230CABA009F1C3007CE240CB",
                "net/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer.class",
                "E83545A59EDE6438A5FB9E6F2615FF7BDEA505B8ACFBD3BBF1D34E2303134B55",
                "net/caffeinemc/mods/sodium/client/render/chunk/ShaderChunkRenderer.class",
                "D8F347E89B4B35EB30418AE5D6227703E8C87446C58EF1483D31AD5787E907B0",
                "net/caffeinemc/mods/sodium/client/render/chunk/RenderSectionManager.class",
                "E6649305507D88355B694A673FCD2BC200444DC166B774BA4A65AAFA1F9440CC",
                "net/caffeinemc/mods/sodium/client/render/chunk/terrain/DefaultTerrainRenderPasses.class",
                "0F16663D97DB3EB5D6F99F0A9F358C01792EAC16479F3CA8167D9942D5CAF6DD",
                "net/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass.class",
                "9711D563D3C57A4F15F7895B649A3E98158D9ABCA2C2DB9946474F0F02320583",
                "net/caffeinemc/mods/sodium/client/render/chunk/vertex/format/ChunkMeshFormats.class",
                "5356997C910505DAF002DC72D203EF7BB2DF487BA7035DBE2DD2F0818A278F8C"));
    }
}
