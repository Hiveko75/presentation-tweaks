package io.github.hiveko.presentationtweaks.mixin.bloom;

import io.github.hiveko.presentationtweaks.bloom.BloomCreatureState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Bloom: a creature's drawing state remembers which creature it was filled from, by its id (no reference is kept). */
@Mixin(EntityRenderState.class)
public abstract class BloomCreatureStateMixin implements BloomCreatureState {
    @Unique private int presentationTweaks$entityId = -1;

    @Override
    public int presentationTweaks$entityId() { return this.presentationTweaks$entityId; }

    @Override
    public void presentationTweaks$entityId(int id) { this.presentationTweaks$entityId = id; }
}
