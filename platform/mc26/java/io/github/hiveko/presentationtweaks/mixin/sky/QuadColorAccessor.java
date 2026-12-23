package io.github.hiveko.presentationtweaks.mixin.sky;

import net.minecraft.client.particle.SingleQuadParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The colour a particle has now, for {@link BlackRainSplashMixin}. */
@Mixin(SingleQuadParticle.class)
public interface QuadColorAccessor {
    @Accessor("rCol")
    float presentationTweaks$red();

    @Accessor("gCol")
    float presentationTweaks$green();

    @Accessor("bCol")
    float presentationTweaks$blue();
}
