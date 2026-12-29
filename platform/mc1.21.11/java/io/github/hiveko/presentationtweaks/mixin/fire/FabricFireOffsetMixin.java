package io.github.hiveko.presentationtweaks.mixin.fire;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No floating fire (1.21.11) with Fabric API and without Sodium: Fabric API then builds the chunks with a block
 * renderer of its own, which asks a block for its offset itself, so {@link FireOffsetMixin} is never reached. That
 * renderer is handed the chunk builder's own copy of the world once per chunk section ({@code prepare}); it is noted
 * there and shifted fire is answered from it. Each building thread has a renderer of its own.
 * <p>
 * Only applied when that part of Fabric API is there ({@code MixinPlugin}). It is no public interface, so the hooks
 * are optional ({@code require = 0}): if they do not fit, fire keeps the game's height and so does the frame around it
 * ({@code TightFire.chunksKeepGameHeight}).
 */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.render.TerrainRenderContext", remap = false)
public abstract class FabricFireOffsetMixin {
    @Unique
    private BlockAndTintGetter presentationTweaks$level;

    @Inject(method = "prepare", at = @At("HEAD"), require = 0, expect = 0, remap = false)
    private void presentationTweaks$noteLevel(CallbackInfo ci, @Local(argsOnly = true) BlockAndTintGetter level) {
        presentationTweaks$level = level;
    }

    @Inject(method = "release", at = @At("HEAD"), require = 0, expect = 0, remap = false)
    private void presentationTweaks$forgetLevel(CallbackInfo ci) {
        presentationTweaks$level = null;
    }

    @WrapOperation(method = "bufferModel", require = 0, expect = 0, remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset("
                            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 presentationTweaks$fireOffset(BlockState state, BlockPos pos, Operation<Vec3> original) {
        BlockAndTintGetter level = presentationTweaks$level;
        if (level == null || !TightFire.shifts(state)) return original.call(state, pos);
        return TightFire.offsetFromRenderer(state, level, pos);
    }
}
