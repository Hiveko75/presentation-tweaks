package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTypeNameAccessor;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.junit.jupiter.api.Test;

class LegacyMarksTest {

    @BeforeAll
    static void bootstrap() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @AfterEach
    void reset() {
        BloomItemGlow.world(false);
        BloomItemGlow.reloaded();
        BloomCreatureGlow.drawing(null, 0);
        BloomCreatureGlow.reloaded();
        BloomParticles.frame(false);
        BloomParticles.reloaded();
    }

    @Test
    void frameFailureLeavesTheItemAndPoseIntact() throws Exception {
        var pose = new PoseStack();
        var frame = mock(ItemFrame.class);
        var blocks = mock(BlockRenderDispatcher.class, RETURNS_DEEP_STUBS);
        var model = mock(BakedModel.class);
        var centre = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        var border = mock(BakedQuad.class, RETURNS_DEEP_STUBS);
        when(frame.getDirection()).thenReturn(Direction.NORTH);
        doReturn(EntityType.GLOW_ITEM_FRAME).when(frame).getType();
        when(frame.getItem()).thenReturn(ItemStack.EMPTY);
        when(centre.getSprite().contents().name()).thenReturn(ResourceLocation.withDefaultNamespace("block/glow_item_frame"));
        when(blocks.getBlockModelShaper().getModelManager().getModel(any())).thenReturn(model);
        when(model.getQuads(isNull(), isNull(), any())).thenReturn(List.of(border, centre));
        var vertices = mock(VertexConsumer.class);
        try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
             var dark = mockStatic(BloomDark.class); var queue = mockStatic(MarkQueue.class);
             var shaders = mockStatic(BloomShaders.class); var render = mockStatic(RenderSystem.class)) {
            pass.when(BloomPass::marking).thenReturn(true);
            settings.when(BloomSettings::items).thenReturn(true);
            BloomItemGlow.world(true);
            var shader = mock(ShaderInstance.class);
            shaders.when(() -> BloomShaders.mark(anyString(), anyString(), any(String[].class))).thenReturn(shader);
            queue.when(() -> MarkQueue.buffer(any())).thenReturn(vertices);
            BloomFrameGlow.mark(blocks, frame, Vec3.ZERO, 0x00F000F0, pose);
            verify(vertices).putBulkData(any(), eq(centre), anyFloat(), anyFloat(), anyFloat(), anyFloat(),
                    eq(0x00F00000), anyInt());
            assertTrue(pose.clear());
            assertTrue(BloomItemGlow.isFrame(BloomItemGlow.frame(true)));
            assertSame(shader, BloomItemGlow.frame(false).shader());
            BloomItemGlow.frameFailed(new IllegalStateException("frame"));
            BloomFrameGlow.mark(blocks, frame, Vec3.ZERO, 0, pose);
            verifyNoMoreInteractions(vertices);
            assertFalse(BloomItemGlow.failure());
            assertTrue(BloomItemGlow.frameFailure());
            BloomItemGlow.reloaded();
            assertFalse(BloomItemGlow.frameFailure());
            var type = new MarkType("test", mock(RenderType.class), () -> { throw new IOException("missing"); }, false);
            type.setupRenderState();
            assertThrows(IllegalStateException.class, type::shader);
            type.clearRenderState();
        }
    }

    @Test
    void itemSkipsGuiAndRestoresPoseWhenModelThrows() {
        var pose = new PoseStack();
        var model = mock(BakedModel.class, RETURNS_DEEP_STUBS);
        var torch = new ItemStack(Items.TORCH);
        try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
             var dark = mockStatic(BloomDark.class); var queue = mockStatic(MarkQueue.class)) {
            pass.when(BloomPass::marking).thenReturn(true);
            settings.when(BloomSettings::items).thenReturn(true);
            BloomItemGlow.world(true);
            BloomItemGlow.mark(torch, ItemDisplayContext.GUI, false, pose, 0, 0, model);
            verifyNoInteractions(model);
            var quad = mock(BakedQuad.class);
            when(model.getQuads(isNull(), nullable(Direction.class), any())).thenReturn(List.of(quad));
            var vertices = mock(VertexConsumer.class);
            queue.when(() -> MarkQueue.buffer(any())).thenReturn(vertices);
            for (boolean night : List.of(false, true)) {
                dark.when(BloomDark::test).thenReturn(night);
                BloomItemGlow.mark(torch, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, false, pose, 0, 0, model);
                assertTrue(pose.clear());
            }
            verify(vertices, times(14)).putBulkData(any(), eq(quad), anyFloat(), anyFloat(), anyFloat(),
                    anyFloat(), eq(0), eq(0));
            doThrow(new IllegalArgumentException("bad model")).when(model).getQuads(isNull(), any(), any());
            BloomItemGlow.mark(torch, ItemDisplayContext.FIXED, false, pose, 0, 0, model);
            assertTrue(BloomItemGlow.failure());
            assertTrue(BloomItemGlow.frameFailure());
            assertTrue(pose.clear());
        }
    }

    @Test
    void marksEyesAndPackLayersOnlyWhenEligible() {
        RenderType layer = mock(RenderType.class, withSettings().extraInterfaces(BloomTypeInfo.class, BloomTypeNameAccessor.class));
        var id = ResourceLocation.withDefaultNamespace("test");
        var name = (BloomTypeNameAccessor) layer;
        var info = (BloomTypeInfo) layer;
        var pose = new PoseStack();
        var calls = new AtomicInteger();
        var entity = mock(Entity.class);
        try (var pass = mockStatic(BloomPass.class); var settings = mockStatic(BloomSettings.class);
             var dark = mockStatic(BloomDark.class); var mesh = mockStatic(BloomCreatureMarkMesh.class);
             var etf = mockStatic(EtfMobs.class); var queue = mockStatic(MarkQueue.class)) {
            pass.when(BloomPass::marking).thenReturn(true);
            settings.when(BloomSettings::creatures).thenReturn(true);
            BloomItemGlow.world(true);
            BloomCreatureGlow.drawing(entity, 0x00A000F0);
            assertSame(entity, BloomCreatureGlow.entity());
            assertEquals(0x00A000F0, BloomCreatureGlow.light());
            assertSame(layer, BloomCreatureGlow.asked(layer));
            var buffer = mock(VertexConsumer.class);
            mesh.when(BloomCreatureMarkMesh::begin).thenReturn(buffer);
            mesh.when(BloomCreatureMarkMesh::finish).thenReturn(true);
            mesh.when(() -> BloomCreatureMarkMesh.copyTo(any())).thenReturn(true);
            BloomCreatureGlow.Drawing draw = (copy, vertices, sky) -> {
                assertSame(buffer, vertices);
                assertEquals(0x00A00000, sky);
                assertNotSame(pose, copy);
                calls.incrementAndGet();
            };
            when(name.presentationTweaks$name()).thenReturn("eyes");
            BloomCreatureGlow.mark(pose, -1, draw);
            when(info.presentationTweaks$texture()).thenReturn(id);
            BloomCreatureGlow.mark(pose, 0, draw);
            assertEquals(0, calls.get());
            BloomCreatureGlow.mark(pose, -1, draw);
            assertEquals(1, calls.get());
            when(name.presentationTweaks$name()).thenReturn("entity_translucent_emissive");
            when(info.presentationTweaks$culls()).thenReturn(true);
            dark.when(BloomDark::test).thenReturn(true);
            BloomCreatureGlow.mark(pose, -1, draw);
            assertEquals(2, calls.get());
            when(name.presentationTweaks$name()).thenReturn("armor_cutout");
            BloomCreatureGlow.mark(pose, -1, draw);
            settings.when(BloomSettings::packTextures).thenReturn(true);
            BloomCreatureGlow.mark(pose, -1, draw);
            assertEquals(2, calls.get());
            etf.when(() -> EtfMobs.emissive(entity, entity, id, ResourceLocation.class)).thenReturn(id);
            BloomCreatureGlow.mark(pose, -1, draw);
            assertEquals(3, calls.get());
            BloomCreatureGlow.mark(pose, -1, (copy, v, sky) -> { throw new IllegalStateException("bad mesh"); });
            assertTrue(BloomCreatureGlow.failure());
            BloomCreatureGlow.released();
        }
    }

    @Test
    void particleBlendEndsAndShaderFailureResetsOnReload() {
        var normal = ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        var glow = BloomParticles.GLOW;
        assertEquals(List.of(normal, glow), BloomParticles.withGlow(List.of(normal)));
        assertEquals(List.of(glow), BloomParticles.withGlow(List.of()));
        try (var settings = mockStatic(BloomSettings.class); var pass = mockStatic(BloomPass.class);
             var dark = mockStatic(BloomDark.class); var shaders = mockStatic(BloomShaders.class);
             var render = mockStatic(RenderSystem.class)) {
            settings.when(BloomSettings::particles).thenReturn(true);
            pass.when(BloomPass::marking).thenReturn(true);
            BloomParticles.frame(true);
            assertTrue(BloomParticles.tagging());
            BloomParticles.begun(normal);
            BloomParticles.begun(ParticleRenderType.PARTICLE_SHEET_OPAQUE);
            dark.when(BloomDark::test).thenReturn(true);
            BloomParticles.begun(glow);
            BloomParticles.drawn();
            BloomParticles.drawn();
            io.github.hiveko.presentationtweaks.StaticCalls.assertCalls(render, RenderSystem::defaultBlendFunc);
            shaders.when(() -> BloomShaders.particle(anyString(), any(String[].class))).thenThrow(new IOException());
            BloomParticles.begun(ParticleRenderType.PARTICLE_SHEET_LIT);
            assertFalse(BloomParticles.tagging());
            BloomParticles.reloaded();
            assertTrue(BloomParticles.tagging());
        }
    }

    @Test
    void skyRequiresTheExpectedBlendAndShader() throws Exception {
        var shader = mock(ShaderInstance.class);
        try (var settings = mockStatic(BloomSettings.class); var pass = mockStatic(BloomPass.class);
             var renderer = mockStatic(GameRenderer.class); var shaders = mockStatic(BloomShaders.class);
             var render = mockStatic(RenderSystem.class); var gl = mockStatic(GL11.class)) {
            settings.when(BloomSettings::sunAndMoon).thenReturn(true);
            pass.when(BloomPass::marking).thenReturn(true);
            assertNull(BloomSky.shader(CelestialMark.NONE));
            assertNull(BloomSky.shader(CelestialMark.SUN));
            renderer.when(GameRenderer::getPositionTexShader).thenReturn(shader);
            render.when(RenderSystem::getShader).thenReturn(shader);
            gl.when(() -> GL11.glIsEnabled(GL11.GL_BLEND)).thenReturn(true);
            gl.when(() -> GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB)).thenReturn(GL11.GL_SRC_ALPHA);
            gl.when(() -> GL11.glGetInteger(GL14.GL_BLEND_DST_RGB)).thenReturn(GL11.GL_ONE);
            gl.when(() -> GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA)).thenReturn(GL11.GL_ONE);
            shaders.when(() -> BloomShaders.sky("bloom_sun", "PT_SUN")).thenReturn(shader);
            shaders.when(() -> BloomShaders.sky("bloom_moon")).thenReturn(shader);
            assertSame(shader, BloomSky.shader(CelestialMark.SUN));
            assertSame(shader, BloomSky.shader(CelestialMark.MOON));
            gl.when(() -> GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)).thenReturn(GL11.GL_ONE);
            assertNull(BloomSky.shader(CelestialMark.MOON));
        }
    }
}
