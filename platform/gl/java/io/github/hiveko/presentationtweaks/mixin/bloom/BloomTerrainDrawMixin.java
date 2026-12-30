package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.bloom.BloomTerrainGl;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bloom: Sodium's program is in use and set up for a terrain layer; the bloom's switch in it is set for that layer. */
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.ShaderChunkRenderer", remap = false)
public abstract class BloomTerrainDrawMixin {
    @Inject(method = "begin", at = @At("TAIL"))
    private void pt$switch(CallbackInfo ci, @Local(argsOnly = true) TerrainRenderPass pass) {
        BloomTerrainGl.begin(pass.isTranslucent());
    }
}
