package io.github.hiveko.presentationtweaks.mixin.fire;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.hiveko.presentationtweaks.fire.RendererWorld;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No floating fire with Sodium (1.21.11 and 26.x): Sodium's chunk builder asks a block for its offset in
 * {@code BlockRenderer.renderModel}, inside its "has an offset function" branch. For shifted fire the answer is
 * worked out from the world copy that builder holds ({@link RendererWorld}), not from the live world. Blocks without
 * an offset function never get here, so nothing is added for them; grass and flowers pay one block comparison.
 * <p>
 * Only applied when Sodium is installed ({@code MixinPlugin}). This one hook is optional ({@code require = 0}):
 * a hook that must match and finds no such call stops the class from loading, and with it the game. If a Sodium
 * build has no such call, nothing is hooked, Sodium's builders get no shift from the offset function
 * ({@code TightFire.offsetWithoutWorld}), fire in chunks keeps the game's height and the frame stays with it,
 * because the frame only follows once this hook has answered ({@code TightFire.chunksKeepGameHeight}).
 * Read in Sodium 0.8.12 and 0.8.15 (1.21.11), 0.9.1 and 0.9.4 (26.1.2, 26.2), 0.9.2 to 0.9.4 (26.3) and 0.9.4 (26.4).
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class SodiumFireOffsetMixin {
    @WrapOperation(method = "renderModel", require = 0, expect = 0, remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/block/state/BlockState;getOffset("
                            + "Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/Vec3;"))
    private Vec3 presentationTweaks$fireOffset(BlockState state, BlockPos pos, Operation<Vec3> original) {
        if (!TightFire.shifts(state)) return original.call(state, pos);
        BlockGetter world = RendererWorld.of(this);
        if (world == null) return Vec3.ZERO;
        TightFire.chunkBuilderAnswered();
        try {
            return TightFire.offset(state, world, pos);
        } catch (RuntimeException e) {
            return Vec3.ZERO; // a world copy that cannot answer for this one neighbour: the game's height here
        }
    }
}
