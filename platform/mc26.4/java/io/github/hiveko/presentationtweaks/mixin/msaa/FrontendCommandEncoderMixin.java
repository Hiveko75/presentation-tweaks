package io.github.hiveko.presentationtweaks.mixin.msaa;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import io.github.hiveko.presentationtweaks.msaa.MsaaState;
import io.github.hiveko.presentationtweaks.msaa.PassSamples;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every new render pass is told the sample count of the pictures it draws into. */
@Mixin(FrontendCommandEncoder.class)
public abstract class FrontendCommandEncoderMixin {
    @Inject(method = "createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/api/commands/RenderPass;",
            at = @At("RETURN"))
    private void presentationTweaks$passSamples(RenderPassDescriptor descriptor,
            CallbackInfoReturnable<RenderPass> cir) {
        if (cir.getReturnValue() instanceof PassSamples pass) {
            pass.presentationTweaks$setSamples(MsaaState.passSamples(descriptor));
        }
    }
}
