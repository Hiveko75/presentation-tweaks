package io.github.hiveko.presentationtweaks.mixin.bloom;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.hiveko.presentationtweaks.fxaa.BloomPass;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps the world's depth for the bloom pass.
 *
 * <p>The game decides once per frame, from "are post effects applied?", whether the hand and the other 3D parts of
 * the HUD get a depth picture of their own. Without one it clears the main depth before drawing the hand, and the
 * bloom pass, which runs after that, would read distances from an empty picture: every light would count as far
 * away. While bloom is marking this frame, the answer to that question is "yes", so the game takes its own path
 * with the separate HUD depth and puts the HUD's depth back over the world's afterwards. The same answer goes to the
 * world and to the HUD, because the game reads it once into one variable. No copy of the depth picture is made.</p>
 *
 * <p>MaLiLib asks for the same thing all the time, with a wrap on the same call; either one is enough.</p>
 */
@Mixin(GameRenderer.class)
public abstract class BloomDepthMixin {
    @ModifyExpressionValue(method = "renderLevel", require = 1,
            at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"))
    private boolean presentationTweaks$keepWorldDepth(boolean noPostEffects) {
        return noPostEffects && !BloomPass.marking();
    }
}
