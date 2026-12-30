package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.hiveko.presentationtweaks.bloom.BloomCreatureGlow;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** Bloom: which mob is being drawn, and in which light ({@link BloomCreatureGlow}). */
@Mixin(EntityRenderDispatcher.class)
public abstract class BloomEntityMixin {
    @WrapMethod(method = "render")
    private void pt$mob(Entity mob, double x, double y, double z, float yaw, float tick, PoseStack pose,
                        MultiBufferSource source, int light, Operation<Void> original) {
        Entity mobBefore = BloomCreatureGlow.entity();
        int lightBefore = BloomCreatureGlow.light();
        BloomCreatureGlow.drawing(mob, light);
        try {
            original.call(mob, x, y, z, yaw, tick, pose, source, light);
        } finally {
            BloomCreatureGlow.drawing(mobBefore, lightBefore);
        }
    }
}
