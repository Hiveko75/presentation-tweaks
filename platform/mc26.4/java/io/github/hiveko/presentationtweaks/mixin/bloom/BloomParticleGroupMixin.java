package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.bloom.SeeThroughMarks;
import java.util.List;
import net.minecraft.client.renderer.feature.FeatureFrameContext;
import net.minecraft.client.renderer.feature.QuadParticleFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Bloom with Improved Transparency: a group of particles with glowing ones among them is drawn once more in the last
 * step, for their marks only. AsyncParticles draws inside this method as well. Without a stage (the ordinary mode)
 * nothing is done. Optional: without this hook these particles do not glow in that mode.
 */
@Mixin(QuadParticleFeatureRenderer.class)
public abstract class BloomParticleGroupMixin {
    @WrapMethod(method = "executeGroup", require = 0)
    private void pt$again(FeatureFrameContext context, OitStage stage, RenderPass pass, int group,
            List<QuadParticleFeatureRenderer.Submit> submits, boolean ordered, Operation<Void> original) {
        if (stage == null) {
            original.call(context, null, pass, group, submits, ordered);
            return;
        }
        SeeThroughMarks.particles(stage, pass, (at, into) -> original.call(context, at, into, group, submits, ordered));
    }
}
