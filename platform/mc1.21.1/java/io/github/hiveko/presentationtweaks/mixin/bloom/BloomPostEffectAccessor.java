package io.github.hiveko.presentationtweaks.mixin.bloom;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Bloom: whether the game's own post effect is switched on (F4 can switch it off while it stays loaded). */
@Mixin(GameRenderer.class)
public interface BloomPostEffectAccessor {
    @Accessor("effectActive")
    boolean pt$effectActive();
}
