package io.github.hiveko.presentationtweaks.skyfade;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout.Subpass;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainPipeline;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.caffeinemc.mods.sodium.client.SodiumClientMod;
import net.caffeinemc.mods.sodium.client.render.chunk.shader.SodiumTerrainPipelines;
import net.caffeinemc.mods.sodium.client.render.chunk.vertex.format.ChunkMeshFormats;
import net.fabricmc.loader.api.FabricLoader;
import org.junit.jupiter.api.Test;

public class TerrainPassTest {
    private static final List<RenderPipeline> PREPARED = new ArrayList<>();

    public static boolean warm(RenderPipeline variant, Subpass subpass) {
        assertNotNull(subpass);
        PREPARED.add(variant);
        return true;
    }

    @Test
    void bloomSkipsTranslucencyAndRespectsTheSeparateFadeSwitch() throws Throwable {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var owner = TerrainFadePreload.class;
        var passes = MethodHandles.privateLookupIn(owner, MethodHandles.lookup()).findStatic(owner, "warmPasses",
                MethodType.methodType(void.class, boolean.class, boolean.class, boolean.class, Method.class));
        var floatApi = TerrainPassTest.class.getMethod("warm", RenderPipeline.class, Subpass.class);
        var base = mock(RenderPipeline.class);
        var fog = mock(RenderPipeline.class);
        var light = mock(RenderPipeline.class);
        var both = mock(RenderPipeline.class);
        var loader = mock(FabricLoader.class);
        PREPARED.clear();
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var sodium = mockStatic(SodiumClientMod.class, RETURNS_DEEP_STUBS);
                 var formats = mockStatic(ChunkMeshFormats.class, RETURNS_DEEP_STUBS);
                 var programs = mockStatic(SodiumTerrainPipelines.class);
                 var render = mockStatic(RenderSystem.class, RETURNS_DEEP_STUBS);
                 var fade = mockStatic(TerrainFadePipeline.class);
                 var bloom = mockStatic(BloomTerrainPipeline.class)) {
                var options = SodiumClientMod.options();
                var performance = options.getClass().getField("performance");
                performance.setAccessible(true);
                performance.set(options, mock(performance.getType()));
                programs.when(() -> SodiumTerrainPipelines.compileProgram(any())).thenReturn(base);
                fade.when(() -> TerrainFadePipeline.variant(base)).thenReturn(fog);
                bloom.when(() -> BloomTerrainPipeline.variant(base)).thenReturn(light);
                bloom.when(() -> BloomTerrainPipeline.variant(fog)).thenReturn(both);
                passes.invoke(true, true, false, floatApi);
                assertEquals(java.util.Collections.nCopies(4, light), PREPARED);
                fade.verifyNoInteractions();
                PREPARED.clear();
                passes.invoke(true, true, true, floatApi);
                assertEquals(List.of(light, both, light, both, light, both, light, both), PREPARED);
                PREPARED.clear();
                passes.invoke(false, true, true, floatApi);
                assertEquals(java.util.Collections.nCopies(6, fog), PREPARED);
                assertCalls(programs, () -> SodiumTerrainPipelines.compileProgram(any()), times(14));
                PREPARED.clear();
                programs.when(() -> SodiumTerrainPipelines.compileProgram(any())).thenReturn(null);
                passes.invoke(true, false, true, floatApi);
                assertTrue(PREPARED.isEmpty());
            }
        }
    }
}
