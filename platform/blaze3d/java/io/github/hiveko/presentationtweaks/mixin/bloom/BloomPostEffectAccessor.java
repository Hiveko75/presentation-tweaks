package io.github.hiveko.presentationtweaks.mixin.bloom;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: whether the game's own post effect (a creeper's or an enderman's view) is switched on. */
@Mixin(GameRenderer.class)
public interface BloomPostEffectAccessor {
    @Accessor("effectActive")
    boolean pt$effectActive();
}
