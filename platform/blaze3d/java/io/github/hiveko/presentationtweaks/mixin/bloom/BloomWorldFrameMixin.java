package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.hiveko.presentationtweaks.bloom.BloomItemGlow;
import io.github.hiveko.presentationtweaks.bloom.BloomParticles;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Bloom: tells the item glow when the world is drawn, and the particle glow whether this frame is marked.
 * {@code renderLevel} draws the world and, at its end, the hand; both go into the high-precision main picture.
 * Everything after it (the inventory, the hotbar, the player in the inventory screen) is drawn into ordinary
 * pictures, where a mark would be read as transparency. The flag is put back however the method ends, also when it
 * throws or is entered a second time.
 */
@Mixin(GameRenderer.class)
public abstract class BloomWorldFrameMixin {
    @WrapMethod(method = "renderLevel")
    private void pt$world(DeltaTracker tracker, Operation<Void> original) {
        BloomParticles.frame(BloomPass.marking());
        boolean before = BloomItemGlow.world(true);
        try {
            original.call(tracker);
        } finally {
            BloomItemGlow.world(before);
        }
    }
}
