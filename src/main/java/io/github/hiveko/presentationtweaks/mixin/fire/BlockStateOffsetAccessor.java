package io.github.hiveko.presentationtweaks.mixin.fire;

import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * No floating fire: lets the mod set a block state's offset function, the game's own way of shifting a block's
 * model (set once from the block's properties otherwise). Used for the states of the fire block only
 * ({@code TightFire.apply}). Adds no code to any method of the game.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public interface BlockStateOffsetAccessor {
    @Mutable
    @Accessor("offsetFunction")
    void presentationTweaks$setOffsetFunction(BlockBehaviour.OffsetFunction function);
}
