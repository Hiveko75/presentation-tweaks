package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Bloom: the one place where the game fills an item's drawing data from the item stack. While it runs, the item
 * glow knows which item the faces that are set belong to. Nested calls (an item shown inside another) each count
 * for themselves, and the value is put back however the call ends.
 */
@Mixin(ItemModelResolver.class)
public abstract class BloomItemResolverMixin {
    @WrapMethod(method = "appendItemLayers")
    private void pt$item(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context, Level level,
                         ItemOwner owner, int seed, Operation<Void> original) {
        byte before = BloomItemGlow.enter(stack);
        try {
            original.call(state, stack, context, level, owner, seed);
        } finally {
            BloomItemGlow.leave(before);
        }
    }
}
