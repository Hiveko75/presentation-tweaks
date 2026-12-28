package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.hiveko.presentationtweaks.bloom.BloomMarkType;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Bloom: a mark draw type is never merged into an earlier draw of the same type. The game asks this of a draw type
 * for every face it buffers; for every other draw type the answer is the game's, after one field read.
 */
@Mixin(RenderType.class)
public abstract class BloomMarkTypeMixin implements BloomMarkType {
    @Unique private boolean presentationTweaks$markOnly;

    @Override
    public void presentationTweaks$markOnly() {
        this.presentationTweaks$markOnly = true;
    }

    @ModifyReturnValue(method = "canConsolidateConsecutiveGeometry", at = @At("RETURN"))
    private boolean pt$own(boolean original) {
        return original && !this.presentationTweaks$markOnly;
    }
}
