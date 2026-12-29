package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.invoke.MethodHandles;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTypeInfoAccessor;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomSetupAccessor;
import io.github.hiveko.presentationtweaks.mixin.bloom.BloomTextureBindingAccessor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import java.lang.invoke.MethodType;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;
import traben.entity_texture_features.ETFApi;
import traben.entity_texture_features.config.ETFConfig;
import traben.entity_texture_features.features.state.ETFEntityRenderState;

class PackEmissionTest {
    private static void checkLayers(BloomCreatureState creature, Identifier base, Identifier glow,
                                    ETFConfig config) {
        var type = mock(RenderType.class, withSettings().extraInterfaces(BloomTypeInfoAccessor.class));
        var info = (BloomTypeInfoAccessor) type;
        var setup = mock(RenderSetup.class, withSettings().extraInterfaces(BloomSetupAccessor.class));
        var bindings = (BloomSetupAccessor) setup;
        var texture = mock(BloomTextureBindingAccessor.class);
        var output = mock(RenderType.class);
        try (var settings = mockStatic(BloomSettings.class); var dark = mockStatic(BloomDark.class);
             var pipeline = mockStatic(BloomCreaturePipeline.class)) {
            when(type.isOutline()).thenReturn(true, false);
            assertNull(BloomCreatureGlow.markType(type, creature));
            assertNull(BloomCreatureGlow.markType(type, creature));
            when(info.presentationTweaks$name()).thenReturn("pt_bloom_mark", "eyes");
            assertNull(BloomCreatureGlow.markType(type, creature));
            assertNull(BloomCreatureGlow.markType(type, creature));
            when(info.presentationTweaks$setup()).thenReturn(setup);
            when(bindings.presentationTweaks$textures()).thenReturn(null);
            assertNull(BloomCreatureGlow.markType(type, creature));
            when(bindings.presentationTweaks$textures()).thenReturn(Map.of());
            assertNull(BloomCreatureGlow.markType(type, creature));
            when(bindings.presentationTweaks$textures()).thenReturn(Map.of("Sampler0", texture));
            when(texture.presentationTweaks$location()).thenReturn(base);
            pipeline.when(() -> BloomCreaturePipeline.type(base, false, type)).thenReturn(output);
            assertNull(BloomCreatureGlow.markType(type, creature));
            config.entityRenderLayerOverrides = Map.of();
            assertSame(output, BloomCreatureGlow.markType(type, creature));
            when(info.presentationTweaks$name()).thenReturn("entity_translucent_emissive", "entity_cutout");
            assertSame(output, BloomCreatureGlow.markType(type, creature));
            assertNull(BloomCreatureGlow.markType(type, creature));
            settings.when(BloomSettings::packTextures).thenReturn(true);
            pipeline.when(() -> BloomCreaturePipeline.type(glow, false, null)).thenReturn(output);
            assertSame(output, BloomCreatureGlow.markType(type, creature));
            assertNull(BloomCreatureGlow.markType(type, null));
        }
    }

    @Test
    void honorsCreatureOverridesAndFailsClosedUntilReload() throws Throwable {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var loader = mock(FabricLoader.class);
        when(loader.isModLoaded("entity_texture_features")).thenReturn(true);
        var mc = mock(Minecraft.class);
        var creature = mock(BloomCreatureState.class);
        var entity = mock(Entity.class);
        var base = Identifier.parse("test:creature");
        var expected = Identifier.parse("test:creature_emissive");
        var owner = BloomCreatureGlow.class;
        var lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        var redirected = lookup.findStatic(owner, "redirectedLayer", MethodType.methodType(boolean.class, Object.class));
        var pack = lookup.findStatic(owner, "packEmissive",
                MethodType.methodType(Identifier.class, Object.class, Identifier.class));
        try (var fabric = mockStatic(FabricLoader.class); var game = mockStatic(Minecraft.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            game.when(Minecraft::getInstance).thenReturn(mc);
            assertTrue((boolean) redirected.invoke(creature));
            assertNull(pack.invoke(new Object(), base));
            assertNull(pack.invoke(creature, base));
            mc.level = mock(ClientLevel.class);
            when(creature.presentationTweaks$entityId()).thenReturn(-1, 42);
            assertNull(pack.invoke(creature, base));
            assertNull(pack.invoke(creature, base));
            when(mc.level.getEntity(42)).thenReturn(entity);
            assertNull(pack.invoke(creature, base));
            var config = new ETFConfig();
            ETFApi.settings(config);
            assertFalse((boolean) redirected.invoke(creature));
            config.entityRenderLayerOverrides = null;
            assertTrue((boolean) redirected.invoke(creature));
            config.entityRenderLayerOverrides = Map.of("cow", "eyes");
            assertTrue((boolean) redirected.invoke(creature));
            ETFApi.drawing(new ETFEntityRenderState("cow"));
            assertTrue((boolean) redirected.invoke(creature));
            ETFApi.drawing(new ETFEntityRenderState("wolf"));
            assertFalse((boolean) redirected.invoke(creature));
            assertNull(pack.invoke(creature, base));
            config.enableEmissiveTextures = true;
            assertEquals(expected, pack.invoke(creature, base));
            config.entityEmissiveOverrides = null;
            assertNull(pack.invoke(creature, base));
            config.entityEmissiveOverrides = Map.of("cow", false);
            assertEquals(expected, pack.invoke(creature, base));
            ETFApi.drawing(null);
            assertNull(pack.invoke(creature, base));
            ETFApi.drawing(new ETFEntityRenderState("cow"));
            assertNull(pack.invoke(creature, base));
            config.enableEmissiveTextures = false;
            config.entityEmissiveOverrides = Map.of("cow", true);
            assertEquals(expected, pack.invoke(creature, base));
            checkLayers(creature, base, expected, config);
            ETFApi.unavailable(true);
            assertNull(pack.invoke(creature, base));
            ETFApi.unavailable(false);
            assertNull(pack.invoke(creature, base));
            BloomCreatureGlow.reloaded();
            assertEquals(expected, pack.invoke(creature, base));
        }
    }
}
