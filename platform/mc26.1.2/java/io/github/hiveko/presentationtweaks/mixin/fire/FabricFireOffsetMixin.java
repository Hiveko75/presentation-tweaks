package io.github.hiveko.presentationtweaks.mixin.fire;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No floating fire (26.1.2) with Fabric API and without Sodium: Fabric API then builds the chunks with a block renderer
 * of its own, which asks a block for its offset itself, so {@link FireOffsetMixin} is never reached. Shifted fire is
 * answered here from the world that renderer was handed (the chunk builder's own copy while a chunk is built).
 * <p>
 * Only applied when that part of Fabric API is there ({@code MixinPlugin}). It is no public interface, so the hook is
 * optional ({@code require = 0}): if it finds no such call, fire keeps the game's height and so does the frame around
 * it ({@code TightFire.chunksKeepGameHeight}).
 */
@Pseudo
@Mixin(targets = "net.fabricmc.fabric.impl.client.indigo.renderer.render.AltModelBlockRendererImpl", remap = false)
public abstract class FabricFireOffsetMixin {
    @WrapOperation(method = "tesselateBlock", require = 0, expect = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset("
                    + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 presentationTweaks$fireOffset(BlockState state, BlockPos pos, Operation<Vec3> original,
            @Local(argsOnly = true) BlockAndTintGetter level) {
        return TightFire.shifts(state) ? TightFire.offsetFromRenderer(state, level, pos) : original.call(state, pos);
    }
}
