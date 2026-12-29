package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.junit.jupiter.api.Test;

class CreatureGlowTest {
    @Test
    void failureStopsMarksUntilReloadAndMissingWriterDisablesOnlyCreatureGlow() throws Throwable {
        try (var fabric = mockStatic(FabricLoader.class)) {
            var loader = mock(FabricLoader.class);
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            exerciseMarks();
        }
    }

    private static void exerciseMarks() throws Throwable {
        try (var settings = mockStatic(BloomSettings.class);
             var frame = mockStatic(BloomPass.class);
             var items = mockStatic(BloomItemGlow.class);
             var mesh = mockStatic(BloomCreatureMarkMesh.class)) {
            assertFalse(BloomCreatureGlow.on());
            settings.when(BloomSettings::creatures).thenReturn(true);
            assertFalse(BloomCreatureGlow.on());
            frame.when(BloomPass::marking).thenReturn(true);
            assertFalse(BloomCreatureGlow.on());
            items.when(BloomItemGlow::inWorld).thenReturn(true);
            assertTrue(BloomCreatureGlow.on());
            assertNull(BloomCreatureGlow.markType(null, null));
            assertEquals(0x700000, BloomCreatureGlow.markLight(null, 0x7000f0));
            var state = mock(EntityRenderState.class);
            state.lightCoords = 0xc000f0;
            assertEquals(0xc00000, BloomCreatureGlow.markLight(state, 0x100000));

            var lookup = MethodHandles.privateLookupIn(BloomCreatureGlow.class, MethodHandles.lookup());
            var pack = lookup.findStatic(BloomCreatureGlow.class, "allowsPackMark",
                    MethodType.methodType(boolean.class, String.class));
            assertFalse((boolean) pack.invokeExact("entity_cutout"));
            settings.when(BloomSettings::packTextures).thenReturn(true);
            assertTrue((boolean) pack.invokeExact("entity_cutout"));
            assertTrue((boolean) pack.invokeExact("armor_cutout"));
            assertFalse((boolean) pack.invokeExact("block"));

            var pose = new PoseStack().last();
            var model = mock(Model.class);
            var vertices = mock(VertexConsumer.class);
            assertFalse(BloomCreatureGlow.record(model, null, 0, 0, -1));
            assertFalse(BloomCreatureGlow.record(model, pose, 0, 0, 0));
            mesh.when(BloomCreatureMarkMesh::supported).thenReturn(true);
            assertFalse(BloomCreatureGlow.record(model, pose, 0, 0, -1));
            assertTrue(BloomCreatureGlow.on());
            mesh.when(BloomCreatureMarkMesh::begin).thenReturn(vertices);
            mesh.when(BloomCreatureMarkMesh::finish).thenReturn(true);
            assertTrue(BloomCreatureGlow.record(model, pose, 0, 0, -1));
            BloomCreatureGlow.discard();
            mesh.when(BloomCreatureMarkMesh::begin).thenThrow(new IllegalStateException("simulated failure"));
            assertFalse(BloomCreatureGlow.record(model, pose, 0, 0, -1));
            assertTrue(BloomCreatureGlow.failure());
            assertFalse(BloomCreatureGlow.on());
            BloomCreatureGlow.reloaded();
            assertFalse(BloomCreatureGlow.failure());
            assertTrue(BloomCreatureGlow.on());
            BloomCreatureGlow.copyTo(vertices);
            assertFalse(BloomCreatureGlow.on());
            assertTrue(BloomItemGlow.inWorld());
            BloomCreatureGlow.released();
        }
    }
}
