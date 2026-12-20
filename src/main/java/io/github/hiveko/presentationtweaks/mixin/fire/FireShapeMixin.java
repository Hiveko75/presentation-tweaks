package io.github.hiveko.presentationtweaks.mixin.fire;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.hiveko.presentationtweaks.fire.TightFire;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No floating fire: the outline of a fire block (what you aim at and the frame drawn around it) moves with the
 * flames. With the switch off this is one field read; with it on, the shift is only worked out when the shape is
 * asked for in the game's own world ({@code TightFire.outline}).
 */
@Mixin(FireBlock.class)
public abstract class FireShapeMixin {
    @ModifyReturnValue(method = "getShape", at = @At("RETURN"))
    private VoxelShape presentationTweaks$moveOutline(VoxelShape shape, BlockState state, BlockGetter level,
                                                      BlockPos pos, CollisionContext context) {
        return TightFire.installed() ? TightFire.outline(shape, state, level, pos) : shape;
    }
}
