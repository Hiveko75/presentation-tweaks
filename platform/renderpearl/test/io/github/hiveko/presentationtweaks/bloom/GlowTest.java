package io.github.hiveko.presentationtweaks.bloom;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mojang.blaze3d.systems.RenderSystem;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class GlowTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void rulesFollowTheActualStackAndNotTheFacesItUses() {
        checkStack(ItemStack.EMPTY, BloomItemGlow.NONE);
        checkStack(stack(Items.STONE), BloomItemGlow.NONE);
        checkStack(stack(Items.TORCH), BloomItemGlow.TORCH_RULE);
        checkStack(stack(Items.LANTERN), BloomItemGlow.LIST_RULE);
        checkStack(stack(Items.MAGMA_BLOCK), BloomItemGlow.WEAK_RULE);
    }

    private static ItemStack stack(net.minecraft.world.item.Item item) {
        // Data components are bound only during the game's pack load.
        var stack = mock(ItemStack.class);
        when(stack.getItem()).thenReturn(item);
        return stack;
    }

    private static void checkStack(ItemStack stack, byte rule) {
        byte before = BloomItemGlow.enter(stack);
        assertEquals(rule, BloomItemGlow.current());
        BloomItemGlow.leave(before);
        assertEquals(BloomItemGlow.NONE, BloomItemGlow.current());
    }

    @Test
    void darkOnlyModeLeavesTheEndUnchangedDuringFlashes() {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            var mc = mock(net.minecraft.client.Minecraft.class);
            try (var client = mockStatic(net.minecraft.client.Minecraft.class); var settings = mockStatic(BloomSettings.class)) {
                client.when(net.minecraft.client.Minecraft::getInstance).thenReturn(mc);
                assertFalse(BloomDark.test());
                settings.when(BloomSettings::onlyInTheDark).thenReturn(true);
                assertTrue(BloomDark.test());
                mc.level = mock(net.minecraft.client.multiplayer.ClientLevel.class);
                assertTrue(BloomDark.test());
                mc.level = mock(net.minecraft.client.multiplayer.ClientLevel.class, RETURNS_DEEP_STUBS);
                assertNotNull(mc.level.endFlashState());
                assertFalse(BloomDark.test());
            }
        }
    }

    @Test
    void worldAndShaderStateGateMarksWithoutLeakingToTheNextFrame() {
        var loader = mock(FabricLoader.class);
        try (var fabric = mockStatic(FabricLoader.class)) {
            fabric.when(FabricLoader::getInstance).thenReturn(loader);
            try (var config = mockStatic(BloomSettings.class); var shaders = mockStatic(BloomShaderGate.class);
                 var pass = mockStatic(BloomPass.class); var dark = mockStatic(BloomDark.class);
                 var render = mockStatic(RenderSystem.class)) {
                Object submit = new Object();
                var faces = List.of(mock(BakedQuad.class));
                var ground = ItemDisplayContext.GROUND;
                var hand = ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
                assertFalse(BloomParticles.glowKind(submit));
                assertFalse(BloomParticles.tagging());
                BloomParticles.frame(true);
                assertFalse(BloomParticles.expected());
                shaders.when(BloomShaderGate::particles).thenReturn(true);
                config.when(BloomSettings::particles).thenReturn(true);
                assertTrue(BloomParticles.tagging());
                assertFalse(BloomParticles.on());
                pass.when(BloomPass::marking).thenReturn(true);
                assertTrue(BloomParticles.on());
                BloomParticles.failed(new IllegalStateException("simulated failure"));
                assertFalse(BloomParticles.on());
                assertFalse(BloomParticles.expected());
                BloomParticles.reloaded();
                assertTrue(BloomParticles.on());

                assertFalse(BloomItemGlow.world(true));
                assertTrue(BloomItemGlow.inWorld());
                BloomItemGlow.submitted(submit);
                var scope = BloomItemGlow.submitting(BloomItemGlow.WEAK_RULE);
                BloomItemGlow.submitted(submit);
                assertEquals(-1, BloomItemGlow.variant(submit, faces, ground));
                render.when(RenderSystem::isOnRenderThread).thenReturn(true);
                BloomItemGlow.submitted(submit);
                BloomItemGlow.submitted(scope);
                assertEquals(-1, BloomItemGlow.variant(submit, faces, ground));
                config.when(BloomSettings::items).thenReturn(true);
                assertEquals(-1, BloomItemGlow.variant(submit, null, ground));
                assertEquals(-1, BloomItemGlow.variant(submit, List.of(), ground));
                assertEquals(-1, BloomItemGlow.variant(submit, faces, ItemDisplayContext.GUI));
                assertEquals(-1, BloomItemGlow.variant(new Object(), faces, hand));
                assertEquals(2, BloomItemGlow.variant(submit, faces, ground));
                assertEquals(5, BloomItemGlow.variant(submit, faces, hand));
                dark.when(BloomDark::test).thenReturn(true);
                assertEquals(-1, BloomItemGlow.variant(submit, faces, hand));
                shaders.when(BloomShaderGate::itemVertex).thenReturn(true);
                assertEquals(11, BloomItemGlow.variant(submit, faces, hand));
                BloomItemGlow.failed(new IllegalStateException("simulated failure"));
                assertTrue(BloomItemGlow.failure());
                assertEquals(-1, BloomItemGlow.variant(submit, faces, ground));
                BloomItemGlow.reloaded();
                assertFalse(BloomItemGlow.failure());
                BloomItemGlow.world(false);
                BloomItemGlow.world(true);
                assertEquals(-1, BloomItemGlow.variant(submit, faces, hand));
                BloomItemGlow.world(false);
            }
        }
    }
}
