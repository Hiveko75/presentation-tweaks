package io.github.hiveko.presentationtweaks.mixin.fire;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No floating fire (26.4): the frame drawn around the fire you aim at moves with the flames. Only the shape that
 * is handed to the drawing of that frame is moved, in {@code LevelExtractor.extractBlockOutline}. The fire's own
 * shape, which the crosshair and the game's rules use, is not touched. One block comparison per frame while the
 * crosshair is on a block.
 */
@Mixin(LevelExtractor.class)
public abstract class FireOutlineMixin {
    @WrapOperation(method = "extractBlockOutline", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getShape("
                    + "Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/phys/shapes/CollisionContext;)"
                    + "Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape presentationTweaks$moveFireOutline(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context, Operation<VoxelShape> original) {
        return TightFire.outline(original.call(state, level, pos, context), state, level, pos);
    }
}
