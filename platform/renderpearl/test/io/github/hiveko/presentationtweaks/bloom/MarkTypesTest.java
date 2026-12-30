package io.github.hiveko.presentationtweaks.bloom;

import static io.github.hiveko.presentationtweaks.StaticCalls.assertCalls;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.Test;

class MarkTypesTest {
    @Test
    void rejectsUnsupportedShadersAndSharesOnlyCompatibleMarkTypes() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var layer = mock(RenderType.class);
        var sheet = mock(RenderType.class);
        var block = mock(RenderType.class);
        var output = mock(RenderType.class);
        var entity = mock(BloomCreaturePipeline.class);
        var item = mock(BloomItemPipeline.class);
        var colour = mock(ColorTargetState.class);
        var depth = mock(DepthStencilState.class);
        var texture = Identifier.withDefaultNamespace("textures/eyes.png");
        var variants = new ArrayList<Object>();
        try (var sheets = mockStatic(Sheets.class);
             var types = mockStatic(RenderTypes.class);
             var frame = mockStatic(BloomPass.class);
             var setup = mockStatic(MarkSetup.class);
             var creatures = mockConstruction(BloomCreaturePipeline.class);
             var items = mockConstruction(BloomItemPipeline.class,
                     (pipeline, context) -> variants.add(context.arguments().get(1)))) {
            assertNull(MarkTypes.frame(false));
            frame.when(BloomPass::format).thenReturn(GpuFormat.RGBA16_FLOAT);
            sheets.when(Sheets::cutoutItemSheet).thenReturn(sheet);
            sheets.when(Sheets::cutoutBlockItemSheet).thenReturn(block);
            assertEquals(1, BloomItemPipeline.atlas(sheet));
            assertEquals(0, BloomItemPipeline.atlas(block));
            assertEquals(-1, BloomItemPipeline.atlas(layer));
            setup.when(() -> MarkSetup.create(anyString(), any(), any())).thenReturn(output);
            assertNull(BloomItemPipeline.type(-1, 0));
            assertNull(BloomItemPipeline.type(1, 0));
            setup.when(() -> MarkSetup.pipeline(sheet)).thenReturn(item);
            setup.when(() -> MarkSetup.pipeline(block)).thenReturn(item);
            assertNull(BloomItemPipeline.type(1, 0));
            when(item.getColorTargetStates()).thenReturn(List.of(colour));
            assertNull(BloomItemPipeline.type(1, 0));
            when(item.getDepthStencilState()).thenReturn(depth);
            assertNull(BloomItemPipeline.type(1, 0));
            when(item.getShaders()).thenReturn(Map.of(ShaderType.VERTEX, Identifier.withDefaultNamespace("core/item")));
            assertSame(output, BloomItemPipeline.type(1, 0));
            assertSame(output, BloomItemPipeline.type(1, 0));
            assertSame(output, BloomItemPipeline.type(0, 0));
            assertEquals(2, items.constructed().size());
            types.when(() -> RenderTypes.entitySolidZOffsetForward(TextureAtlas.LOCATION_BLOCKS)).thenReturn(layer);
            assertNull(MarkTypes.frame(false));
            types.when(() -> RenderTypes.entityCutout(texture)).thenReturn(layer);
            assertNull(BloomCreaturePipeline.type(texture, false, layer));
            assertNull(BloomCreaturePipeline.type(texture, false, null));
            setup.when(() -> MarkSetup.pipeline(layer)).thenReturn(entity);
            when(entity.getShaderDefines()).thenReturn(ShaderDefines.builder().define("ALPHA_CUTOUT", "0.5").build());
            assertNull(BloomCreaturePipeline.type(texture, false, layer));
            when(entity.getShaderDefines()).thenReturn(ShaderDefines.builder().define("EMISSIVE").build());
            assertNull(MarkTypes.frame(false));
            assertNull(BloomCreaturePipeline.type(texture, false, layer));
            when(entity.getColorTargetStates()).thenReturn(List.of(colour));
            assertNull(MarkTypes.frame(false));
            assertNull(BloomCreaturePipeline.type(texture, false, layer));
            when(entity.getDepthStencilState()).thenReturn(depth);
            assertNull(MarkTypes.frame(false));
            assertNull(BloomCreaturePipeline.type(texture, false, layer));
            when(entity.getShaders()).thenReturn(Map.of(ShaderType.VERTEX, Identifier.withDefaultNamespace("core/entity")));
            assertNull(MarkTypes.frame(false));
            assertNull(BloomCreaturePipeline.type(texture, false, layer));
            when(entity.getShaderDefines()).thenReturn(ShaderDefines.builder().build());
            setup.when(() -> MarkSetup.frame(any(BloomItemPipeline.class), eq(TextureAtlas.LOCATION_BLOCKS))).thenReturn(layer);
            assertSame(layer, MarkTypes.frame(false));
            assertSame(layer, MarkTypes.frame(false));
            assertSame(layer, MarkTypes.frame(true));
            assertEquals(List.of(0, 0, MarkShaders.FRAME, MarkShaders.FRAME_DARK), variants);
            assertCalls(setup, () -> MarkSetup.frame(items.constructed().get(2), TextureAtlas.LOCATION_BLOCKS));
            assertCalls(setup, () -> MarkSetup.frame(items.constructed().get(3), TextureAtlas.LOCATION_BLOCKS));
            assertSame(output, BloomCreaturePipeline.type(texture, false, layer));
            assertSame(output, BloomCreaturePipeline.type(texture, false, layer));
            BloomCreaturePipeline.reset();
            assertSame(output, BloomCreaturePipeline.type(texture, false, layer));
            assertEquals(1, creatures.constructed().size());
            assertSame(output, BloomCreaturePipeline.type(texture, true, null));
            assertEquals(2, creatures.constructed().size());
        }
    }
}
