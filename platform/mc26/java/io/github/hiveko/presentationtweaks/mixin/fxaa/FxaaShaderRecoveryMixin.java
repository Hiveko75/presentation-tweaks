package io.github.hiveko.presentationtweaks.mixin.fxaa;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * FXAA and bloom: a post chain of this mod that cannot be compiled must not cost the player their resource packs.
 *
 * <p>When a post chain fails to compile, the game's {@code getPostChain} remembers it as missing, returns nothing
 * and then starts its recovery: it switches off every selected resource pack, or stops the game when there is none
 * to switch off. That is right for the game's own effects. For the two chains of this mod it is far too much: the
 * effect is an extra, and the code that asked for the chain already treats "nothing" as "this effect is off". So for
 * the chains this mod asks for (by name) only the recovery step is left out. The game still logs the error and still
 * remembers the chain as missing until the resources are loaded again.</p>
 */
@Mixin(ShaderManager.class)
public abstract class FxaaShaderRecoveryMixin {
    @Unique private static final Logger presentationTweaks$LOG = LoggerFactory.getLogger("Presentation Tweaks");
    /** The chains this mod asks the game for; any other chain keeps the game's recovery. */
    @Unique private static final java.util.Set<String> presentationTweaks$CHAINS = java.util.Set.of("fxaa", "bloom_fxaa", "bloom_cleanup");

    @WrapWithCondition(method = "getPostChain", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderManager;tryTriggerRecovery(Ljava/lang/Exception;)V"))
    private boolean presentationTweaks$keepResourcePacks(ShaderManager manager, Exception error,
            @Local(argsOnly = true) Identifier id) {
        if (!"presentation-tweaks".equals(id.getNamespace()) || !presentationTweaks$CHAINS.contains(id.getPath())) return true;
        presentationTweaks$LOG.warn("The post effect {} could not be compiled; it stays off until the resources are"
                + " loaded again. The resource packs are left as they are.", id);
        return false;
    }
}
