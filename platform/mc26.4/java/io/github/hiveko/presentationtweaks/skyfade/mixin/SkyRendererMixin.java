package io.github.hiveko.presentationtweaks.skyfade.mixin;

import com.mojang.renderpearl.api.commands.RenderPass;
import io.github.hiveko.presentationtweaks.skyfade.WaterHaze;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 26.4: the moment before the game covers the lower sky in the fog colour ({@link WaterHaze}). */
@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Inject(method = "render", require = 0,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/SkyRenderer;renderSkyOccluder(Lcom/mojang/renderpearl/api/commands/RenderPass;Lorg/joml/Vector4f;)V"))
    private void skyFade$beforeCover(SkyRenderState state, RenderPass pass, Vector4f fogColor, CallbackInfo ci) {
        WaterHaze.beforeCover((SkyRenderer) (Object) this, pass);
    }
}
