package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import org.spongepowered.asm.mixin.gen.Accessor;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Bloom: makes a draw type the way the game makes its own (the factory is not public). */
@Mixin(RenderType.class)
public interface RenderTypeAccessor {
    @Invoker("create")
    static RenderType pt$create(String name, RenderSetup setup) {
        throw new AssertionError();
    }

    @Accessor("nonOitPipeline")
    RenderPipeline pt$nonOitPipeline();
}
