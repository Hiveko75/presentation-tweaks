package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomCreatureState;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Bloom: where the game fills a creature's drawing state, the creature's id is noted on it. Entity Texture Features'
 * public question about emissive textures wants the creature itself, and the models are drawn later, from the state.
 * An optional hook: without it only the packs' creature glow textures stay dark.
 */
@Mixin(EntityRenderer.class)
public abstract class BloomCreatureEntityMixin {
    @Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;",
            at = @At("RETURN"), require = 0)
    private void pt$note(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        if (entity != null && cir.getReturnValue() instanceof BloomCreatureState state)
            state.presentationTweaks$entityId(entity.getId());
    }
}
