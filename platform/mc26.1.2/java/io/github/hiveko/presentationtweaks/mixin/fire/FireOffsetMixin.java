package io.github.hiveko.presentationtweaks.mixin.fire;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No floating fire (26.1.2), the game's own block renderer: where it asks a block for its offset, shifted fire is
 * answered from the world the renderer was handed (the chunk builder's own copy while a chunk is built), not from
 * the live world. Other blocks get the game's call; the cost for them is one block comparison.
 */
@Mixin(ModelBlockRenderer.class)
public abstract class FireOffsetMixin {
    @WrapOperation(method = "tesselateBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset("
                    + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 presentationTweaks$fireOffset(BlockState state, BlockPos pos, Operation<Vec3> original,
            @Local(argsOnly = true) BlockAndTintGetter level) {
        return TightFire.shifts(state) ? TightFire.offsetFromRenderer(state, level, pos) : original.call(state, pos);
    }
}
